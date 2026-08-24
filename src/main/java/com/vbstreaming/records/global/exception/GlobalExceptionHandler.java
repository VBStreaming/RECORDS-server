package com.vbstreaming.records.global.exception;

import com.vbstreaming.records.global.response.BaseResponse;
import com.vbstreaming.records.global.response.ErrorResponse;
import jakarta.validation.ConstraintViolationException;
import com.vbstreaming.records.global.exception.status.CommonStatusCode;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.BindException;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.http.converter.HttpMessageNotReadableException;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    @ExceptionHandler(ApplicationException.class)
    public ResponseEntity<BaseResponse<ErrorResponse>> handleApplicationException(ApplicationException exception) {
        StatusCode statusCode = exception.getStatusCode();
        return response(statusCode.getHttpStatus(), ErrorResponse.of(
                statusCode.getHttpStatus().value(), statusCode.getCode(), exception.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<BaseResponse<ErrorResponse>> handleMethodArgumentNotValid(MethodArgumentNotValidException exception) {
        return validationResponse(exception.getBindingResult());
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<BaseResponse<ErrorResponse>> handleBindException(BindException exception) {
        return validationResponse(exception.getBindingResult());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<BaseResponse<ErrorResponse>> handleConstraintViolation(ConstraintViolationException exception) {
        Map<String, String> details = new LinkedHashMap<>();
        exception.getConstraintViolations().forEach(violation ->
                details.putIfAbsent(violation.getPropertyPath().toString(), violation.getMessage()));
        return validationResponse(details);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<BaseResponse<ErrorResponse>> handleHandlerMethodValidation(HandlerMethodValidationException exception) {
        Map<String, String> details = new LinkedHashMap<>();
        for (ParameterValidationResult result : exception.getParameterValidationResults()) {
            String name = result.getMethodParameter().getParameterName();
            result.getResolvableErrors().forEach(error ->
                    details.putIfAbsent(name == null ? "parameter" : name, error.getDefaultMessage()));
        }
        return validationResponse(details);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<BaseResponse<ErrorResponse>> handleInvalidArgument(Exception exception) {
        Map<String, String> details = new LinkedHashMap<>();
        if (exception instanceof MissingServletRequestParameterException missing) {
            details.put(missing.getParameterName(), "필수 요청 파라미터입니다.");
        } else if (exception instanceof MethodArgumentTypeMismatchException mismatch) {
            details.put(mismatch.getName(), "요청 값의 형식을 확인해 주세요.");
        } else {
            details.put("request", "JSON 요청 형식을 확인해 주세요.");
        }
        return validationResponse(details);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<BaseResponse<ErrorResponse>> handleMethodNotAllowed() {
        return response(HttpStatus.METHOD_NOT_ALLOWED, ErrorResponse.of(405, "METHOD_NOT_ALLOWED", "허용되지 않은 HTTP 메서드입니다."));
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<BaseResponse<ErrorResponse>> handleNotFound() {
        return response(HttpStatus.NOT_FOUND, ErrorResponse.of(404, "NOT_FOUND", "요청한 API를 찾을 수 없습니다."));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<BaseResponse<ErrorResponse>> handleDatabase(DataAccessException exception) {
        log.error("Database request failed", exception);
        return response(HttpStatus.SERVICE_UNAVAILABLE, ErrorResponse.of(503, "DATABASE_UNAVAILABLE", "데이터베이스에 일시적으로 연결할 수 없습니다."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<BaseResponse<ErrorResponse>> handleException(Exception exception) {
        log.error("Unhandled request error", exception);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, ErrorResponse.of(500,
                CommonStatusCode.INTERNAL_SERVER_ERROR.getCode(), CommonStatusCode.INTERNAL_SERVER_ERROR.getMessage()));
    }

    private static ResponseEntity<BaseResponse<ErrorResponse>> response(HttpStatus status, ErrorResponse error) {
        var builder = ResponseEntity.status(status);
        if (status == HttpStatus.UNAUTHORIZED) builder.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        return builder.body(new BaseResponse<>(error));
    }

    private static ResponseEntity<BaseResponse<ErrorResponse>> validationResponse(BindingResult bindingResult) {
        Map<String, String> details = new LinkedHashMap<>();
        bindingResult.getFieldErrors()
                .forEach(error -> details.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return validationResponse(details);
    }

    private static ResponseEntity<BaseResponse<ErrorResponse>> validationResponse(Map<String, String> details) {
        return response(HttpStatus.UNPROCESSABLE_ENTITY,
                ErrorResponse.of(422, "VALIDATION_ERROR", "요청 값이 올바르지 않습니다.", details));
    }
}
