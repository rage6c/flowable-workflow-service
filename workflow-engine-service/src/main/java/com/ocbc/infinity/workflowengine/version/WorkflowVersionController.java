package com.ocbc.infinity.workflowengine.version;

import java.util.List;

import com.ocbc.infinity.workflowengine.common.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workflow-engine/admin/workflows/{workflowKey}/versions")
public class WorkflowVersionController {

    private final WorkflowVersionService versionService;

    public WorkflowVersionController(WorkflowVersionService versionService) {
        this.versionService = versionService;
    }

    @GetMapping
    @PreAuthorize("@authorizationService.isWorkflowAdmin(authentication)")
    public ApiResponse<List<WorkflowVersionResponse>> versions(@PathVariable String workflowKey) {
        return ApiResponse.ok(versionService.versions(workflowKey));
    }

    @PostMapping("/{versionNo}/activate")
    @PreAuthorize("@authorizationService.isWorkflowAdmin(authentication)")
    public ApiResponse<WorkflowVersionResponse> activate(@PathVariable String workflowKey, @PathVariable int versionNo) {
        return ApiResponse.ok(versionService.activate(workflowKey, versionNo));
    }

    @PostMapping("/{versionNo}/suspend")
    @PreAuthorize("@authorizationService.isWorkflowAdmin(authentication)")
    public ApiResponse<WorkflowVersionResponse> suspend(@PathVariable String workflowKey, @PathVariable int versionNo) {
        return ApiResponse.ok(versionService.suspend(workflowKey, versionNo));
    }

    @PostMapping("/{versionNo}/rollback")
    @PreAuthorize("@authorizationService.isWorkflowAdmin(authentication)")
    public ApiResponse<WorkflowVersionResponse> rollback(@PathVariable String workflowKey, @PathVariable int versionNo) {
        return ApiResponse.ok(versionService.rollback(workflowKey, versionNo));
    }
}
