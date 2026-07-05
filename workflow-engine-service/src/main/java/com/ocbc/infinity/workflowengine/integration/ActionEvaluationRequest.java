package com.ocbc.infinity.workflowengine.integration;

import java.util.List;
import java.util.Map;

public record ActionEvaluationRequest(
        String workflowKey,
        Integer workflowVersion,
        String processInstanceId,
        String taskId,
        String currentState,
        String actionCode,
        String remarks,
        Actor actor,
        Map<String, Object> formData,
        Map<String, Object> variables
) {
    public record Actor(String userId, List<String> groups) {
    }
}
