package com.ocbc.infinity.workflowengine.task;

public record CompleteTaskResponse(
        String taskId,
        String actionCode,
        String decision,
        String businessStatus,
        boolean completed
) {
}
