package com.ocbc.infinity.workflowengine.integration;

import java.util.List;
import java.util.Map;

public record BusinessStartRequest(
        String workflowKey,
        Integer workflowVersion,
        String businessKey,
        Actor actor,
        Map<String, Object> formData
) {
    public record Actor(String userId, String name, List<String> groups) {
    }
}
