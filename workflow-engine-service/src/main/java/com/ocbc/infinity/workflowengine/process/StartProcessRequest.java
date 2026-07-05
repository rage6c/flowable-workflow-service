package com.ocbc.infinity.workflowengine.process;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;

public record StartProcessRequest(
        @NotBlank String workflowKey,
        String businessKey,
        Map<String, Object> formData
) {
}
