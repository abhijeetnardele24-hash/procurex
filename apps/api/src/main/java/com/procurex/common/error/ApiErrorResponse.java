package com.procurex.common.error;

import java.time.Instant;
import java.util.List;

public record ApiErrorResponse(
    String code,
    String message,
    List<FieldViolation> fieldErrors,
    Instant timestamp,
    String correlationId
) {
    public static ApiErrorResponse of(String code, String message, String correlationId) {
        return new ApiErrorResponse(code, message, List.of(), Instant.now(), correlationId);
    }

    public static ApiErrorResponse of(String code, String message, List<FieldViolation> fieldErrors, String correlationId) {
        return new ApiErrorResponse(code, message, fieldErrors, Instant.now(), correlationId);
    }

    public record FieldViolation(String field, String code, String message) {}
}
