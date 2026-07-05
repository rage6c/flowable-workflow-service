package com.ocbc.infinity.workflowengine.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.WorkflowVersionStatus;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.identity.AuthenticatedUser;
import com.ocbc.infinity.workflowengine.identity.JwtIdentityService;
import com.ocbc.infinity.workflowengine.integration.ActionEvaluationRequest;
import com.ocbc.infinity.workflowengine.integration.ActionEvaluationResponse;
import com.ocbc.infinity.workflowengine.integration.BusinessStartResponse;
import com.ocbc.infinity.workflowengine.integration.WorkflowBusinessClient;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionEntity;
import com.ocbc.infinity.workflowengine.version.WorkflowVersionService;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.EndEvent;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ChangeActivityStateBuilder;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.engine.runtime.ProcessInstanceQuery;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkflowProcessServiceTest {

    @Mock
    RuntimeService runtimeService;

    @Mock
    RepositoryService repositoryService;

    @Mock
    TaskService taskService;

    @Mock
    WorkflowVersionService versionService;

    @Mock
    WorkflowBusinessClient businessClient;

    @Mock
    JwtIdentityService identityService;

    @Mock
    AuditService auditService;

    WorkflowProcessService service;

    @BeforeEach
    void setUp() {
        var properties = new WorkflowEngineProperties();
        properties.getSecurity().setAdminGroups(List.of("System Admin"));
        service = new WorkflowProcessService(
                runtimeService,
                repositoryService,
                taskService,
                versionService,
                businessClient,
                identityService,
                properties,
                auditService
        );
    }

    @Test
    void startUsesActiveVersionAndBusinessStartResponseVariables() {
        var version = version(2, "process-definition-2");
        when(versionService.activeVersion("MSMod")).thenReturn(version);
        when(identityService.currentUser()).thenReturn(user("requestor", List.of("Requestor")));
        when(businessClient.start(any())).thenReturn(new BusinessStartResponse(
                true,
                "RID-1",
                "REQ-1001",
                "Pending TA Approval",
                Map.of("selectedTAs", List.of("TA1")),
                List.of(),
                List.of()
        ));
        var instance = processInstance("proc-1", "REQ-1001", "process-definition-2");
        var variablesCaptor = ArgumentCaptor.forClass(Map.class);
        when(runtimeService.startProcessInstanceById(eq("process-definition-2"), eq("REQ-1001"), variablesCaptor.capture()))
                .thenReturn(instance);
        var query = processQuery(instance);
        when(runtimeService.createProcessInstanceQuery()).thenReturn(query);
        when(runtimeService.getVariables("proc-1")).thenAnswer(invocation -> variablesCaptor.getValue());
        when(runtimeService.getActiveActivityIds("proc-1")).thenReturn(List.of("TAApproval"));

        var response = service.start(new StartProcessRequest("MSMod", "REQ-DRAFT", Map.of("field", "value")));

        assertThat(response.processInstanceId()).isEqualTo("proc-1");
        assertThat(response.workflowVersion()).isEqualTo(2);
        assertThat(response.businessKey()).isEqualTo("REQ-1001");
        assertThat(response.businessStatus()).isEqualTo("Pending TA Approval");
        assertThat(response.variables()).containsEntry("selectedTAs", List.of("TA1"));
    }

    @Test
    void queryRejectsMissingProcessInstance() {
        var query = processQuery(null);
        when(runtimeService.createProcessInstanceQuery()).thenReturn(query);

        assertThatThrownBy(() -> service.query("missing"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Process instance not found");
    }

    @Test
    void cancelAllowsRequestorAndMovesToClosureEndEvent() {
        var instance = processInstance("proc-1", "REQ-1", "definition-1");
        var query = processQuery(instance);
        when(runtimeService.createProcessInstanceQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("requestor", List.of()));
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of(
                "workflowKey", "MSMod",
                "workflowVersion", 1,
                "requestorUserId", "requestor"
        ));
        when(runtimeService.getActiveActivityIds("proc-1")).thenReturn(List.of("TAApproval"));
        when(businessClient.evaluateAction(any())).thenReturn(new ActionEvaluationResponse(
                "SUCCESS", "Cancelled", null, null, Map.of(), List.of(), List.of(), null, null
        ));
        var model = new BpmnModel();
        var process = new org.flowable.bpmn.model.Process();
        var closure = new EndEvent();
        closure.setId("Closure");
        process.addFlowElement(closure);
        model.addProcess(process);
        when(repositoryService.getBpmnModel("definition-1")).thenReturn(model);
        var builder = org.mockito.Mockito.mock(ChangeActivityStateBuilder.class);
        when(runtimeService.createChangeActivityStateBuilder()).thenReturn(builder);
        when(builder.processInstanceId("proc-1")).thenReturn(builder);
        when(builder.moveActivityIdsToSingleActivityId(List.of("TAApproval"), "Closure")).thenReturn(builder);
        when(builder.processVariable("currentBusinessStatus", "Cancelled")).thenReturn(builder);
        when(builder.processVariable("cancelReason", "no longer needed")).thenReturn(builder);

        service.cancel("proc-1", new CancelProcessRequest("no longer needed", null));

        var evaluationCaptor = ArgumentCaptor.forClass(ActionEvaluationRequest.class);
        verify(businessClient).evaluateAction(evaluationCaptor.capture());
        assertThat(evaluationCaptor.getValue().actionCode()).isEqualTo("Cancel");
        verify(builder).changeState();
    }

    @Test
    void cancelAllowsTaskCandidateAndDeletesWhenClosureEndEventIsMissing() {
        var instance = processInstance("proc-1", "REQ-1", "definition-1");
        var query = processQuery(instance);
        var taskQuery = taskQuery(task("task-1", null));
        var candidate = identityLink("candidate", null, "TA Admin");
        when(runtimeService.createProcessInstanceQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("TA1", List.of("TA Admin")));
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of(
                "workflowKey", "MSMod",
                "workflowVersion", "1",
                "requestorUserId", "requestor"
        ));
        when(runtimeService.getActiveActivityIds("proc-1")).thenReturn(List.of("TAApproval"));
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskService.getIdentityLinksForTask("task-1")).thenReturn(List.of(candidate));
        when(businessClient.evaluateAction(any())).thenReturn(new ActionEvaluationResponse(
                "SUCCESS", "Cancelled", null, null, Map.of(), List.of(), List.of(), null, null
        ));
        when(repositoryService.getBpmnModel("definition-1")).thenReturn(new BpmnModel());

        service.cancel("proc-1", new CancelProcessRequest("duplicate", "Withdraw"));

        verify(runtimeService).deleteProcessInstance("proc-1", "duplicate");
    }

    @Test
    void cancelRejectsUnauthorizedUserBeforeBusinessCall() {
        var instance = processInstance("proc-1", "REQ-1", "definition-1");
        var query = processQuery(instance);
        var taskQuery = taskQuery(task("task-1", "TA2"));
        when(runtimeService.createProcessInstanceQuery()).thenReturn(query);
        when(identityService.currentUser()).thenReturn(user("other", List.of()));
        when(runtimeService.getVariables("proc-1")).thenReturn(Map.of("requestorUserId", "requestor"));
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskService.getIdentityLinksForTask("task-1")).thenReturn(List.of());

        assertThatThrownBy(() -> service.cancel("proc-1", new CancelProcessRequest("bad actor", null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not allowed to cancel");
    }

    private static AuthenticatedUser user(String userId, List<String> groups) {
        return new AuthenticatedUser(userId, userId, userId, userId + "@bank.example", groups);
    }

    private static WorkflowDefinitionVersionEntity version(int versionNo, String processDefinitionId) {
        var version = new WorkflowDefinitionVersionEntity();
        version.setVersionNo(versionNo);
        version.setFlowableProcessDefinitionId(processDefinitionId);
        version.setStatus(WorkflowVersionStatus.ACTIVE);
        return version;
    }

    private static ProcessInstance processInstance(String id, String businessKey, String processDefinitionId) {
        var instance = org.mockito.Mockito.mock(ProcessInstance.class);
        lenient().when(instance.getId()).thenReturn(id);
        lenient().when(instance.getBusinessKey()).thenReturn(businessKey);
        lenient().when(instance.getProcessDefinitionId()).thenReturn(processDefinitionId);
        return instance;
    }

    private static ProcessInstanceQuery processQuery(ProcessInstance instance) {
        var query = org.mockito.Mockito.mock(ProcessInstanceQuery.class);
        lenient().when(query.processInstanceId(any())).thenReturn(query);
        lenient().when(query.singleResult()).thenReturn(instance);
        return query;
    }

    private static TaskQuery taskQuery(Task task) {
        var query = org.mockito.Mockito.mock(TaskQuery.class);
        lenient().when(query.processInstanceId(any())).thenReturn(query);
        lenient().when(query.active()).thenReturn(query);
        lenient().when(query.list()).thenReturn(List.of(task));
        return query;
    }

    private static Task task(String id, String assignee) {
        var task = org.mockito.Mockito.mock(Task.class);
        lenient().when(task.getId()).thenReturn(id);
        lenient().when(task.getAssignee()).thenReturn(assignee);
        return task;
    }

    private static org.flowable.identitylink.api.IdentityLink identityLink(String type, String userId, String groupId) {
        var link = org.mockito.Mockito.mock(org.flowable.identitylink.api.IdentityLink.class);
        lenient().when(link.getType()).thenReturn(type);
        lenient().when(link.getUserId()).thenReturn(userId);
        lenient().when(link.getGroupId()).thenReturn(groupId);
        return link;
    }
}
