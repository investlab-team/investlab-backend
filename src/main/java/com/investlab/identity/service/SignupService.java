package com.investlab.identity.service;

import com.investlab.identity.api.SignupRequest;
import com.investlab.identity.api.SignupResult;
import com.investlab.identity.domain.User;
import com.investlab.identity.repository.UserRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

@Service
public class SignupService {
    private final UserRepository users;
    private final PasswordEncoder passwords;

    public SignupService(UserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    @Transactional
    public SignupResult signup(SignupRequest request) {
        String email = User.normalizeEmail(request.email());
        if (users.existsByEmailIgnoreCase(email)) throw SignupConflictException.email();
        if (users.existsByNickname(request.nickname())) throw SignupConflictException.nickname();

        User user = User.registerWithEmail(email, passwords.encode(request.password()), request.nickname());
        try {
            return SignupResult.from(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            // 사전 조회 뒤 동시에 가입한 경우도 DB UNIQUE 제약으로 판별합니다.
            // 실패한 트랜잭션에서 재조회하지 않습니다.
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
                    String constraint = violation.getConstraintName().toLowerCase(Locale.ROOT);
                    if (constraint.contains("users_email_uq")) throw SignupConflictException.email();
                    if (constraint.contains("users_nickname_uq")) throw SignupConflictException.nickname();
                }
            }
            throw exception;
        }
    }
}
