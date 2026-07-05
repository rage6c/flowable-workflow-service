package com.ocbc.infinity.workflowengine.deployment;

import com.ocbc.infinity.workflowengine.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/workflow-engine/admin/workflows")
public class WorkflowDeploymentController {

    private final WorkflowDeploymentService deploymentService;

    public WorkflowDeploymentController(WorkflowDeploymentService deploymentService) {
        this.deploymentService = deploymentService;
    }

    @PostMapping
    @PreAuthorize("@authorizationService.isWorkflowAdmin(authentication)")
    public ApiResponse<WorkflowDeploymentResponse> deployNewWorkflow(
            @RequestPart("bpmnFile") MultipartFile bpmnFile,
            @Valid @RequestPart("metadata") DeploymentMetadataRequest metadata
    ) {
        return ApiResponse.ok(deploymentService.deployNewWorkflow(bpmnFile, metadata));
    }

    @PostMapping("/{workflowKey}/versions")
    @PreAuthorize("@authorizationService.isWorkflowAdmin(authentication)")
    public ApiResponse<WorkflowDeploymentResponse> deployNewVersion(
            @PathVariable String workflowKey,
            @RequestPart("bpmnFile") MultipartFile bpmnFile,
            @Valid @RequestPart("metadata") DeploymentMetadataRequest metadata
    ) {
        return ApiResponse.ok(deploymentService.deployNewVersion(workflowKey, bpmnFile, metadata));
    }
}
