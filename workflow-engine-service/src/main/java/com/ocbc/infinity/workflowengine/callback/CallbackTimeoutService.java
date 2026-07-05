package com.ocbc.infinity.workflowengine.callback;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import com.ocbc.infinity.workflowengine.audit.AuditContext;
import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import com.ocbc.infinity.workflowengine.integration.ServiceTaskRequest;
import com.ocbc.infinity.workflowengine.integration.ServiceTaskResponse;
import com.ocbc.infinity.workflowengine.integration.WorkflowBusinessClient;
import org.flowable.engine.RuntimeService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class CallbackTimeoutService {

    private final CallbackCorrelationRepository repository;
    private final RuntimeService runtimeService;
    private final WorkflowBusinessClient businessClient;
    private final WorkflowEngineProperties properties;
    private final AuditService auditService;
    private final Clock clock;

    public CallbackTimeoutService(
            CallbackCorrelationRepository repository,
            RuntimeService runtimeService,
            WorkflowBusinessClient businessClient,
            WorkflowEngineProperties properties,
            AuditService auditService,
            Clock clock
    ) {
        this.repository = repository;
        this.runtimeService = runtimeService;
        this.businessClient = businessClient;
        this.properties = properties;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${workflow-engine.callbacks.timeout-scan-delay-ms:60000}")
    public void processExpiredCallbacks() {
        var now = Instant.now(clock);
        repository.findTop100ByStatusAndExpiresOnBeforeOrderByExpiresOnAsc(CallbackStatus.PENDING, now)
                .forEach(correlation -> handleExpired(correlation, now));
    }

    private void handleExpired(CallbackCorrelationEntity correlation, Instant now) {
        var nextAttempt = correlation.getAttemptCount() + 1;
        correlation.setStatus(CallbackStatus.TIMED_OUT);
        correlation.setAttemptCount(nextAttempt);
        correlation.setUpdatedOn(now);
        correlation.setLastErrorCode("CALLBACK_TIMEOUT");
        correlation.setLastErrorMessage("Async callback timed out");
        repository.save(correlation);

        if (nextAttempt <= properties.getCallbacks().getMaxRetryAttempts()) {
            retry(correlation, now, nextAttempt);
            return;
        }
        escalate(correlation);
    }

    private void retry(CallbackCorrelationEntity timedOutCorrelation, Instant now, int attempt) {
        try {
            var response = businessClient.executeServiceTask(retryRequest(timedOutCorrelation));
            if (response.variables() != null && !response.variables().isEmpty()) {
                runtimeService.setVariables(timedOutCorrelation.getProcessInstanceId(), response.variables());
            }
            if (response.businessStatus() != null) {
                runtimeService.setVariable(
                        timedOutCorrelation.getProcessInstanceId(),
                        "currentBusinessStatus",
                        response.businessStatus()
                );
            }
            if (response.backendCorrelationId() == null || response.backendCorrelationId().isBlank()) {
                timedOutCorrelation.setStatus(CallbackStatus.SUCCESS);
                timedOutCorrelation.setUpdatedOn(now);
                repository.save(timedOutCorrelation);
                triggerWaitingExecution(timedOutCorrelation);
                return;
            }
            persistRetryCorrelation(timedOutCorrelation, response, now, attempt);
            runtimeService.setVariable(timedOutCorrelation.getProcessInstanceId(), "backendCorrelationId", response.backendCorrelationId());
            runtimeService.setVariable(timedOutCorrelation.getProcessInstanceId(), "backendStatus", response.status());
            auditService.record(
                    AuditEventType.CALLBACK,
                    AuditResult.SUCCESS,
                    "Retried callback " + timedOutCorrelation.getBackendCorrelationId(),
                    callbackContext(timedOutCorrelation)
            );
        } catch (RuntimeException exception) {
            timedOutCorrelation.setStatus(CallbackStatus.FAILED);
            timedOutCorrelation.setUpdatedOn(now);
            timedOutCorrelation.setLastErrorCode(exception.getClass().getSimpleName());
            timedOutCorrelation.setLastErrorMessage(exception.getMessage());
            repository.save(timedOutCorrelation);
            auditService.record(
                    AuditEventType.CALLBACK,
                    AuditResult.FAILURE,
                    "Callback retry failed " + timedOutCorrelation.getBackendCorrelationId(),
                    callbackContext(timedOutCorrelation)
            );
        }
    }

    private ServiceTaskRequest retryRequest(CallbackCorrelationEntity correlation) {
        var variables = new HashMap<>(runtimeService.getVariables(correlation.getProcessInstanceId()));
        var instance = runtimeService.createProcessInstanceQuery()
                .processInstanceId(correlation.getProcessInstanceId())
                .singleResult();
        var businessKey = instance == null ? null : instance.getBusinessKey();
        return new ServiceTaskRequest(
                correlation.getWorkflowKey(),
                correlation.getWorkflowVersion(),
                correlation.getProcessInstanceId(),
                businessKey,
                correlation.getActivityId(),
                correlation.getOperation(),
                variables
        );
    }

    private void persistRetryCorrelation(
            CallbackCorrelationEntity timedOutCorrelation,
            ServiceTaskResponse response,
            Instant now,
            int attempt
    ) {
        var retryCorrelation = new CallbackCorrelationEntity();
        retryCorrelation.setBackendCorrelationId(response.backendCorrelationId());
        retryCorrelation.setWorkflowKey(timedOutCorrelation.getWorkflowKey());
        retryCorrelation.setWorkflowVersion(timedOutCorrelation.getWorkflowVersion());
        retryCorrelation.setProcessInstanceId(timedOutCorrelation.getProcessInstanceId());
        retryCorrelation.setExecutionId(timedOutCorrelation.getExecutionId());
        retryCorrelation.setActivityId(timedOutCorrelation.getActivityId());
        retryCorrelation.setOperation(timedOutCorrelation.getOperation());
        retryCorrelation.setStatus(CallbackStatus.PENDING);
        retryCorrelation.setAttemptCount(attempt);
        retryCorrelation.setCreatedOn(now);
        retryCorrelation.setUpdatedOn(now);
        var timeoutSeconds = response.callbackTimeoutSeconds() == null
                ? properties.getCallbacks().getDefaultTimeoutSeconds()
                : response.callbackTimeoutSeconds();
        retryCorrelation.setExpiresOn(now.plusSeconds(timeoutSeconds));
        repository.save(retryCorrelation);
    }

    private void escalate(CallbackCorrelationEntity correlation) {
        Map<String, Object> variables = Map.of(
                "backendStatus", "FAILED",
                "callbackTimedOut", true,
                "callbackTimeoutCorrelationId", correlation.getBackendCorrelationId(),
                "callbackTimeoutActivityId", valueOrEmpty(correlation.getActivityId())
        );
        runtimeService.setVariables(correlation.getProcessInstanceId(), variables);
        triggerWaitingExecution(correlation);
        auditService.record(
                AuditEventType.CALLBACK,
                AuditResult.FAILURE,
                "Callback timed out " + correlation.getBackendCorrelationId(),
                callbackContext(correlation)
        );
    }

    private void triggerWaitingExecution(CallbackCorrelationEntity correlation) {
        if (correlation.getExecutionId() == null || correlation.getExecutionId().isBlank()) {
            return;
        }
        runtimeService.trigger(correlation.getExecutionId());
    }

    private static String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }

    private static AuditContext callbackContext(CallbackCorrelationEntity correlation) {
        return AuditContext.callback(new AuditContext.CallbackDetails(
                correlation.getWorkflowKey(),
                correlation.getWorkflowVersion(),
                correlation.getProcessInstanceId(),
                correlation.getOperation(),
                correlation.getBackendCorrelationId()
        ));
    }
}
