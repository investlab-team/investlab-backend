package com.investlab.platform.api;

import java.util.UUID;

public record ApiResponse<T>(T data, Meta meta) {
    public record Meta(String requestId) {}

    public static <T> ApiResponse<T> of(T data) {
        return new ApiResponse<>(data, new Meta(UUID.randomUUID().toString()));
    }
}
