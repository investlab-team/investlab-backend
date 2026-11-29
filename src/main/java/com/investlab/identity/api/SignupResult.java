package com.investlab.identity.api;

import com.investlab.identity.domain.User;
import com.investlab.identity.domain.UserStatus;
import java.util.UUID;

public record SignupResult(UUID userId, String email, String nickname, UserStatus status) {
    public static SignupResult from(User user) {
        return new SignupResult(user.getId(), user.getEmail(), user.getNickname(), user.getStatus());
    }
}
