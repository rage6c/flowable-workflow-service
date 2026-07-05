package com.ocbc.infinity.workflowengine.callback;

public record WorkflowCallbackResponse(
        String backendCorrelationId,
        String status,
        boolean processed
) {
}
