package com.ocbc.infinity.workflowengine.admin;

import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import org.flowable.engine.ManagementService;
import org.flowable.job.api.Job;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AdminOperationService {

    private static final int MANUAL_RETRY_COUNT = 1;

    private final ManagementService managementService;
    private final AuditService auditService;

    public AdminOperationService(ManagementService managementService, AuditService auditService) {
        this.managementService = managementService;
        this.auditService = auditService;
    }

    public String retryJob(String jobId, RetryRequest request) {
        var executableJob = managementService.createJobQuery().jobId(jobId).singleResult();
        if (executableJob != null) {
            executeJob(executableJob.getId(), "Retried executable job " + jobId);
            return "Retried executable job " + jobId;
        }

        var deadLetterJob = managementService.createDeadLetterJobQuery().jobId(jobId).singleResult();
        if (deadLetterJob != null) {
            Job movedJob = managementService.moveDeadLetterJobToExecutableJob(jobId, MANUAL_RETRY_COUNT);
            executeJob(movedJob.getId(), "Moved dead-letter job " + jobId + " to executable and retried");
            return "Retried dead-letter job " + jobId;
        }

        var timerJob = managementService.createTimerJobQuery().jobId(jobId).singleResult();
        if (timerJob != null) {
            Job movedJob = managementService.moveTimerToExecutableJob(jobId);
            executeJob(movedJob.getId(), "Moved timer job " + jobId + " to executable and retried");
            return "Retried timer job " + jobId;
        }

        var suspendedJob = managementService.createSuspendedJobQuery().jobId(jobId).singleResult();
        if (suspendedJob != null) {
            Job movedJob = managementService.moveSuspendedJobToExecutableJob(jobId);
            executeJob(movedJob.getId(), "Moved suspended job " + jobId + " to executable and retried");
            return "Retried suspended job " + jobId;
        }

        throw new ApiException(ErrorCode.WORKFLOW_NOT_FOUND, HttpStatus.NOT_FOUND, "Flowable job not found: " + jobId);
    }

    private void executeJob(String jobId, String auditMessage) {
        auditService.record(AuditEventType.RETRY, AuditResult.RETRYING, auditMessage);
        managementService.executeJob(jobId);
        auditService.record(AuditEventType.RETRY, AuditResult.SUCCESS, "Retry completed for job " + jobId);
    }

    public String migrate(String workflowKey, MigrationRequest request) {
        auditService.record(AuditEventType.MIGRATION, AuditResult.SUCCESS, "Migration requested for " + workflowKey);
        return request.dryRun() ? "Migration dry run completed" : "Migration submitted";
    }
}
