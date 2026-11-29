package com.investlab.identity.service;

import com.investlab.identity.api.SignupRequest;
import com.investlab.identity.domain.User;
import com.investlab.identity.repository.UserRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.sql.SQLException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SignupServiceTests {
    @ParameterizedTest
    @CsvSource({"users_email_uq,EMAIL_ALREADY_EXISTS", "users_nickname_uq,NICKNAME_ALREADY_EXISTS"})
    void mapsUniqueConstraintRaceWithoutQueryingFailedTransaction(String constraint, String code) {
        var users = mock(UserRepository.class);
        var passwords = mock(PasswordEncoder.class);
        when(passwords.encode("password123")).thenReturn("encoded");
        when(users.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("conflict",
            new ConstraintViolationException("conflict", new SQLException(), constraint)));
        var service = new SignupService(users, passwords);
        assertThatThrownBy(() -> service.signup(new SignupRequest("a@example.com", "password123", "password123", "회원")))
            .isInstanceOfSatisfying(SignupConflictException.class, e -> assertThat(e.getCode()).isEqualTo(code));
        verify(users, times(1)).existsByEmailIgnoreCase("a@example.com");
        verify(users, times(1)).existsByNickname("회원");
        verify(users).saveAndFlush(any(User.class));
        verifyNoMoreInteractions(users);
    }

    @Test void doesNotMislabelUnknownIntegrityFailuresAsDuplicates() {
        var users = mock(UserRepository.class);
        var passwords = mock(PasswordEncoder.class);
        when(passwords.encode(anyString())).thenReturn("encoded");
        var failure = new DataIntegrityViolationException("other constraint");
        when(users.saveAndFlush(any(User.class))).thenThrow(failure);
        assertThatThrownBy(() -> new SignupService(users, passwords)
            .signup(new SignupRequest("a@example.com", "password123", "password123", "회원"))).isSameAs(failure);
    }
}
