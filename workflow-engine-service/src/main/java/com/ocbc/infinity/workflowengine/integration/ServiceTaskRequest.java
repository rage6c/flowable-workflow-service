package com.ocbc.infinity.workflowengine.integration;

import java.util.Map;

public record ServiceTaskRequest(
        String workflowKey,
        Integer workflowVersion,
        String processInstanceId,
        String businessKey,
        String activityId,
        String operation,
        Map<String, Object> variables
) {
}
