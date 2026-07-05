package com.ocbc.infinity.workflowengine.admin;

import com.ocbc.infinity.workflowengine.common.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workflow-engine/admin")
public class AdminOperationController {

    private final AdminOperationService adminOperationService;

    public AdminOperationController(AdminOperationService adminOperationService) {
        this.adminOperationService = adminOperationService;
    }

    @PostMapping("/jobs/{jobId}/retry")
    @PreAuthorize("@authorizationService.isWorkflowAdmin(authentication)")
    public ApiResponse<String> retryJob(@PathVariable String jobId, @RequestBody RetryRequest request) {
        return ApiResponse.ok(adminOperationService.retryJob(jobId, request));
    }

    @PostMapping("/workflows/{workflowKey}/migrations")
    @PreAuthorize("@authorizationService.isWorkflowAdmin(authentication)")
    public ApiResponse<String> migrate(@PathVariable String workflowKey, @RequestBody MigrationRequest request) {
        return ApiResponse.ok(adminOperationService.migrate(workflowKey, request));
    }
}
