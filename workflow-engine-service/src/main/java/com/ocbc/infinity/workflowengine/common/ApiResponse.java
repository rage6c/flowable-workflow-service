package com.ocbc.infinity.workflowengine.common;

import java.time.Instant;

public record ApiResponse<T>(
        Instant timestamp,
        String correlationId,
        T data
) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(Instant.now(), null, data);
    }
}
