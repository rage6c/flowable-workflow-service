package com.ocbc.infinity.workflowengine.callback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import com.ocbc.infinity.workflowengine.integration.ServiceTaskRequest;
import com.ocbc.infinity.workflowengine.integration.ServiceTaskResponse;
import com.ocbc.infinity.workflowengine.integration.WorkflowBusinessClient;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.engine.runtime.ProcessInstanceQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

@ExtendWith(MockitoExtension.class)
class CallbackTimeoutServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-05T00:00:00Z");

    @Mock
    CallbackCorrelationRepository repository;

    @Mock
    RuntimeService runtimeService;

    @Mock
    WorkflowBusinessClient businessClient;

    @Mock
    AuditService auditService;

    WorkflowEngineProperties properties;

    @BeforeEach
    void setUp() {
        properties = new WorkflowEngineProperties();
        properties.getCallbacks().setDefaultTimeoutSeconds(300);
        properties.getCallbacks().setMaxRetryAttempts(3);
    }

    @Test
    void processExpiredCallbacksRetriesPendingCorrelation() {
        var expired = correlation("old-cb", 1);
        when(repository.findTop100ByStatusAndExpiresOnBeforeOrderByExpiresOnAsc(CallbackStatus.PENDING, NOW))
                .thenReturn(List.of(expired));
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of("workflowKey", "MSMod"));
        var processQuery = processQuery("REQ-1");
        when(runtimeService.createProcessInstanceQuery()).thenReturn(processQuery);
        when(businessClient.executeServiceTask(any())).thenReturn(new ServiceTaskResponse(
                "ASYNC",
                "PENDING",
                "new-cb",
                120L,
                null,
                null,
                null
        ));
        var requestCaptor = ArgumentCaptor.forClass(ServiceTaskRequest.class);
        var correlationCaptor = ArgumentCaptor.forClass(CallbackCorrelationEntity.class);

        service().processExpiredCallbacks();

        verify(businessClient).executeServiceTask(requestCaptor.capture());
        assertThat(requestCaptor.getValue().businessKey()).isEqualTo("REQ-1");
        assertThat(requestCaptor.getValue().operation()).isEqualTo("finalize");
        verify(repository, org.mockito.Mockito.times(2)).save(correlationCaptor.capture());
        assertThat(correlationCaptor.getAllValues().get(0).getStatus()).isEqualTo(CallbackStatus.TIMED_OUT);
        var retryCorrelation = correlationCaptor.getAllValues().get(1);
        assertThat(retryCorrelation.getBackendCorrelationId()).isEqualTo("new-cb");
        assertThat(retryCorrelation.getStatus()).isEqualTo(CallbackStatus.PENDING);
        assertThat(retryCorrelation.getAttemptCount()).isEqualTo(2);
        assertThat(retryCorrelation.getExpiresOn()).isEqualTo(NOW.plusSeconds(120));
        verify(runtimeService).setVariable("proc-1", "backendCorrelationId", "new-cb");
        verify(runtimeService).setVariable("proc-1", "backendStatus", "PENDING");
    }

    @Test
    void processExpiredCallbacksEscalatesWhenRetryAttemptsAreExhausted() {
        properties.getCallbacks().setMaxRetryAttempts(1);
        var expired = correlation("old-cb", 1);
        when(repository.findTop100ByStatusAndExpiresOnBeforeOrderByExpiresOnAsc(CallbackStatus.PENDING, NOW))
                .thenReturn(List.of(expired));
        var variablesCaptor = ArgumentCaptor.forClass(Map.class);

        service().processExpiredCallbacks();

        verify(repository).save(expired);
        assertThat(expired.getStatus()).isEqualTo(CallbackStatus.TIMED_OUT);
        assertThat(expired.getAttemptCount()).isEqualTo(2);
        verify(runtimeService).setVariables(org.mockito.Mockito.eq("proc-1"), variablesCaptor.capture());
        assertThat(variablesCaptor.getValue()).containsEntry("callbackTimedOut", true);
        verify(runtimeService).trigger("exec-1");
    }

    @Test
    void processExpiredCallbacksDoesNotWrapBackendRpcInTransaction() throws NoSuchMethodException {
        var method = CallbackTimeoutService.class.getMethod("processExpiredCallbacks");

        assertThat(method.isAnnotationPresent(Transactional.class)).isFalse();
    }

    private CallbackTimeoutService service() {
        return new CallbackTimeoutService(
                repository,
                runtimeService,
                businessClient,
                properties,
                auditService,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    private static CallbackCorrelationEntity correlation(String callbackId, int attemptCount) {
        var correlation = new CallbackCorrelationEntity();
        correlation.setBackendCorrelationId(callbackId);
        correlation.setWorkflowKey("MSMod");
        correlation.setWorkflowVersion(1);
        correlation.setProcessInstanceId("proc-1");
        correlation.setExecutionId("exec-1");
        correlation.setActivityId("Finalize");
        correlation.setOperation("finalize");
        correlation.setStatus(CallbackStatus.PENDING);
        correlation.setAttemptCount(attemptCount);
        correlation.setExpiresOn(NOW.minusSeconds(1));
        return correlation;
    }

    private static ProcessInstanceQuery processQuery(String businessKey) {
        var instance = org.mockito.Mockito.mock(ProcessInstance.class);
        when(instance.getBusinessKey()).thenReturn(businessKey);
        var query = org.mockito.Mockito.mock(ProcessInstanceQuery.class);
        when(query.processInstanceId("proc-1")).thenReturn(query);
        when(query.singleResult()).thenReturn(instance);
        return query;
    }
}
