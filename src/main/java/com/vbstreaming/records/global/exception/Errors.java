package com.vbstreaming.records.global.exception;

import org.springframework.http.HttpStatus;

public final class Errors {
    private Errors() { }

    private record FixedStatusCode(String code, String message, HttpStatus httpStatus) implements StatusCode {
        @Override public String getCode() { return code; }
        @Override public String getMessage() { return message; }
        @Override public HttpStatus getHttpStatus() { return httpStatus; }
    }

    private static ApplicationException of(HttpStatus status, String code, String message) {
        return ApplicationException.of(new FixedStatusCode(code, message, status));
    }

    public static ApplicationException invalidToken() {
        return of(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "유효하지 않은 인증 토큰입니다.");
    }

    public static ApplicationException invalidCredentials() {
        return of(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다.");
    }

    public static ApplicationException invalidPassword() {
        return of(HttpStatus.FORBIDDEN, "INVALID_PASSWORD", "비밀번호가 올바르지 않습니다.");
    }

    public static ApplicationException duplicateEmail() {
        return of(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "이미 사용 중인 이메일입니다.");
    }

    public static ApplicationException emailNotVerified() {
        return of(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", "이메일 인증이 필요합니다.");
    }

    public static ApplicationException invalidEmailToken() {
        return of(HttpStatus.BAD_REQUEST, "INVALID_OR_EXPIRED_EMAIL_TOKEN", "유효하지 않거나 만료된 인증 코드입니다.");
    }

    public static ApplicationException emailDeliveryFailed() {
        return of(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_DELIVERY_FAILED", "인증 이메일을 보내지 못했습니다.");
    }

    public static ApplicationException assignmentNotFound() {
        return of(HttpStatus.NOT_FOUND, "ASSIGNMENT_NOT_FOUND", "과제를 찾을 수 없습니다.");
    }

    public static ApplicationException assignmentShareNotFound() {
        return of(HttpStatus.NOT_FOUND, "ASSIGNMENT_SHARE_NOT_FOUND", "공유 링크를 찾을 수 없습니다.");
    }

    public static ApplicationException notificationNotFound() {
        return of(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND", "알림을 찾을 수 없습니다.");
    }

    public static ApplicationException invalidImage() {
        return of(HttpStatus.BAD_REQUEST, "INVALID_IMAGE", "처리할 수 없는 이미지입니다.");
    }

    public static ApplicationException extractionDisabled() {
        return of(HttpStatus.SERVICE_UNAVAILABLE, "AI_EXTRACTION_DISABLED", "사진 과제 추출 기능을 사용할 수 없습니다.");
    }

    public static ApplicationException extractionFailed() {
        return of(HttpStatus.BAD_GATEWAY, "AI_EXTRACTION_FAILED", "사진에서 과제 정보를 추출하지 못했습니다.");
    }

    public static ApplicationException rateLimited() {
        return of(HttpStatus.TOO_MANY_REQUESTS, "AI_RATE_LIMITED", "사진 추출 요청 한도를 초과했습니다.");
    }

    public static ApplicationException validation() {
        return of(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "요청 값이 올바르지 않습니다.");
    }
}
