package com.ocbc.infinity.workflowengine.audit;

import java.util.List;

import com.ocbc.infinity.workflowengine.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workflow-engine/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public ApiResponse<List<AuditEventEntity>> recent(
            @RequestParam String workflowKey,
            @RequestParam String businessKey
    ) {
        return ApiResponse.ok(auditService.recentForBusinessKey(workflowKey, businessKey));
    }
}
