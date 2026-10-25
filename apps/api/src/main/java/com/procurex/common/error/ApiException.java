package com.procurex.common.error;

import org.springframework.http.HttpStatus;

import java.util.List;

public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;
    private final List<ApiErrorResponse.FieldViolation> fieldErrors;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
        this.errorCode = status.name();
        this.fieldErrors = List.of();
    }

    public ApiException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
        this.fieldErrors = List.of();
    }

    public ApiException(HttpStatus status, String errorCode, String message, List<ApiErrorResponse.FieldViolation> fieldErrors) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
        this.fieldErrors = fieldErrors != null ? fieldErrors : List.of();
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public List<ApiErrorResponse.FieldViolation> getFieldErrors() {
        return fieldErrors;
    }
}
