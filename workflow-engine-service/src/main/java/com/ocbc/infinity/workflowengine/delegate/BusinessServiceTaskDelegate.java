package com.ocbc.infinity.workflowengine.delegate;

import java.util.HashMap;

import com.ocbc.infinity.workflowengine.integration.ServiceTaskRequest;
import com.ocbc.infinity.workflowengine.integration.WorkflowBusinessClient;
import org.flowable.common.engine.api.delegate.Expression;
import org.flowable.engine.delegate.DelegateExecution;
import org.flowable.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

@Component("businessServiceTaskDelegate")
public class BusinessServiceTaskDelegate implements JavaDelegate {

    private final WorkflowBusinessClient businessClient;
    private Expression operation;

    public BusinessServiceTaskDelegate(WorkflowBusinessClient businessClient) {
        this.businessClient = businessClient;
    }

    @Override
    public void execute(DelegateExecution execution) {
        var variables = new HashMap<>(execution.getVariables());
        var response = businessClient.executeServiceTask(new ServiceTaskRequest(
                stringVariable(variables, "workflowKey"),
                intVariable(variables, "workflowVersion"),
                execution.getProcessInstanceId(),
                execution.getProcessInstanceBusinessKey(),
                execution.getCurrentActivityId(),
                operation == null ? execution.getCurrentActivityId() : String.valueOf(operation.getValue(execution)),
                variables
        ));
        if (response.variables() != null) {
            response.variables().forEach(execution::setVariable);
        }
        if (response.businessStatus() != null) {
            execution.setVariable("currentBusinessStatus", response.businessStatus());
        }
        if (response.backendCorrelationId() != null) {
            execution.setVariable("backendCorrelationId", response.backendCorrelationId());
            execution.setVariable("backendStatus", response.status());
        }
    }

    private static String stringVariable(HashMap<String, Object> variables, String name) {
        var value = variables.get(name);
        return value == null ? null : String.valueOf(value);
    }

    private static Integer intVariable(HashMap<String, Object> variables, String name) {
        var value = variables.get(name);
        if (value instanceof Number number) {
            return number.intValue();
        }
        return value == null ? null : Integer.valueOf(String.valueOf(value));
    }
}
