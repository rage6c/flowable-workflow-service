package com.ocbc.infinity.workflowengine.variable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.flowable.engine.RuntimeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkflowVariableServiceTest {

    @Mock
    RuntimeService runtimeService;

    @Test
    void processVariablesReadsRuntimeVariables() {
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of("workflowKey", "MSMod"));
        var service = new WorkflowVariableService(runtimeService);

        assertThat(service.processVariables("proc-1")).containsEntry("workflowKey", "MSMod");
    }

    @Test
    void setProcessVariablesWritesRuntimeVariables() {
        var service = new WorkflowVariableService(runtimeService);
        var variables = Map.<String, Object>of("approved", true);

        service.setProcessVariables("proc-1", variables);

        verify(runtimeService).setVariables("proc-1", variables);
    }
}
