package com.ocbc.infinity.workflowengine.delegate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import com.ocbc.infinity.workflowengine.callback.CallbackCorrelationEntity;
import com.ocbc.infinity.workflowengine.callback.CallbackCorrelationRepository;
import com.ocbc.infinity.workflowengine.callback.CallbackStatus;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import com.ocbc.infinity.workflowengine.integration.ServiceTaskRequest;
import com.ocbc.infinity.workflowengine.integration.ServiceTaskResponse;
import com.ocbc.infinity.workflowengine.integration.WorkflowBusinessClient;
import org.flowable.common.engine.api.delegate.Expression;
import org.flowable.engine.delegate.DelegateExecution;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class BusinessServiceTaskDelegateTest {

    private static final Instant NOW = Instant.parse("2026-07-05T00:00:00Z");

    @Mock
    WorkflowBusinessClient businessClient;

    @Mock
    CallbackCorrelationRepository callbackCorrelationRepository;

    @Mock
    DelegateExecution execution;

    @Test
    void executeSendsServiceTaskRequestAndStoresSynchronousVariables() {
        var delegate = delegate();
        when(execution.getVariables()).thenReturn(Map.of("workflowKey", "MSMod", "workflowVersion", 1));
        when(execution.getCurrentActivityId()).thenReturn("syncWork");
        when(execution.getProcessInstanceId()).thenReturn("proc-1");
        when(execution.getProcessInstanceBusinessKey()).thenReturn("REQ-1");
        when(businessClient.executeServiceTask(any())).thenReturn(new ServiceTaskResponse(
                "SYNC",
                "SUCCESS",
                null,
                null,
                "Submitted",
                Map.of("backendRef", "B-1"),
                null
        ));

        delegate.execute(execution);

        var requestCaptor = ArgumentCaptor.forClass(ServiceTaskRequest.class);
        verify(businessClient).executeServiceTask(requestCaptor.capture());
        assertThat(requestCaptor.getValue().operation()).isEqualTo("syncWork");
        verify(execution).setVariable("backendRef", "B-1");
        verify(execution).setVariable("currentBusinessStatus", "Submitted");
    }

    @Test
    void executeUsesConfiguredOperationAndPersistsAsyncCorrelation() {
        var delegate = delegate();
        var operation = org.mockito.Mockito.mock(Expression.class);
        ReflectionTestUtils.setField(delegate, "operation", operation);
        when(operation.getValue(execution)).thenReturn("provisionAccess");
        when(execution.getVariables()).thenReturn(Map.of("workflowKey", "MSMod", "workflowVersion", "2"));
        when(execution.getCurrentActivityId()).thenReturn("serviceTask");
        when(execution.getProcessInstanceId()).thenReturn("proc-2");
        when(execution.getProcessInstanceBusinessKey()).thenReturn("REQ-2");
        when(execution.getId()).thenReturn("exec-1");
        when(businessClient.executeServiceTask(any())).thenReturn(new ServiceTaskResponse(
                "ASYNC",
                "PENDING",
                "backend-1",
                900L,
                null,
                null,
                null
        ));
        var correlationCaptor = ArgumentCaptor.forClass(CallbackCorrelationEntity.class);

        delegate.execute(execution);

        verify(execution).setVariable("backendCorrelationId", "backend-1");
        verify(execution).setVariable("backendStatus", "PENDING");
        verify(callbackCorrelationRepository).save(correlationCaptor.capture());
        assertThat(correlationCaptor.getValue().getBackendCorrelationId()).isEqualTo("backend-1");
        assertThat(correlationCaptor.getValue().getWorkflowVersion()).isEqualTo(2);
        assertThat(correlationCaptor.getValue().getExecutionId()).isEqualTo("exec-1");
        assertThat(correlationCaptor.getValue().getOperation()).isEqualTo("provisionAccess");
        assertThat(correlationCaptor.getValue().getStatus()).isEqualTo(CallbackStatus.PENDING);
        assertThat(correlationCaptor.getValue().getExpiresOn()).isEqualTo(NOW.plusSeconds(300));
    }

    private BusinessServiceTaskDelegate delegate() {
        var properties = new WorkflowEngineProperties();
        properties.getCallbacks().setDefaultTimeoutSeconds(300);
        return new BusinessServiceTaskDelegate(
                businessClient,
                callbackCorrelationRepository,
                properties,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }
}
