package com.ocbc.infinity.workflowengine.delegate;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;

import com.ocbc.infinity.workflowengine.callback.CallbackCorrelationEntity;
import com.ocbc.infinity.workflowengine.callback.CallbackCorrelationRepository;
import com.ocbc.infinity.workflowengine.callback.CallbackStatus;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import com.ocbc.infinity.workflowengine.integration.ServiceTaskRequest;
import com.ocbc.infinity.workflowengine.integration.WorkflowBusinessClient;
import org.flowable.common.engine.api.delegate.Expression;
import org.flowable.engine.delegate.DelegateExecution;
import org.flowable.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

@Component("businessServiceTaskDelegate")
public class BusinessServiceTaskDelegate implements JavaDelegate {

    private final WorkflowBusinessClient businessClient;
    private final CallbackCorrelationRepository callbackCorrelationRepository;
    private final WorkflowEngineProperties properties;
    private final Clock clock;
    private Expression operation;

    public BusinessServiceTaskDelegate(
            WorkflowBusinessClient businessClient,
            CallbackCorrelationRepository callbackCorrelationRepository,
            WorkflowEngineProperties properties,
            Clock clock
    ) {
        this.businessClient = businessClient;
        this.callbackCorrelationRepository = callbackCorrelationRepository;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void execute(DelegateExecution execution) {
        var variables = new HashMap<>(execution.getVariables());
        var operationName = operation == null ? execution.getCurrentActivityId() : String.valueOf(operation.getValue(execution));
        var request = new ServiceTaskRequest(
                stringVariable(variables, "workflowKey"),
                intVariable(variables, "workflowVersion"),
                execution.getProcessInstanceId(),
                execution.getProcessInstanceBusinessKey(),
                execution.getCurrentActivityId(),
                operationName,
                variables
        );
        var response = businessClient.executeServiceTask(request);
        if (response.variables() != null) {
            response.variables().forEach(execution::setVariable);
        }
        if (response.businessStatus() != null) {
            execution.setVariable("currentBusinessStatus", response.businessStatus());
        }
        if (response.backendCorrelationId() != null) {
            execution.setVariable("backendCorrelationId", response.backendCorrelationId());
            execution.setVariable("backendStatus", response.status());
            persistCallbackCorrelation(execution, request, response.backendCorrelationId());
        }
    }

    private void persistCallbackCorrelation(
            DelegateExecution execution,
            ServiceTaskRequest request,
            String backendCorrelationId
    ) {
        var now = Instant.now(clock);
        var correlation = new CallbackCorrelationEntity();
        correlation.setBackendCorrelationId(backendCorrelationId);
        correlation.setWorkflowKey(request.workflowKey());
        correlation.setWorkflowVersion(request.workflowVersion());
        correlation.setProcessInstanceId(execution.getProcessInstanceId());
        correlation.setExecutionId(execution.getId());
        correlation.setActivityId(execution.getCurrentActivityId());
        correlation.setOperation(request.operation());
        correlation.setStatus(CallbackStatus.PENDING);
        correlation.setAttemptCount(1);
        correlation.setCreatedOn(now);
        correlation.setUpdatedOn(now);
        correlation.setExpiresOn(now.plusSeconds(properties.getCallbacks().getDefaultTimeoutSeconds()));
        callbackCorrelationRepository.save(correlation);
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
