package com.procurex.common.error;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException ex, HttpServletRequest request) {
        String correlationId = getOrCreateCorrelationId();
        log.warn("API Exception [{}]: {} - correlationId: {}", ex.getErrorCode(), ex.getMessage(), correlationId);
        ApiErrorResponse body = ApiErrorResponse.of(ex.getErrorCode(), ex.getMessage(), ex.getFieldErrors(), correlationId);
        return ResponseEntity.status(ex.getStatus()).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationException(MethodArgumentNotValidException ex) {
        String correlationId = getOrCreateCorrelationId();
        List<ApiErrorResponse.FieldViolation> violations = new ArrayList<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            violations.add(new ApiErrorResponse.FieldViolation(fe.getField(), fe.getCode(), fe.getDefaultMessage()));
        }
        log.warn("Validation error: {} violations - correlationId: {}", violations.size(), correlationId);
        ApiErrorResponse body = ApiErrorResponse.of("VALIDATION_FAILED", "One or more input fields are invalid.", violations, correlationId);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        String correlationId = getOrCreateCorrelationId();
        log.warn("Access denied: {} - correlationId: {}", ex.getMessage(), correlationId);
        ApiErrorResponse body = ApiErrorResponse.of("FORBIDDEN", "You do not have permission to perform this action.", correlationId);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiErrorResponse> handleOptimisticLocking(OptimisticLockingFailureException ex) {
        String correlationId = getOrCreateCorrelationId();
        log.warn("Stale update conflict: {} - correlationId: {}", ex.getMessage(), correlationId);
        ApiErrorResponse body = ApiErrorResponse.of("CONFLICT_STALE_RECORD", "The record was modified by another operation. Please refresh and retry.", correlationId);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleGeneralException(Exception ex) {
        String correlationId = getOrCreateCorrelationId();
        log.error("Unhandled server exception - correlationId: {}", correlationId, ex);
        ApiErrorResponse body = ApiErrorResponse.of("INTERNAL_SERVER_ERROR", "An unexpected error occurred. Please contact support with correlation ID: " + correlationId, correlationId);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

    private String getOrCreateCorrelationId() {
        String cid = MDC.get("correlationId");
        if (cid == null || cid.isBlank()) {
            cid = UUID.randomUUID().toString();
            MDC.put("correlationId", cid);
        }
        return cid;
    }
}
