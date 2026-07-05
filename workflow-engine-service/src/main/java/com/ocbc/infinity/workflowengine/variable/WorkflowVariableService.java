package com.ocbc.infinity.workflowengine.variable;

import java.util.Map;

import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import com.ocbc.infinity.workflowengine.identity.AuthenticatedUser;
import com.ocbc.infinity.workflowengine.identity.JwtIdentityService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;

@Service
public class WorkflowVariableService {

    private final RuntimeService runtimeService;
    private final TaskService taskService;
    private final JwtIdentityService identityService;
    private final WorkflowEngineProperties properties;
    private final VariableSanitizer sanitizer;

    public WorkflowVariableService(
            RuntimeService runtimeService,
            TaskService taskService,
            JwtIdentityService identityService,
            WorkflowEngineProperties properties,
            VariableSanitizer sanitizer
    ) {
        this.runtimeService = runtimeService;
        this.taskService = taskService;
        this.identityService = identityService;
        this.properties = properties;
        this.sanitizer = sanitizer;
    }

    public Map<String, Object> processVariables(String processInstanceId) {
        var variables = runtimeService.getVariables(processInstanceId);
        var user = identityService.currentUser();
        if (!canRead(processInstanceId, variables, user)) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, HttpStatus.FORBIDDEN, "User is not allowed to read process variables");
        }
        return sanitizer.sanitize(variables);
    }

    public void setProcessVariables(String processInstanceId, Map<String, Object> variables) {
        var existingVariables = runtimeService.getVariables(processInstanceId);
        var user = identityService.currentUser();
        if (!isRequestor(existingVariables, user) && !isAdmin(user)) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, HttpStatus.FORBIDDEN, "User is not allowed to update process variables");
        }
        sanitizer.assertNoProtectedWrites(variables);
        runtimeService.setVariables(processInstanceId, variables);
    }

    private boolean canRead(String processInstanceId, Map<String, Object> variables, AuthenticatedUser user) {
        return isRequestor(variables, user) || isAdmin(user) || hasActiveTaskAccess(processInstanceId, user);
    }

    private boolean isRequestor(Map<String, Object> variables, AuthenticatedUser user) {
        var requestor = variables.get("requestorUserId");
        return requestor != null && user.userId().equals(String.valueOf(requestor));
    }

    private boolean isAdmin(AuthenticatedUser user) {
        return properties.getSecurity().getAdminGroups().stream().anyMatch(user.groups()::contains);
    }

    private boolean hasActiveTaskAccess(String processInstanceId, AuthenticatedUser user) {
        return taskService.createTaskQuery()
                .processInstanceId(processInstanceId)
                .active()
                .list()
                .stream()
                .anyMatch(task -> user.userId().equals(task.getAssignee())
                        || taskService.getIdentityLinksForTask(task.getId()).stream()
                                .filter(link -> "candidate".equals(link.getType()))
                                .anyMatch(link -> user.userId().equals(link.getUserId())
                                        || (link.getGroupId() != null && user.groups().contains(link.getGroupId()))));
    }
}
