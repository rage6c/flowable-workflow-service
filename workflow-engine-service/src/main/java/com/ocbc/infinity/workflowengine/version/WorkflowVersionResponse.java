package com.ocbc.infinity.workflowengine.version;

public record WorkflowVersionResponse(
        String workflowKey,
        Integer versionNo,
        String status,
        String flowableProcessDefinitionId
) {
}
