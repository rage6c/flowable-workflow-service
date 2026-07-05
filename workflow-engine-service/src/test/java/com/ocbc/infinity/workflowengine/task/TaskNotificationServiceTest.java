package com.ocbc.infinity.workflowengine.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.ocbc.infinity.workflowengine.audit.AuditContext;
import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import com.ocbc.infinity.workflowengine.integration.MailNotificationClient;
import com.ocbc.infinity.workflowengine.integration.MailNotificationRequest;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.common.engine.api.delegate.event.FlowableEntityEvent;
import org.flowable.engine.TaskService;
import org.flowable.identitylink.api.IdentityLink;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TaskNotificationServiceTest {

    @Mock
    TaskService taskService;

    @Mock
    MailNotificationClient mailClient;

    @Mock
    AuditService auditService;

    @Test
    void queueTaskCreatedSendsMailToAssigneeCandidateUsersAndGroups() {
        var task = task("task-1", "proc-1", "TA Approval", "owner");
        var query = taskQuery(task);
        var candidateUser = identityLink("candidate", "ta1@bank.example", null);
        var candidateGroup = identityLink("candidate", null, "TA Admin");
        var ignored = identityLink("participant", "reader", null);
        when(taskService.createTaskQuery()).thenReturn(query);
        when(taskService.getIdentityLinksForTask("task-1")).thenReturn(List.of(candidateUser, candidateGroup, ignored));
        var requestCaptor = ArgumentCaptor.forClass(MailNotificationRequest.class);

        service().queueTaskCreated("task-1");

        verify(mailClient).send(requestCaptor.capture());
        assertThat(requestCaptor.getValue().recipients())
                .containsExactly("owner@bank.example", "ta1@bank.example", "ta-admin@bank.example");
        assertThat(requestCaptor.getValue().subject()).isEqualTo("Workflow task assigned: TA Approval");
        assertThat(requestCaptor.getValue().body()).contains("http://workflow/tasks/task-1");
        verify(auditService).record(
                org.mockito.Mockito.eq(AuditEventType.NOTIFICATION),
                org.mockito.Mockito.eq(AuditResult.SUCCESS),
                org.mockito.Mockito.eq("Sent user-task notification for task-1"),
                org.mockito.Mockito.any(AuditContext.class)
        );
    }

    @Test
    void sendTaskCreatedNotificationSkipsMissingTask() {
        var query = taskQuery(null);
        when(taskService.createTaskQuery()).thenReturn(query);

        service().sendTaskCreatedNotification("missing");

        verify(mailClient, never()).send(any());
    }

    @Test
    void sendTaskCreatedNotificationAuditsMailFailure() {
        var task = task("task-1", "proc-1", "TA Approval", "owner@bank.example");
        var query = taskQuery(task);
        when(taskService.createTaskQuery()).thenReturn(query);
        when(taskService.getIdentityLinksForTask("task-1")).thenReturn(List.of());
        org.mockito.Mockito.doThrow(new IllegalStateException("mail down")).when(mailClient).send(any());

        service().sendTaskCreatedNotification("task-1");

        verify(auditService).record(
                org.mockito.Mockito.eq(AuditEventType.NOTIFICATION),
                org.mockito.Mockito.eq(AuditResult.FAILURE),
                org.mockito.Mockito.eq("Failed user-task notification for task-1"),
                org.mockito.Mockito.any(AuditContext.class)
        );
    }

    @Test
    void listenerQueuesNotificationOnlyForCreatedTaskEvents() {
        var notificationService = org.mockito.Mockito.mock(TaskNotificationService.class);
        var listener = new GenericUserTaskNotificationListener(notificationService);
        var task = task("task-1", "proc-1", "TA Approval", null);
        var event = org.mockito.Mockito.mock(FlowableEntityEvent.class);
        when(event.getType()).thenReturn(FlowableEngineEventType.TASK_CREATED);
        when(event.getEntity()).thenReturn(task);

        listener.onEvent(event);

        verify(notificationService).queueTaskCreated("task-1");
        assertThat(listener.isFailOnException()).isFalse();
        assertThat(listener.isFireOnTransactionLifecycleEvent()).isFalse();
        assertThat(listener.getOnTransaction()).isNull();
    }

    private TaskNotificationService service() {
        var properties = new WorkflowEngineProperties();
        properties.getIntegration().getMail().setTaskUrlTemplate("http://workflow/tasks/{taskId}");
        properties.getIntegration().getMail().setGroupMailboxes(Map.of("TA Admin", "ta-admin@bank.example"));
        return new TaskNotificationService(taskService, mailClient, properties, auditService);
    }

    private static TaskQuery taskQuery(Task task) {
        var query = org.mockito.Mockito.mock(TaskQuery.class);
        lenient().when(query.taskId(any())).thenReturn(query);
        lenient().when(query.singleResult()).thenReturn(task);
        return query;
    }

    private static Task task(String id, String processInstanceId, String name, String assignee) {
        var task = org.mockito.Mockito.mock(Task.class);
        lenient().when(task.getId()).thenReturn(id);
        lenient().when(task.getProcessInstanceId()).thenReturn(processInstanceId);
        lenient().when(task.getName()).thenReturn(name);
        lenient().when(task.getAssignee()).thenReturn(assignee);
        return task;
    }

    private static IdentityLink identityLink(String type, String userId, String groupId) {
        var link = org.mockito.Mockito.mock(IdentityLink.class);
        lenient().when(link.getType()).thenReturn(type);
        lenient().when(link.getUserId()).thenReturn(userId);
        lenient().when(link.getGroupId()).thenReturn(groupId);
        return link;
    }
}
