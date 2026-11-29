package com.investlab.identity.api;

import com.investlab.identity.service.SignupConflictException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.List;
import java.util.UUID;

@RestControllerAdvice(assignableTypes = SignupController.class)
public class SignupExceptionHandler {
    public record Detail(String field, String reason) {}
    public record Error(String code, String message, List<Detail> details) {}
    public record ErrorResponse(Error error, String requestId) {}

    @ExceptionHandler(SignupConflictException.class)
    ResponseEntity<ErrorResponse> conflict(SignupConflictException exception) {
        return response(409, exception.getCode(), exception.getMessage(), List.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> validation(MethodArgumentNotValidException exception) {
        // rejectedValue나 요청 객체를 응답에 담지 않아 비밀번호 노출을 방지합니다.
        var details = exception.getBindingResult().getFieldErrors().stream()
            .map(error -> new Detail(error.getField(), error.getDefaultMessage())).toList();
        return response(400, "VALIDATION_ERROR", "입력값을 확인해 주세요.", details);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorResponse> unreadable() {
        return response(400, "VALIDATION_ERROR", "올바른 JSON 요청 본문이 필요합니다.", List.of());
    }

    private ResponseEntity<ErrorResponse> response(int status, String code, String message, List<Detail> details) {
        return ResponseEntity.status(status)
            .body(new ErrorResponse(new Error(code, message, details), UUID.randomUUID().toString()));
    }
}
