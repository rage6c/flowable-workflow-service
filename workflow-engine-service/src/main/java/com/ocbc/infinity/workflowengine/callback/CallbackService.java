package com.ocbc.infinity.workflowengine.callback;

import java.time.Clock;
import java.time.Instant;

import com.ocbc.infinity.workflowengine.audit.AuditContext;
import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import org.flowable.engine.RuntimeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CallbackService {

    private final CallbackCorrelationRepository repository;
    private final RuntimeService runtimeService;
    private final AuditService auditService;
    private final Clock clock;

    public CallbackService(
            CallbackCorrelationRepository repository,
            RuntimeService runtimeService,
            AuditService auditService,
            Clock clock
    ) {
        this.repository = repository;
        this.runtimeService = runtimeService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public WorkflowCallbackResponse handle(WorkflowCallbackRequest request) {
        var correlation = repository.findById(request.backendCorrelationId())
                .orElseThrow(() -> new ApiException(ErrorCode.CALLBACK_MISMATCH, HttpStatus.CONFLICT, "Callback correlation not found"));
        if (!correlation.getProcessInstanceId().equals(request.processInstanceId())) {
            throw new ApiException(ErrorCode.CALLBACK_MISMATCH, HttpStatus.CONFLICT, "Callback process instance mismatch");
        }
        if (correlation.getStatus() == CallbackStatus.SUCCESS) {
            return new WorkflowCallbackResponse(request.backendCorrelationId(), correlation.getStatus().name(), false);
        }
        correlation.setStatus(parseStatus(request.status()));
        correlation.setUpdatedOn(Instant.now(clock));
        repository.save(correlation);
        if (request.variables() != null && !request.variables().isEmpty()) {
            runtimeService.setVariables(request.processInstanceId(), request.variables());
        }
        if (correlation.getStatus() == CallbackStatus.SUCCESS) {
            resumeWaitingExecution(correlation);
        }
        auditService.record(
                AuditEventType.CALLBACK,
                AuditResult.SUCCESS,
                "Processed callback " + request.backendCorrelationId(),
                callbackContext(correlation)
        );
        return new WorkflowCallbackResponse(request.backendCorrelationId(), correlation.getStatus().name(), true);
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

    private static CallbackStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            throw new ApiException(
                    ErrorCode.CALLBACK_MISMATCH,
                    HttpStatus.BAD_REQUEST,
                    "Unknown callback status: " + status
            );
        }
        try {
            return CallbackStatus.valueOf(status.toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new ApiException(
                    ErrorCode.CALLBACK_MISMATCH,
                    HttpStatus.BAD_REQUEST,
                    "Unknown callback status: " + status
            );
        }
    }

    private void resumeWaitingExecution(CallbackCorrelationEntity correlation) {
        if (correlation.getExecutionId() == null || correlation.getExecutionId().isBlank()) {
            throw new ApiException(
                    ErrorCode.CALLBACK_MISMATCH,
                    HttpStatus.CONFLICT,
                    "Callback correlation does not contain a waiting execution id"
            );
        }
        runtimeService.trigger(correlation.getExecutionId());
    }
}
