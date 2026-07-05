package com.ocbc.infinity.workflowengine.deployment;

public record WorkflowDeploymentResponse(
        String workflowKey,
        Integer versionNo,
        String flowableDeploymentId,
        String flowableProcessDefinitionId,
        String status
) {
}
