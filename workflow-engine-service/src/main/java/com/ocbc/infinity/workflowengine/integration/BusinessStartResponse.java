package com.ocbc.infinity.workflowengine.integration;

import java.util.List;
import java.util.Map;

public record BusinessStartResponse(
        boolean accepted,
        String requestId,
        String requestNumber,
        String businessStatus,
        Map<String, Object> variables,
        List<String> candidateUsers,
        List<String> candidateGroups
) {
}
