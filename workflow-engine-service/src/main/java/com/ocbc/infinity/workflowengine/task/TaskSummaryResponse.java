package com.ocbc.infinity.workflowengine.task;

import java.time.Instant;
import java.util.List;

public record TaskSummaryResponse(
        String taskId,
        String processInstanceId,
        String taskDefinitionKey,
        String name,
        String assignee,
        Instant createdOn,
        List<String> candidateUsers,
        List<String> candidateGroups
) {
}
