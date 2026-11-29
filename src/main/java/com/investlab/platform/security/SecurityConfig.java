package com.investlab.platform.security;

import java.util.Base64;
import javax.crypto.spec.SecretKeySpec;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // 가입은 쿠키 인증을 사용하지 않는 JSON 전용 POST입니다. 다른 쿠키 경로의 CSRF는 유지합니다.
            .csrf(csrf -> csrf.ignoringRequestMatchers(request -> {
                boolean signup = "POST".equals(request.getMethod())
                    && (request.getContextPath() + "/api/v1/auth/signup").equals(request.getRequestURI())
                    && request.getContentType() != null
                    && MediaType.APPLICATION_JSON_VALUE.equalsIgnoreCase(request.getContentType().split(";", 2)[0].strip());
                String auth = request.getHeader("Authorization");
                return signup || (request.getRequestURI().startsWith("/api/v1/")
                    && auth != null && auth.startsWith("Bearer "));
            }))
            .authorizeHttpRequests(auth -> auth
                // 오류 응답 재디스패치가 원래의 400/403을 401로 덮어쓰지 않도록 합니다.
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers("/actuator/health").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/signup").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()))
            .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    JwtDecoder jwtDecoder(@Value("${investlab.jwt.secret-base64}") String secret,
                          @Value("${investlab.jwt.issuer}") String issuer,
                          @Value("${investlab.jwt.audience}") String audience) {
        byte[] key = Base64.getDecoder().decode(secret);
        if (key.length < 32) {
            throw new IllegalArgumentException("JWT signing key must contain at least 32 bytes");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(key, "HmacSHA256"))
            .macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(issuer),
            new JwtClaimValidator<java.util.List<String>>("aud", audiences ->
                audiences != null && audiences.contains(audience))));
        return decoder;
    }
}
