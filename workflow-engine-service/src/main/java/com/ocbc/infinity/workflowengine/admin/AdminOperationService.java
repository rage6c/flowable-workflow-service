package com.ocbc.infinity.workflowengine.admin;

import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import org.springframework.stereotype.Service;

@Service
public class AdminOperationService {

    private final AuditService auditService;

    public AdminOperationService(AuditService auditService) {
        this.auditService = auditService;
    }

    public String retryJob(String jobId, RetryRequest request) {
        auditService.record(AuditEventType.RETRY, AuditResult.RETRYING, "Retry requested for job " + jobId);
        return "Retry queued for job " + jobId;
    }

    public String migrate(String workflowKey, MigrationRequest request) {
        auditService.record(AuditEventType.MIGRATION, AuditResult.SUCCESS, "Migration requested for " + workflowKey);
        return request.dryRun() ? "Migration dry run completed" : "Migration submitted";
    }
}
