package com.vbstreaming.records.global.exception;

import org.springframework.http.HttpStatus;

public interface StatusCode {
    String getMessage();
    HttpStatus getHttpStatus();
    String getCode();
}
