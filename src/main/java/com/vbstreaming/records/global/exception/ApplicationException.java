package com.vbstreaming.records.global.exception;

import lombok.Getter;

@Getter
public class ApplicationException extends RuntimeException {
    private final StatusCode statusCode;

    public ApplicationException(StatusCode statusCode) { super(statusCode.getMessage()); this.statusCode = statusCode; }
    public ApplicationException(StatusCode statusCode, Throwable cause) { super(statusCode.getMessage(), cause); this.statusCode = statusCode; }
    public ApplicationException(StatusCode statusCode, String message) { super(message); this.statusCode = statusCode; }
    public ApplicationException(StatusCode statusCode, String message, Throwable cause) { super(message, cause); this.statusCode = statusCode; }

    public static ApplicationException of(StatusCode statusCode) { return new ApplicationException(statusCode); }
    public static ApplicationException of(StatusCode statusCode, Throwable cause) { return new ApplicationException(statusCode, cause); }
    public static ApplicationException of(StatusCode statusCode, String message) { return new ApplicationException(statusCode, message); }
    public static ApplicationException of(StatusCode statusCode, String message, Throwable cause) { return new ApplicationException(statusCode, message, cause); }
}
