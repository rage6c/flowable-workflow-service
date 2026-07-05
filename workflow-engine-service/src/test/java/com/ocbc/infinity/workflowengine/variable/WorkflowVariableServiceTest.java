package com.ocbc.infinity.workflowengine.variable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.identity.AuthenticatedUser;
import com.ocbc.infinity.workflowengine.identity.JwtIdentityService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkflowVariableServiceTest {

    @Mock
    RuntimeService runtimeService;

    @Mock
    TaskService taskService;

    @Mock
    JwtIdentityService identityService;

    @Test
    void processVariablesReturnsSanitizedVariablesForRequestor() {
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of(
                "workflowKey", "MSMod",
                "requestorUserId", "U1",
                "bypassTAApproval", true,
                "formData", Map.of("requestName", "change", "accountNumber", "123456")
        ));
        when(identityService.currentUser()).thenReturn(user("U1", List.of()));

        var variables = service().processVariables("proc-1");

        assertThat(variables).containsEntry("workflowKey", "MSMod");
        assertThat(variables).doesNotContainKey("bypassTAApproval");
        assertThat(((Map<?, ?>) variables.get("formData")).get("accountNumber")).isEqualTo("***REDACTED***");
    }

    @Test
    void setProcessVariablesWritesAllowedVariablesForAdmin() {
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of("requestorUserId", "U1"));
        when(identityService.currentUser()).thenReturn(user("admin", List.of("System Admin")));
        var variables = Map.<String, Object>of("approved", true);

        service().setProcessVariables("proc-1", variables);

        verify(runtimeService).setVariables("proc-1", variables);
    }

    @Test
    void setProcessVariablesBlocksProtectedVariables() {
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of("requestorUserId", "U1"));
        when(identityService.currentUser()).thenReturn(user("U1", List.of()));

        assertThatThrownBy(() -> service().setProcessVariables("proc-1", Map.of("candidateGroups", List.of("System Admin"))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Protected workflow variables");
    }

    @Test
    void setProcessVariablesRejectsNonRequestorAndNonAdmin() {
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of("requestorUserId", "U1"));
        when(identityService.currentUser()).thenReturn(user("U2", List.of()));

        assertThatThrownBy(() -> service().setProcessVariables("proc-1", Map.of("approved", true)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not allowed to update");
    }

    @Test
    void processVariablesRejectsUserWithoutProcessAccess() {
        var taskQuery = org.mockito.Mockito.mock(org.flowable.task.api.TaskQuery.class);
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of("requestorUserId", "U1"));
        when(identityService.currentUser()).thenReturn(user("U2", List.of()));
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskQuery.processInstanceId("proc-1")).thenReturn(taskQuery);
        when(taskQuery.active()).thenReturn(taskQuery);
        when(taskQuery.list()).thenReturn(List.of());

        assertThatThrownBy(() -> service().processVariables("proc-1"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not allowed to read");
    }

    private WorkflowVariableService service() {
        var properties = new WorkflowEngineProperties();
        properties.getSecurity().setAdminGroups(List.of("System Admin"));
        return new WorkflowVariableService(runtimeService, taskService, identityService, properties, new VariableSanitizer());
    }

    private static AuthenticatedUser user(String userId, List<String> groups) {
        return new AuthenticatedUser(userId, userId, userId, userId + "@bank.example", groups);
    }
}
