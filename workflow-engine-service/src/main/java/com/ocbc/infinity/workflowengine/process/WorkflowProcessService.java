package com.ocbc.infinity.workflowengine.process;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.ocbc.infinity.workflowengine.audit.AuditContext;
import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import com.ocbc.infinity.workflowengine.identity.AuthenticatedUser;
import com.ocbc.infinity.workflowengine.identity.JwtIdentityService;
import com.ocbc.infinity.workflowengine.integration.ActionEvaluationRequest;
import com.ocbc.infinity.workflowengine.integration.BusinessStartRequest;
import com.ocbc.infinity.workflowengine.integration.WorkflowBusinessClient;
import com.ocbc.infinity.workflowengine.version.WorkflowVersionService;
import org.flowable.bpmn.model.EndEvent;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkflowProcessService {

    private static final String DEFAULT_CLOSURE_ACTIVITY_ID = "Closure";

    private final RuntimeService runtimeService;
    private final RepositoryService repositoryService;
    private final TaskService taskService;
    private final WorkflowVersionService versionService;
    private final WorkflowBusinessClient businessClient;
    private final JwtIdentityService identityService;
    private final WorkflowEngineProperties properties;
    private final AuditService auditService;

    public WorkflowProcessService(
            RuntimeService runtimeService,
            RepositoryService repositoryService,
            TaskService taskService,
            WorkflowVersionService versionService,
            WorkflowBusinessClient businessClient,
            JwtIdentityService identityService,
            WorkflowEngineProperties properties,
            AuditService auditService
    ) {
        this.runtimeService = runtimeService;
        this.repositoryService = repositoryService;
        this.taskService = taskService;
        this.versionService = versionService;
        this.businessClient = businessClient;
        this.identityService = identityService;
        this.properties = properties;
        this.auditService = auditService;
    }

    @Transactional
    public ProcessInstanceResponse start(StartProcessRequest request) {
        var version = versionService.activeVersion(request.workflowKey());
        var user = identityService.currentUser();
        var startResponse = businessClient.start(new BusinessStartRequest(
                request.workflowKey(),
                version.getVersionNo(),
                request.businessKey(),
                new BusinessStartRequest.Actor(user.userId(), user.displayName(), user.groups()),
                request.formData()
        ));

        Map<String, Object> variables = new HashMap<>();
        variables.put("workflowKey", request.workflowKey());
        variables.put("workflowVersion", version.getVersionNo());
        variables.put("requestorUserId", user.userId());
        variables.put("requestorName", user.displayName());
        variables.put("formData", request.formData());
        variables.put("currentBusinessStatus", startResponse.businessStatus());
        variables.put("requestId", startResponse.requestId());
        variables.put("requestNumber", startResponse.requestNumber());
        if (startResponse.variables() != null) {
            variables.putAll(startResponse.variables());
        }

        var businessKey = startResponse.requestNumber() != null ? startResponse.requestNumber() : request.businessKey();
        var instance = runtimeService.startProcessInstanceById(
                version.getFlowableProcessDefinitionId(),
                businessKey,
                variables
        );
        auditService.record(
                AuditEventType.PROCESS,
                AuditResult.SUCCESS,
                "Started process " + instance.getId(),
                AuditContext.process(request.workflowKey(), version.getVersionNo(), instance.getId(), businessKey)
        );
        return query(instance.getId());
    }

    @Transactional
    public void cancel(String processInstanceId, CancelProcessRequest request) {
        var instance = runtimeService.createProcessInstanceQuery()
                .processInstanceId(processInstanceId)
                .singleResult();
        if (instance == null) {
            throw new ApiException(ErrorCode.WORKFLOW_NOT_FOUND, HttpStatus.NOT_FOUND, "Process instance not found");
        }
        var user = identityService.currentUser();
        var variables = runtimeService.getVariables(processInstanceId);
        assertCanCancel(processInstanceId, variables, user);
        var actionCode = request.actionCode() == null || request.actionCode().isBlank() ? "Cancel" : request.actionCode();
        var currentState = runtimeService.getActiveActivityIds(processInstanceId).stream().findFirst().orElse(null);
        var evaluation = businessClient.evaluateAction(new ActionEvaluationRequest(
                stringVariable(variables, "workflowKey"),
                intVariable(variables, "workflowVersion"),
                processInstanceId,
                null,
                currentState,
                actionCode,
                request.reason(),
                new ActionEvaluationRequest.Actor(user.userId(), user.groups()),
                Map.of(),
                variables
        ));
        if (!evaluation.success()) {
            throw new ApiException(
                    ErrorCode.BUSINESS_VALIDATION_FAILED,
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    evaluation.message() == null ? "Business cancel rejected" : evaluation.message()
            );
        }
        terminateProcessInstance(instance.getProcessDefinitionId(), processInstanceId, request.reason());
        auditService.record(
                AuditEventType.PROCESS,
                AuditResult.SUCCESS,
                "Cancelled process " + processInstanceId,
                new AuditContext(
                        stringVariable(variables, "workflowKey"),
                        intVariable(variables, "workflowVersion"),
                        processInstanceId,
                        null,
                        instance.getBusinessKey(),
                        actionCode,
                        null
                )
        );
    }

    @Transactional(readOnly = true)
    public ProcessInstanceResponse query(String processInstanceId) {
        var instance = runtimeService.createProcessInstanceQuery()
                .processInstanceId(processInstanceId)
                .singleResult();
        if (instance == null) {
            throw new ApiException(ErrorCode.WORKFLOW_NOT_FOUND, HttpStatus.NOT_FOUND, "Process instance not found");
        }
        var variables = runtimeService.getVariables(processInstanceId);
        return new ProcessInstanceResponse(
                processInstanceId,
                stringVariable(variables, "workflowKey"),
                intVariable(variables, "workflowVersion"),
                instance.getBusinessKey(),
                stringVariable(variables, "currentBusinessStatus"),
                runtimeService.getActiveActivityIds(processInstanceId),
                variables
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

    private void assertCanCancel(String processInstanceId, Map<String, Object> variables, AuthenticatedUser user) {
        if (user.userId().equals(stringVariable(variables, "requestorUserId"))) {
            return;
        }
        if (properties.getSecurity().getAdminGroups().stream().anyMatch(user.groups()::contains)) {
            return;
        }
        if (hasActiveTaskAccess(processInstanceId, user)) {
            return;
        }
        throw new ApiException(ErrorCode.UNAUTHORIZED, HttpStatus.FORBIDDEN, "User is not allowed to cancel this process instance");
    }

    private boolean hasActiveTaskAccess(String processInstanceId, AuthenticatedUser user) {
        return taskService.createTaskQuery()
                .processInstanceId(processInstanceId)
                .active()
                .list()
                .stream()
                .anyMatch(task -> user.userId().equals(task.getAssignee()) || isCandidate(task.getId(), user));
    }

    private boolean isCandidate(String taskId, AuthenticatedUser user) {
        return taskService.getIdentityLinksForTask(taskId).stream()
                .filter(link -> "candidate".equals(link.getType()))
                .anyMatch(link -> user.userId().equals(link.getUserId())
                        || (link.getGroupId() != null && user.groups().contains(link.getGroupId())));
    }

    private void terminateProcessInstance(String processDefinitionId, String processInstanceId, String reason) {
        if (hasClosureEndEvent(processDefinitionId)) {
            List<String> activeActivityIds = runtimeService.getActiveActivityIds(processInstanceId).stream()
                    .filter(activityId -> !DEFAULT_CLOSURE_ACTIVITY_ID.equals(activityId))
                    .distinct()
                    .toList();
            if (!activeActivityIds.isEmpty()) {
                runtimeService.createChangeActivityStateBuilder()
                        .processInstanceId(processInstanceId)
                        .moveActivityIdsToSingleActivityId(activeActivityIds, DEFAULT_CLOSURE_ACTIVITY_ID)
                        .processVariable("currentBusinessStatus", "Cancelled")
                        .processVariable("cancelReason", reason)
                        .changeState();
                return;
            }
        }
        runtimeService.deleteProcessInstance(processInstanceId, reason);
    }

    private boolean hasClosureEndEvent(String processDefinitionId) {
        var flowElement = repositoryService.getBpmnModel(processDefinitionId).getFlowElement(DEFAULT_CLOSURE_ACTIVITY_ID);
        return flowElement instanceof EndEvent;
    }
}
