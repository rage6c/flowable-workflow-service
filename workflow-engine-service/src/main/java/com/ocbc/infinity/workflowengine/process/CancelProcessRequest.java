package com.ocbc.infinity.workflowengine.process;

import jakarta.validation.constraints.NotBlank;

public record CancelProcessRequest(
        @NotBlank String reason,
        String actionCode
) {
}
