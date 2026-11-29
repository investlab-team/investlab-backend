package com.investlab.identity.api;

import com.investlab.identity.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "investlab.jwt.secret-base64=dGVzdC1vbmx5LWtleS1ub3QtZm9yLXByb2R1Y3Rpb24=")
@ActiveProfiles("local")
@AutoConfigureMockMvc
@Transactional
class SignupApiTests {
    private static final String URL = "/api/v1/auth/signup";
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;

    private String body(String email, String password, String confirm, String nickname) {
        return """
            {"email":"%s","password":"%s","passwordConfirm":"%s","nickname":"%s"}
            """.formatted(email, password, confirm, nickname);
    }

    @Test void anonymousSignupStoresHashAndReturnsOnlyPublicFields() throws Exception {
        var response = mvc.perform(post(URL).contentType("application/json")
                .content(body("  Member@Example.com  ", "password123", "password123", "회원")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.userId").isNotEmpty())
            .andExpect(jsonPath("$.data.email").value("member@example.com"))
            .andExpect(jsonPath("$.data.nickname").value("회원"))
            .andExpect(jsonPath("$.data.status").value("PENDING_EMAIL"))
            .andExpect(jsonPath("$.meta.requestId").isNotEmpty())
            .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.data.accessToken").doesNotExist())
            .andExpect(header().doesNotExist("Set-Cookie")).andReturn();
        assertThat(response.getResponse().getContentAsString()).doesNotContain("password123");
        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, "member@example.com");
        assertThat(hash).startsWith("{bcrypt}").isNotEqualTo("password123");
        assertThat(passwords.matches("password123", hash)).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM accounts", Long.class)).isZero();
    }

    @Test void duplicateEmailIsCaseInsensitive() throws Exception {
        mvc.perform(post(URL).contentType("application/json")
            .content(body("first@example.com", "password123", "password123", "첫회원")))
            .andExpect(status().isCreated());
        mvc.perform(post(URL).contentType("application/json")
            .content(body("FIRST@example.com", "password123", "password123", "둘째회원")))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("EMAIL_ALREADY_EXISTS"));
        assertThat(users.count()).isEqualTo(1);
    }

    @Test void duplicateNicknameIsRejected() throws Exception {
        mvc.perform(post(URL).contentType("application/json")
            .content(body("first@example.com", "password123", "password123", "같은닉네임")))
            .andExpect(status().isCreated());
        mvc.perform(post(URL).contentType("application/json")
            .content(body("second@example.com", "password123", "password123", "같은닉네임")))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("NICKNAME_ALREADY_EXISTS"));
        assertThat(users.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}",
        "{\"email\":\"invalid\",\"password\":\"password123\",\"passwordConfirm\":\"password123\",\"nickname\":\"회원\"}",
        "{\"email\":\"a@example.com\",\"password\":\"short\",\"passwordConfirm\":\"short\",\"nickname\":\"회원\"}",
        "{\"email\":\"a@example.com\",\"password\":\"password123\",\"passwordConfirm\":\"different\",\"nickname\":\"회원\"}",
        "{\"email\":\"a@example.com\",\"password\":\"password123\",\"passwordConfirm\":\"password123\",\"nickname\":\"한\"}",
        "{not-json"
    })
    void invalidRequestsDoNotPersistOrEchoPasswords(String content) throws Exception {
        var response = mvc.perform(post(URL).contentType("application/json").content(content))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.requestId").isNotEmpty()).andReturn();
        assertThat(response.getResponse().getContentAsString()).doesNotContain("password123", "different", "short", "rejectedValue");
        assertThat(users.count()).isZero();
    }

    @Test void bcryptByteLimitRejectsMultibyteOverflow() throws Exception {
        String password = "가".repeat(25);
        mvc.perform(post(URL).contentType("application/json").content(body("a@example.com", password, password, "회원")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        assertThat(users.count()).isZero();
    }

    @Test void acceptsExactPasswordAndNicknameLengthLimits() throws Exception {
        String password = "a".repeat(72);
        mvc.perform(post(URL).contentType("application/json;charset=UTF-8")
            .content(body("a@example.com", password, password, "가".repeat(30))))
            .andExpect(status().isCreated());
    }

    @Test void signupDoesNotOpenOtherRoutesOrDisableCookieCsrf() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/accounts")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/logout")).andExpect(status().isForbidden());
        mvc.perform(post(URL).contentType("text/plain").content("{}"))
            .andExpect(status().isForbidden());
        mvc.perform(post(URL).contentType("application/x-www-form-urlencoded").param("email", "a@example.com"))
            .andExpect(status().isForbidden());
    }
}
