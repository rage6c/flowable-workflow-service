package com.ocbc.infinity.workflowengine.variable;

import java.util.Map;

import org.flowable.engine.RuntimeService;
import org.springframework.stereotype.Service;

@Service
public class WorkflowVariableService {

    private final RuntimeService runtimeService;

    public WorkflowVariableService(RuntimeService runtimeService) {
        this.runtimeService = runtimeService;
    }

    public Map<String, Object> processVariables(String processInstanceId) {
        return runtimeService.getVariables(processInstanceId);
    }

    public void setProcessVariables(String processInstanceId, Map<String, Object> variables) {
        runtimeService.setVariables(processInstanceId, variables);
    }
}
