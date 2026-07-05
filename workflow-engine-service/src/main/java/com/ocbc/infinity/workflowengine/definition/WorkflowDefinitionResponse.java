package com.ocbc.infinity.workflowengine.definition;

public record WorkflowDefinitionResponse(
        String workflowKey,
        String displayName,
        String description,
        String prefix,
        Long activeVersionId,
        String status
) {
}
