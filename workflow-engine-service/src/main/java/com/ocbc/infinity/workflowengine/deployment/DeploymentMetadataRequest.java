package com.ocbc.infinity.workflowengine.deployment;

import jakarta.validation.constraints.NotBlank;

public record DeploymentMetadataRequest(
        @NotBlank String workflowKey,
        @NotBlank String displayName,
        String description,
        String prefix,
        String migrationPolicy,
        boolean activate
) {
}
