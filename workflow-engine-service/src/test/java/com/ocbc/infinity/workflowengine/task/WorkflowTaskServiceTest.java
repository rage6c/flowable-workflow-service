package com.ocbc.infinity.workflowengine.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.identity.AuthenticatedUser;
import com.ocbc.infinity.workflowengine.identity.JwtIdentityService;
import com.ocbc.infinity.workflowengine.integration.ActionEvaluationResponse;
import com.ocbc.infinity.workflowengine.integration.WorkflowBusinessClient;
import org.flowable.common.engine.api.FlowableObjectNotFoundException;
import org.flowable.common.engine.api.FlowableTaskAlreadyClaimedException;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.identitylink.api.IdentityLink;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkflowTaskServiceTest {

    @Mock
    TaskService taskService;

    @Mock
    RuntimeService runtimeService;

    @Mock
    JwtIdentityService identityService;

    @Mock
    WorkflowBusinessClient businessClient;

    @Mock
    AuditService auditService;

    WorkflowTaskService service;

    @BeforeEach
    void setUp() {
        service = new WorkflowTaskService(taskService, runtimeService, identityService, businessClient, auditService);
    }

    @Test
    void claimAllowsDirectCandidateUser() {
        var task = task("task-1", "proc-1", "TAApproval", null);
        var query = taskQuery(task);
        var refreshQuery = taskQuery(task);
        var candidate = candidateUser("U1");
        when(taskService.createTaskQuery()).thenReturn(query, refreshQuery);
        when(identityService.currentUser()).thenReturn(user("U1", List.of()));
        when(taskService.getIdentityLinksForTask("task-1")).thenReturn(List.of(candidate));

        var response = service.claim("task-1");

        assertThat(response.taskId()).isEqualTo("task-1");
        verify(taskService).claim("task-1", "U1");
    }

    @Test
    void claimAllowsCandidateGroupMember() {
        var task = task("task-1", "proc-1", "TAApproval", null);
        var query = taskQuery(task);
        var refreshQuery = taskQuery(task);
        var candidate = candidateGroup("TA Admin");
        when(taskService.createTaskQuery()).thenReturn(query, refreshQuery);
        when(identityService.currentUser()).thenReturn(user("U1", List.of("TA Admin")));
        when(taskService.getIdentityLinksForTask("task-1")).thenReturn(List.of(candidate));

        service.claim("task-1");

        verify(taskService).claim("task-1", "U1");
    }

    @Test
    void claimRejectsNonCandidate() {
        var task = task("task-1", "proc-1", "TAApproval", null);
        var query = taskQuery(task);
        var candidate = candidateGroup("TA Admin");
        when(taskService.createTaskQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("U1", List.of("Other")));
        when(taskService.getIdentityLinksForTask("task-1")).thenReturn(List.of(candidate));

        assertThatThrownBy(() -> service.claim("task-1"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not a candidate");
        verify(taskService, never()).claim(any(), any());
    }

    @Test
    void completeRejectsNonAssigneeWhenTaskIsAssigned() {
        var task = task("task-1", "proc-1", "TAApproval", "U2");
        var query = taskQuery(task);
        when(taskService.createTaskQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("U1", List.of("TA Admin")));

        assertThatThrownBy(() -> service.complete("task-1", new CompleteTaskRequest("TAApprove", null, Map.of())))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Only the assignee");
        verify(businessClient, never()).evaluateAction(any());
    }

    @Test
    void completeRequiresRemarksForCancel() {
        var task = task("task-1", "proc-1", "TAApproval", "U1");
        var query = taskQuery(task);
        when(taskService.createTaskQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("U1", List.of("TA Admin")));

        assertThatThrownBy(() -> service.complete("task-1", new CompleteTaskRequest("Cancel", " ", Map.of())))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Remarks are required for Cancel");
        verify(businessClient, never()).evaluateAction(any());
    }

    @Test
    void completeRequiresRemarksForTaReject() {
        var task = task("task-1", "proc-1", "TAApproval", "U1");
        var query = taskQuery(task);
        when(taskService.createTaskQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("U1", List.of("TA Admin")));

        assertThatThrownBy(() -> service.complete("task-1", new CompleteTaskRequest("TAReject", null, Map.of())))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Remarks are required for TAReject");
        verify(businessClient, never()).evaluateAction(any());
    }

    @Test
    void completeCallsBusinessServiceAndCompletesAssignedTask() {
        var task = task("task-1", "proc-1", "TAApproval", "U1");
        var query = taskQuery(task);
        when(taskService.createTaskQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("U1", List.of("TA Admin")));
        var variables = Map.<String, Object>of("workflowKey", "MSMod", "workflowVersion", 1);
        when(runtimeService.getVariables("proc-1")).thenReturn(variables);
        when(businessClient.evaluateAction(any())).thenReturn(new ActionEvaluationResponse(
                "SUCCESS",
                "Pending ITSO Approval",
                "ITSOApproval",
                new ActionEvaluationResponse.Route(false, true),
                Map.of("currentQueue", "ITSOApproval"),
                List.of("ITSO1"),
                List.of(),
                null,
                null
        ));

        var response = service.complete("task-1", new CompleteTaskRequest("TAApprove", "ok", Map.of("field", "value")));

        assertThat(response.completed()).isTrue();
        assertThat(response.businessStatus()).isEqualTo("Pending ITSO Approval");
        verify(runtimeService).setVariables(eq("proc-1"), any());
        verify(taskService).complete(eq("task-1"), org.mockito.ArgumentMatchers.<Map<String, Object>>any());
        verify(taskService, never()).claim("task-1", "U1");
    }

    @Test
    void completeAutoClaimsEligibleCandidateTask() {
        var task = task("task-1", "proc-1", "TAApproval", null);
        var query = taskQuery(task);
        var candidate = candidateGroup("TA Admin");
        when(taskService.createTaskQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("U1", List.of("TA Admin")));
        when(taskService.getIdentityLinksForTask("task-1")).thenReturn(List.of(candidate));
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of("workflowKey", "MSMod", "workflowVersion", 1));
        when(businessClient.evaluateAction(any())).thenReturn(new ActionEvaluationResponse(
                "SUCCESS",
                "Pending ITSO Approval",
                "ITSOApproval",
                new ActionEvaluationResponse.Route(false, true),
                Map.of(),
                List.of(),
                List.of(),
                null,
                null
        ));

        service.complete("task-1", new CompleteTaskRequest("TAApprove", null, Map.of()));

        verify(taskService).claim("task-1", "U1");
        verify(taskService).complete(eq("task-1"), org.mockito.ArgumentMatchers.<Map<String, Object>>any());
        var inOrder = inOrder(taskService, businessClient);
        inOrder.verify(taskService).claim("task-1", "U1");
        inOrder.verify(businessClient).evaluateAction(any());
    }

    @Test
    void completeRejectsIfPreClaimDetectsConcurrentClaim() {
        var task = task("task-1", "proc-1", "TAApproval", null);
        var query = taskQuery(task);
        var candidate = candidateGroup("TA Admin");
        when(taskService.createTaskQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("U1", List.of("TA Admin")));
        when(taskService.getIdentityLinksForTask("task-1")).thenReturn(List.of(candidate));
        doThrow(new FlowableTaskAlreadyClaimedException("task-1", "U2")).when(taskService).claim("task-1", "U1");

        assertThatThrownBy(() -> service.complete("task-1", new CompleteTaskRequest("TAApprove", null, Map.of())))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already claimed");
        verify(businessClient, never()).evaluateAction(any());
    }

    @Test
    void completeMapsFlowableRaceOnCompletionToApiConflict() {
        var task = task("task-1", "proc-1", "TAApproval", "U1");
        var query = taskQuery(task);
        when(taskService.createTaskQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("U1", List.of("TA Admin")));
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of("workflowKey", "MSMod", "workflowVersion", 1));
        when(businessClient.evaluateAction(any())).thenReturn(new ActionEvaluationResponse(
                "SUCCESS",
                "Pending ITSO Approval",
                "ITSOApproval",
                new ActionEvaluationResponse.Route(false, true),
                Map.of(),
                List.of(),
                List.of(),
                null,
                null
        ));
        doThrow(new FlowableObjectNotFoundException("missing task")).when(taskService)
                .complete(eq("task-1"), org.mockito.ArgumentMatchers.<Map<String, Object>>any());

        assertThatThrownBy(() -> service.complete("task-1", new CompleteTaskRequest("TAApprove", null, Map.of())))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Task changed before completion");
    }

    @Test
    void unclaimOnlyAllowsCurrentAssignee() {
        var task = task("task-1", "proc-1", "TAApproval", "U1");
        var query = taskQuery(task);
        var refreshQuery = taskQuery(task);
        when(taskService.createTaskQuery()).thenReturn(query, refreshQuery);
        when(identityService.currentUser()).thenReturn(user("U1", List.of()));

        var response = service.unclaim("task-1");

        assertThat(response.taskId()).isEqualTo("task-1");
        verify(taskService).unclaim("task-1");
    }

    @Test
    void unclaimRejectsNonAssignee() {
        var task = task("task-1", "proc-1", "TAApproval", "U2");
        var query = taskQuery(task);
        when(taskService.createTaskQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("U1", List.of()));

        assertThatThrownBy(() -> service.unclaim("task-1"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Only the task assignee");
    }

    private static AuthenticatedUser user(String userId, List<String> groups) {
        return new AuthenticatedUser(userId, userId, userId, userId + "@bank.example", groups);
    }

    private static Task task(String id, String processInstanceId, String definitionKey, String assignee) {
        var task = org.mockito.Mockito.mock(Task.class);
        lenient().when(task.getId()).thenReturn(id);
        lenient().when(task.getProcessInstanceId()).thenReturn(processInstanceId);
        lenient().when(task.getTaskDefinitionKey()).thenReturn(definitionKey);
        lenient().when(task.getName()).thenReturn(definitionKey);
        lenient().when(task.getAssignee()).thenReturn(assignee);
        return task;
    }

    private static TaskQuery taskQuery(Task task) {
        var query = org.mockito.Mockito.mock(TaskQuery.class);
        var taskId = task.getId();
        lenient().when(query.taskId(taskId)).thenReturn(query);
        lenient().when(query.taskAssignee(any())).thenReturn(query);
        lenient().when(query.taskCandidateUser(any())).thenReturn(query);
        lenient().when(query.taskCandidateGroupIn(any())).thenReturn(query);
        lenient().when(query.processInstanceId(any())).thenReturn(query);
        lenient().when(query.active()).thenReturn(query);
        lenient().when(query.singleResult()).thenReturn(task);
        lenient().when(query.list()).thenReturn(List.of(task));
        return query;
    }

    private static IdentityLink candidateUser(String userId) {
        var link = org.mockito.Mockito.mock(IdentityLink.class);
        when(link.getType()).thenReturn("candidate");
        when(link.getUserId()).thenReturn(userId);
        return link;
    }

    private static IdentityLink candidateGroup(String groupId) {
        var link = org.mockito.Mockito.mock(IdentityLink.class);
        when(link.getType()).thenReturn("candidate");
        when(link.getGroupId()).thenReturn(groupId);
        return link;
    }
}
