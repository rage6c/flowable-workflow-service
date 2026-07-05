package com.ocbc.infinity.workflowengine.task;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.ocbc.infinity.workflowengine.audit.AuditContext;
import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import com.ocbc.infinity.workflowengine.identity.AuthenticatedUser;
import com.ocbc.infinity.workflowengine.identity.JwtIdentityService;
import com.ocbc.infinity.workflowengine.integration.ActionEvaluationRequest;
import com.ocbc.infinity.workflowengine.integration.WorkflowBusinessClient;
import org.flowable.common.engine.api.FlowableObjectNotFoundException;
import org.flowable.common.engine.api.FlowableOptimisticLockingException;
import org.flowable.common.engine.api.FlowableTaskAlreadyClaimedException;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.identitylink.api.IdentityLink;
import org.flowable.task.api.Task;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkflowTaskService {

    private final TaskService taskService;
    private final RuntimeService runtimeService;
    private final JwtIdentityService identityService;
    private final WorkflowBusinessClient businessClient;
    private final AuditService auditService;

    public WorkflowTaskService(
            TaskService taskService,
            RuntimeService runtimeService,
            JwtIdentityService identityService,
            WorkflowBusinessClient businessClient,
            AuditService auditService
    ) {
        this.taskService = taskService;
        this.runtimeService = runtimeService;
        this.identityService = identityService;
        this.businessClient = businessClient;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<TaskSummaryResponse> myTasks(String workflowKey) {
        var user = identityService.currentUser();
        var assigned = taskService.createTaskQuery()
                .taskAssignee(user.userId())
                .active()
                .list();
        var directCandidates = taskService.createTaskQuery()
                .taskCandidateUser(user.userId())
                .active()
                .list();
        var candidates = user.groups().isEmpty()
                ? List.<Task>of()
                : taskService.createTaskQuery()
                        .taskCandidateGroupIn(user.groups())
                        .active()
                        .list();
        var merged = new ArrayList<Task>();
        merged.addAll(assigned);
        directCandidates.stream()
                .filter(task -> merged.stream().noneMatch(existing -> existing.getId().equals(task.getId())))
                .forEach(merged::add);
        candidates.stream()
                .filter(task -> merged.stream().noneMatch(existing -> existing.getId().equals(task.getId())))
                .forEach(merged::add);
        return merged.stream()
                .filter(task -> workflowKey == null || workflowKey.equals(runtimeService.getVariable(task.getProcessInstanceId(), "workflowKey")))
                .map(this::toSummary)
                .toList();
    }

    @Transactional
    public TaskSummaryResponse claim(String taskId) {
        var task = task(taskId);
        var user = identityService.currentUser();
        assertCanClaim(task, user);
        taskService.claim(taskId, user.userId());
        auditService.record(AuditEventType.TASK, AuditResult.SUCCESS, "Claimed task " + taskId, taskAuditContext(task, null));
        return toSummary(taskService.createTaskQuery().taskId(taskId).singleResult());
    }

    @Transactional
    public TaskSummaryResponse unclaim(String taskId) {
        var task = task(taskId);
        var user = identityService.currentUser();
        if (!user.userId().equals(task.getAssignee())) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, HttpStatus.FORBIDDEN, "Only the task assignee can unclaim this task");
        }
        taskService.unclaim(taskId);
        auditService.record(AuditEventType.TASK, AuditResult.SUCCESS, "Unclaimed task " + taskId, taskAuditContext(task, null));
        return toSummary(taskService.createTaskQuery().taskId(taskId).singleResult());
    }

    @Transactional
    public CompleteTaskResponse complete(String taskId, CompleteTaskRequest request) {
        var task = task(taskId);
        var user = identityService.currentUser();
        assertCanComplete(task, user);
        assertRemarksIfRequired(request.actionCode(), request.remarks());
        claimIfNeeded(task, user.userId());
        var variables = runtimeService.getVariables(task.getProcessInstanceId());
        var workflowKey = stringVariable(variables, "workflowKey");
        var workflowVersion = intVariable(variables, "workflowVersion");

        var evaluation = businessClient.evaluateAction(new ActionEvaluationRequest(
                workflowKey,
                workflowVersion,
                task.getProcessInstanceId(),
                taskId,
                task.getTaskDefinitionKey(),
                request.actionCode(),
                request.remarks(),
                new ActionEvaluationRequest.Actor(user.userId(), user.groups()),
                request.formData(),
                variables
        ));

        if (!evaluation.success()) {
            throw new ApiException(
                    ErrorCode.BUSINESS_VALIDATION_FAILED,
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    evaluation.message() == null ? "Business action rejected" : evaluation.message()
            );
        }

        Map<String, Object> completionVariables = new HashMap<>();
        completionVariables.put("actionCode", request.actionCode());
        completionVariables.put("actionRemarks", request.remarks());
        completionVariables.put("currentBusinessStatus", evaluation.businessStatus());
        if (evaluation.variables() != null) {
            completionVariables.putAll(evaluation.variables());
        }
        if (evaluation.candidateUsers() != null) {
            completionVariables.put("candidateUsers", evaluation.candidateUsers());
        }
        if (evaluation.candidateGroups() != null) {
            completionVariables.put("candidateGroups", evaluation.candidateGroups());
        }

        runtimeService.setVariables(task.getProcessInstanceId(), completionVariables);
        var completed = evaluation.completeCurrentTask();
        if (completed) {
            try {
                taskService.complete(taskId, completionVariables);
            } catch (FlowableObjectNotFoundException | FlowableOptimisticLockingException exception) {
                throw new ApiException(
                        ErrorCode.TASK_ACTION_NOT_ALLOWED,
                        HttpStatus.CONFLICT,
                        "Task changed before completion could be saved"
                );
            }
        }

        auditService.record(
                AuditEventType.TASK,
                AuditResult.SUCCESS,
                "Completed action " + request.actionCode(),
                taskAuditContext(task, request.actionCode(), variables)
        );
        return new CompleteTaskResponse(taskId, request.actionCode(), evaluation.decision(), evaluation.businessStatus(), completed);
    }

    private static void assertRemarksIfRequired(String actionCode, String remarks) {
        if (requiresRemarks(actionCode) && (remarks == null || remarks.isBlank())) {
            throw new ApiException(
                    ErrorCode.TASK_ACTION_NOT_ALLOWED,
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Remarks are required for " + actionCode
            );
        }
    }

    private static boolean requiresRemarks(String actionCode) {
        return "Cancel".equalsIgnoreCase(actionCode) || "TAReject".equalsIgnoreCase(actionCode);
    }

    private AuditContext taskAuditContext(Task task, String actionCode) {
        var variables = runtimeService.getVariables(task.getProcessInstanceId());
        return taskAuditContext(task, actionCode, variables == null ? Map.of() : variables);
    }

    private AuditContext taskAuditContext(Task task, String actionCode, Map<String, Object> variables) {
        return AuditContext.task(
                stringVariable(variables, "workflowKey"),
                intVariable(variables, "workflowVersion"),
                task.getProcessInstanceId(),
                task.getId(),
                stringVariable(variables, "requestNumber"),
                actionCode
        );
    }

    private boolean claimIfNeeded(Task task, String userId) {
        if (task.getAssignee() == null || task.getAssignee().isBlank()) {
            try {
                taskService.claim(task.getId(), userId);
                return true;
            } catch (FlowableTaskAlreadyClaimedException exception) {
                throw new ApiException(
                        ErrorCode.TASK_ACTION_NOT_ALLOWED,
                        HttpStatus.CONFLICT,
                        "Task is already claimed by another user"
                );
            }
        }
        return false;
    }

    private void assertCanClaim(Task task, AuthenticatedUser user) {
        if (task.getAssignee() != null && !task.getAssignee().isBlank()) {
            if (user.userId().equals(task.getAssignee())) {
                return;
            }
            throw new ApiException(ErrorCode.UNAUTHORIZED, HttpStatus.FORBIDDEN, "Task is already assigned to another user");
        }
        if (!isCandidate(task, user)) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, HttpStatus.FORBIDDEN, "User is not a candidate for this task");
        }
    }

    private void assertCanComplete(Task task, AuthenticatedUser user) {
        if (task.getAssignee() != null && !task.getAssignee().isBlank()) {
            if (user.userId().equals(task.getAssignee())) {
                return;
            }
            throw new ApiException(ErrorCode.UNAUTHORIZED, HttpStatus.FORBIDDEN, "Only the assignee can complete this task");
        }
        if (!isCandidate(task, user)) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, HttpStatus.FORBIDDEN, "User is not a candidate for this task");
        }
    }

    private boolean isCandidate(Task task, AuthenticatedUser user) {
        return taskService.getIdentityLinksForTask(task.getId()).stream()
                .filter(link -> "candidate".equals(link.getType()))
                .anyMatch(link -> user.userId().equals(link.getUserId())
                        || (link.getGroupId() != null && user.groups().contains(link.getGroupId())));
    }

    private Task task(String taskId) {
        var task = taskService.createTaskQuery().taskId(taskId).singleResult();
        if (task == null) {
            throw new ApiException(ErrorCode.WORKFLOW_NOT_FOUND, HttpStatus.NOT_FOUND, "Task not found");
        }
        return task;
    }

    private TaskSummaryResponse toSummary(Task task) {
        var links = taskService.getIdentityLinksForTask(task.getId());
        var candidateUsers = links.stream()
                .filter(link -> "candidate".equals(link.getType()))
                .map(IdentityLink::getUserId)
                .filter(value -> value != null && !value.isBlank())
                .toList();
        var candidateGroups = links.stream()
                .filter(link -> "candidate".equals(link.getType()))
                .map(IdentityLink::getGroupId)
                .filter(value -> value != null && !value.isBlank())
                .toList();
        var created = task.getCreateTime() == null ? null : task.getCreateTime().toInstant();
        return new TaskSummaryResponse(
                task.getId(),
                task.getProcessInstanceId(),
                task.getTaskDefinitionKey(),
                task.getName(),
                task.getAssignee(),
                created,
                candidateUsers,
                candidateGroups
        );
    }

    private static String stringVariable(Map<String, Object> variables, String name) {
        var value = variables.get(name);
        return value == null ? null : String.valueOf(value);
    }

    private static Integer intVariable(Map<String, Object> variables, String name) {
        var value = variables.get(name);
        if (value instanceof Number number) {
            return number.intValue();
        }
        return value == null ? null : Integer.valueOf(String.valueOf(value));
    }
}
