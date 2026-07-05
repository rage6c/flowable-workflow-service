package com.ocbc.infinity.workflowengine.task;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.ocbc.infinity.workflowengine.audit.AuditContext;
import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import com.ocbc.infinity.workflowengine.integration.MailNotificationClient;
import com.ocbc.infinity.workflowengine.integration.MailNotificationRequest;
import org.flowable.engine.TaskService;
import org.flowable.identitylink.api.IdentityLink;
import org.flowable.task.api.Task;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class TaskNotificationService {

    private final TaskService taskService;
    private final MailNotificationClient mailClient;
    private final WorkflowEngineProperties properties;
    private final AuditService auditService;

    public TaskNotificationService(
            TaskService taskService,
            MailNotificationClient mailClient,
            WorkflowEngineProperties properties,
            AuditService auditService
    ) {
        this.taskService = taskService;
        this.mailClient = mailClient;
        this.properties = properties;
        this.auditService = auditService;
    }

    public void queueTaskCreated(String taskId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendTaskCreatedNotification(taskId);
                }
            });
            return;
        }
        sendTaskCreatedNotification(taskId);
    }

    @Async
    public void sendTaskCreatedNotification(String taskId) {
        var task = taskService.createTaskQuery().taskId(taskId).singleResult();
        if (task == null) {
            return;
        }
        var recipients = recipients(task);
        var taskUrl = properties.getIntegration().getMail().getTaskUrlTemplate()
                .replace("{taskId}", task.getId());
        var body = """
                A workflow task is waiting for action.

                Task: %s
                Task ID: %s
                Process Instance: %s
                Link: %s
                """.formatted(task.getName(), task.getId(), task.getProcessInstanceId(), taskUrl);
        try {
            mailClient.send(new MailNotificationRequest(
                    recipients,
                    "Workflow task assigned: " + task.getName(),
                    body,
                    Map.of("taskId", task.getId(), "processInstanceId", task.getProcessInstanceId())
            ));
            auditService.record(
                    AuditEventType.NOTIFICATION,
                    AuditResult.SUCCESS,
                    "Sent user-task notification for " + task.getId(),
                    AuditContext.task(null, null, task.getProcessInstanceId(), task.getId(), null, "TaskCreated")
            );
        } catch (RuntimeException exception) {
            auditService.record(
                    AuditEventType.NOTIFICATION,
                    AuditResult.FAILURE,
                    "Failed user-task notification for " + task.getId(),
                    AuditContext.task(null, null, task.getProcessInstanceId(), task.getId(), null, "TaskCreated")
            );
        }
    }

    private List<String> recipients(Task task) {
        Set<String> recipients = new LinkedHashSet<>();
        if (task.getAssignee() != null && !task.getAssignee().isBlank()) {
            recipients.add(toMailbox(task.getAssignee()));
        }
        var links = taskService.getIdentityLinksForTask(task.getId());
        for (IdentityLink link : links) {
            if (!"candidate".equals(link.getType())) {
                continue;
            }
            if (link.getUserId() != null && !link.getUserId().isBlank()) {
                recipients.add(toMailbox(link.getUserId()));
            }
            if (link.getGroupId() != null && !link.getGroupId().isBlank()) {
                var groupMailbox = properties.getIntegration().getMail().getGroupMailboxes().get(link.getGroupId());
                if (groupMailbox != null && !groupMailbox.isBlank()) {
                    recipients.add(groupMailbox);
                }
            }
        }
        return new ArrayList<>(recipients);
    }

    private static String toMailbox(String userOrEmail) {
        return userOrEmail.contains("@") ? userOrEmail : userOrEmail + "@bank.example";
    }
}
