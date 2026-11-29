package com.investlab.identity.service;

public class SignupConflictException extends RuntimeException {
    private final String code;

    private SignupConflictException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() { return code; }

    public static SignupConflictException email() {
        return new SignupConflictException("EMAIL_ALREADY_EXISTS", "이미 사용 중인 이메일입니다.");
    }

    public static SignupConflictException nickname() {
        return new SignupConflictException("NICKNAME_ALREADY_EXISTS", "이미 사용 중인 닉네임입니다.");
    }
}
