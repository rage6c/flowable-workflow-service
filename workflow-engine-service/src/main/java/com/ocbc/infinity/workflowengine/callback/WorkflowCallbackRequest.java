package com.ocbc.infinity.workflowengine.callback;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;

public record WorkflowCallbackRequest(
        @NotBlank String backendCorrelationId,
        @NotBlank String workflowKey,
        @NotBlank String processInstanceId,
        String activityId,
        @NotBlank String status,
        String businessStatus,
        Map<String, Object> variables,
        String message
) {
}
