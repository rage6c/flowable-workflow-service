package com.ocbc.infinity.workflowengine.process;

import java.util.List;
import java.util.Map;

public record ProcessInstanceResponse(
        String processInstanceId,
        String workflowKey,
        Integer workflowVersion,
        String businessKey,
        String businessStatus,
        List<String> currentActivities,
        Map<String, Object> variables
) {
}
