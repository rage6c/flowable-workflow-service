package com.ocbc.infinity.workflowengine.callback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import org.flowable.engine.RuntimeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CallbackServiceTest {

    @Mock
    CallbackCorrelationRepository repository;

    @Mock
    RuntimeService runtimeService;

    @Mock
    AuditService auditService;

    Clock clock = Clock.fixed(Instant.parse("2026-07-05T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void handleSuccessCallbackStoresVariablesAndTriggersWaitingExecution() {
        var service = new CallbackService(repository, runtimeService, auditService, clock);
        var correlation = correlation("cb-1", "proc-1", "exec-1", CallbackStatus.PENDING);
        when(repository.findById("cb-1")).thenReturn(Optional.of(correlation));
        var request = new WorkflowCallbackRequest(
                "cb-1",
                "MSMod",
                "proc-1",
                "Finalize",
                "SUCCESS",
                "Approved",
                Map.of("currentBusinessStatus", "Approved"),
                "done"
        );

        var response = service.handle(request);

        assertThat(response.processed()).isTrue();
        assertThat(response.status()).isEqualTo("SUCCESS");
        assertThat(correlation.getStatus()).isEqualTo(CallbackStatus.SUCCESS);
        assertThat(correlation.getUpdatedOn()).isEqualTo(Instant.parse("2026-07-05T00:00:00Z"));
        verify(runtimeService).setVariables("proc-1", Map.of("currentBusinessStatus", "Approved"));
        verify(runtimeService).trigger("exec-1");
        verify(repository).save(correlation);
    }

    @Test
    void handleDuplicateSuccessCallbackIsIdempotent() {
        var service = new CallbackService(repository, runtimeService, auditService, clock);
        var correlation = correlation("cb-1", "proc-1", "exec-1", CallbackStatus.SUCCESS);
        when(repository.findById("cb-1")).thenReturn(Optional.of(correlation));

        var response = service.handle(new WorkflowCallbackRequest("cb-1", "MSMod", "proc-1", null, "SUCCESS", null, null, null));

        assertThat(response.processed()).isFalse();
        verify(runtimeService, never()).trigger("exec-1");
        verify(repository, never()).save(correlation);
    }

    @Test
    void handleRejectsMismatchedProcessInstance() {
        var service = new CallbackService(repository, runtimeService, auditService, clock);
        when(repository.findById("cb-1")).thenReturn(Optional.of(correlation("cb-1", "proc-1", "exec-1", CallbackStatus.PENDING)));

        assertThatThrownBy(() -> service.handle(new WorkflowCallbackRequest("cb-1", "MSMod", "other", null, "SUCCESS", null, null, null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("mismatch");
    }

    @Test
    void handleRejectsUnknownCallbackStatus() {
        var service = new CallbackService(repository, runtimeService, auditService, clock);
        var correlation = correlation("cb-1", "proc-1", "exec-1", CallbackStatus.PENDING);
        when(repository.findById("cb-1")).thenReturn(Optional.of(correlation));

        assertThatThrownBy(() -> service.handle(new WorkflowCallbackRequest("cb-1", "MSMod", "proc-1", null, "PARTIAL_SUCCESS", null, null, null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Unknown callback status");
        verify(repository, never()).save(correlation);
        verify(runtimeService, never()).trigger("exec-1");
    }

    @Test
    void handleSuccessRequiresExecutionId() {
        var service = new CallbackService(repository, runtimeService, auditService, clock);
        when(repository.findById("cb-1")).thenReturn(Optional.of(correlation("cb-1", "proc-1", null, CallbackStatus.PENDING)));

        assertThatThrownBy(() -> service.handle(new WorkflowCallbackRequest("cb-1", "MSMod", "proc-1", null, "SUCCESS", null, null, null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("execution id");
    }

    private static CallbackCorrelationEntity correlation(
            String callbackId,
            String processInstanceId,
            String executionId,
            CallbackStatus status
    ) {
        var entity = new CallbackCorrelationEntity();
        entity.setBackendCorrelationId(callbackId);
        entity.setProcessInstanceId(processInstanceId);
        entity.setExecutionId(executionId);
        entity.setStatus(status);
        return entity;
    }
}
