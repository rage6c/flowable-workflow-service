package com.ocbc.infinity.workflowengine.task;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;

public record CompleteTaskRequest(
        @NotBlank String actionCode,
        String remarks,
        Map<String, Object> formData
) {
}
