# 이메일 회원가입 (#48)

회원 엔티티·Repository(#36)를 이용해 `POST /api/v1/auth/signup`을 구현한다. 현재는 **회원 생성·저장 단계**이며 인증 토큰·메일 발송·이메일 활성화·로그인·JWT 발급·계좌 생성은 포함하지 않는다. 응답의 `PENDING_EMAIL`은 가입 완료와 이메일 인증 완료를 구분한다.

## 파일별 역할

| 파일 | 역할 |
| --- | --- |
| `identity/api/SignupController.java` | JSON 요청 수신, DTO 검증, Service 호출, 201 응답 |
| `identity/api/SignupRequest.java` | 이메일·닉네임 길이, 필수값, 비밀번호 확인·UTF-8 바이트 검증 |
| `identity/api/SignupResult.java` | 회원 ID·이메일·닉네임·상태만 반환; 엔티티를 직접 직렬화하지 않음 |
| `identity/service/SignupService.java` | 이메일 정규화, 중복 검사, 해시 생성, 기존 User와 Repository로 저장 |
| `identity/service/SignupConflictException.java` | 이메일/닉네임 중복을 구분하는 예외 |
| `identity/api/SignupExceptionHandler.java` | 입력 오류 400, 중복 409를 공개 오류 형식으로 변환 |
| `platform/api/ApiResponse.java` | `data`, `meta.requestId` 성공 응답 구조 |
| `platform/security/SecurityConfig.java` | PasswordEncoder 빈 및 회원가입 POST 공개 설정 |

흐름: JSON → Controller의 `@Valid` → Service의 `@Transactional` → PasswordEncoder → User 생성 → Repository `saveAndFlush` → 응답 DTO. `saveAndFlush`는 SQL을 트랜잭션 안에서 실행해 중복 오류를 확인하며, 최종 커밋은 Service의 트랜잭션 종료 시 수행한다.

## 검증·저장 정책

- 이메일 앞뒤 공백을 제거하고 소문자로 저장한다. 최대 254자이며 이메일 형식을 검증한다.
- 닉네임은 2~30자, 공백만으로 구성할 수 없고 대소문자를 구분한다. 별도 공백 제거는 하지 않는다.
- 비밀번호는 8~72자이고 UTF-8 72바이트 이하여야 한다. 예를 들어 한글 25자는 75바이트라 거부된다. 비밀번호는 공백 제거·소문자 변환을 하지 않는다.
- `PasswordEncoderFactories.createDelegatingPasswordEncoder()`로 현재 BCrypt 해시와 식별자 `{bcrypt}`를 저장한다. 같은 원문에도 salt로 서로 다른 해시가 생성된다. 향후 로그인은 `matches`로 비교한다.
- API의 사전 중복 검사 외에도 기존 DB UNIQUE 제약을 유지한다. 동시에 가입해 사전 검사를 통과한 경우 명명된 제약 오류를 409로 변환한다. 다른 DB 제약 실패를 중복 오류로 오인하지 않는다.
- 비밀번호·해시는 응답 DTO와 오류 상세에 포함하지 않는다. 요청 DTO의 `toString()`도 값을 숨긴다.
- 가입 시 기존 User 생성 메서드의 `PENDING_EMAIL`, `USER` 기본값을 사용한다. 기존 회원을 덮어쓰지 않는다. 탈퇴 유예 중 같은 이메일의 재가입 정책은 후속 인증·탈퇴 작업에서 구현한다.

## Security 범위

회원가입 **POST 한 경로만** 인증 없이 허용한다. JSON Content-Type 요청에 한해 해당 경로의 CSRF 검사를 제외하며 Controller도 `application/json`만 받는다. 폼·text/plain을 통한 CSRF 없는 요청은 403으로 거부한다. CORS 허용 범위는 추가하지 않는다. Tomcat의 ERROR 재디스패치만 허용해 기존 400/403 응답이 401로 덮어써지지 않도록 하며, `/error`로 직접 접근하는 요청을 공개하는 것은 아니다. 기존 Bearer 인증 처리와 다른 경로의 인증·쿠키 CSRF 보호는 유지한다. refresh/logout은 아직 구현하지 않았으며 CSRF 없는 POST는 기존대로 거부된다.

## 직접 실행

Java 21 환경에서 백엔드 폴더의 `./gradlew bootRun` 또는 IDE의 Application Run으로 실행한다. 기본 `local`은 H2이므로 Docker·PostgreSQL 없이 실행할 수 있다. 기존 프로세스가 8080을 사용 중이면 먼저 중지하거나 별도 포트로 실행한다. H2 데이터는 실행 중 유지되고 프로세스 종료 시 사라진다.

```bash
curl -i http://localhost:8080/api/v1/auth/signup \
  -H 'Content-Type: application/json' \
  -d '{"email":"member@example.com","password":"example-password","passwordConfirm":"example-password","nickname":"테스트회원"}'
```

예시 값은 테스트용이며 실제 비밀번호는 명령 이력·공유 문서에 남기지 않는다.

정상 응답은 201과 다음 구조다. ID와 requestId는 매번 달라진다.

```json
{
  "data": {
    "userId": "회원 UUID",
    "email": "member@example.com",
    "nickname": "테스트회원",
    "status": "PENDING_EMAIL"
  },
  "meta": {"requestId": "요청 UUID"}
}
```

같은 요청을 다시 보내면 409 `EMAIL_ALREADY_EXISTS`, 다른 이메일에 같은 닉네임이면 409 `NICKNAME_ALREADY_EXISTS`다. 비밀번호 확인 불일치·잘못된 이메일·빈 값·길이 초과는 400 `VALIDATION_ERROR`다. 오류 `details`는 필드명과 검증 이유만 담는다. 비밀번호 확인/바이트 검증의 필드명은 `passwordConfirmed`, `passwordWithinByteLimit`이다.

## 테스트와 한계

`./gradlew --no-daemon check bootJar`로 검증한다. SignupApiTests는 실제 Spring Context·Security·Service·Repository와 H2를 함께 사용해 익명 가입·해시·응답·중복·오류·경계값·기존 경로 보호를 확인한다. 각 MockMvc API 테스트는 롤백된다. SignupHttpTests는 임의 포트의 실제 Tomcat에서 잘못된 입력 400·쿠키 CSRF 403·미인증 401 응답이 보존되는지 확인한다. SignupServiceTests는 동시 가입 시 발생할 수 있는 DB 제약 예외 매핑과 다른 제약 오류의 보존을 검증한다. 이 단위 테스트는 실제 동시 트랜잭션 부하 검증을 대신하지 않는다. 별도 로컬 JAR의 HTTP 검증에서는 같은 이메일의 동시 가입 두 건이 201 한 건·409 한 건으로 처리되는 것을 확인했다.

PostgreSQL 전체 앱 실행은 타 도메인 마이그레이션 준비도 필요하다. 이번 검증을 PostgreSQL 전체 연동 검증으로 간주하지 않는다. 메일 발송과 인증 API를 구현하기 전에는 이메일 회원이 ACTIVE로 전환되거나 실제 로그인을 할 수 없다.

근거: [Spring Security 비밀번호 저장](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html), [CSRF 설명](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html). 실제 구현의 기준 계약은 [public-api.yaml](../../contracts/public-api.yaml)이다.
