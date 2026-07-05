package com.ocbc.infinity.workflowengine.variable;

import java.util.Map;

import com.ocbc.infinity.workflowengine.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workflow-engine/process-instances/{processInstanceId}/variables")
public class VariableController {

    private final WorkflowVariableService variableService;

    public VariableController(WorkflowVariableService variableService) {
        this.variableService = variableService;
    }

    @GetMapping
    public ApiResponse<Map<String, Object>> variables(@PathVariable String processInstanceId) {
        return ApiResponse.ok(variableService.processVariables(processInstanceId));
    }

    @PutMapping
    public ApiResponse<Void> setVariables(
            @PathVariable String processInstanceId,
            @RequestBody Map<String, Object> variables
    ) {
        variableService.setProcessVariables(processInstanceId, variables);
        return ApiResponse.ok(null);
    }
}
