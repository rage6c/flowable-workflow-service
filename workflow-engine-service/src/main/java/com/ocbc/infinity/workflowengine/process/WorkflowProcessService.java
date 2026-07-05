package com.ocbc.infinity.workflowengine.process;

import java.util.HashMap;
import java.util.Map;

import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import com.ocbc.infinity.workflowengine.identity.JwtIdentityService;
import com.ocbc.infinity.workflowengine.integration.ActionEvaluationRequest;
import com.ocbc.infinity.workflowengine.integration.BusinessStartRequest;
import com.ocbc.infinity.workflowengine.integration.WorkflowBusinessClient;
import com.ocbc.infinity.workflowengine.version.WorkflowVersionService;
import org.flowable.engine.RuntimeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkflowProcessService {

    private final RuntimeService runtimeService;
    private final WorkflowVersionService versionService;
    private final WorkflowBusinessClient businessClient;
    private final JwtIdentityService identityService;
    private final AuditService auditService;

    public WorkflowProcessService(
            RuntimeService runtimeService,
            WorkflowVersionService versionService,
            WorkflowBusinessClient businessClient,
            JwtIdentityService identityService,
            AuditService auditService
    ) {
        this.runtimeService = runtimeService;
        this.versionService = versionService;
        this.businessClient = businessClient;
        this.identityService = identityService;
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
        auditService.record(AuditEventType.PROCESS, AuditResult.SUCCESS, "Started process " + instance.getId());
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
        runtimeService.deleteProcessInstance(processInstanceId, request.reason());
        auditService.record(AuditEventType.PROCESS, AuditResult.SUCCESS, "Cancelled process " + processInstanceId);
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
}
