package com.ocbc.infinity.workflowengine.integration;

import java.util.Map;

public record ServiceTaskResponse(
        String mode,
        String status,
        String backendCorrelationId,
        Long callbackTimeoutSeconds,
        String businessStatus,
        Map<String, Object> variables,
        String message
) {
}
