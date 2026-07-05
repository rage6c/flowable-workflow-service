package com.ocbc.infinity.workflowengine.exception;

import java.time.Instant;
import java.util.List;

public record ErrorResponse(
        Instant timestamp,
        String correlationId,
        ErrorCode errorCode,
        String message,
        List<String> details
) {
}
