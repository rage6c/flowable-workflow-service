package com.ocbc.infinity.workflowengine.integration;

import java.util.List;
import java.util.Map;

public record ActionEvaluationResponse(
        String decision,
        String businessStatus,
        String nextState,
        Route route,
        Map<String, Object> variables,
        List<String> candidateUsers,
        List<String> candidateGroups,
        String errorCode,
        String message
) {
    public boolean success() {
        return "SUCCESS".equalsIgnoreCase(decision);
    }

    public boolean completeCurrentTask() {
        return route == null || route.completeCurrentTask();
    }

    public record Route(boolean bypassTAApproval, boolean completeCurrentTask) {
    }
}
