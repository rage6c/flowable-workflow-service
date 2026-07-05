package com.ocbc.infinity.workflowengine.admin;

import java.util.ArrayList;
import java.util.List;

import com.ocbc.infinity.workflowengine.audit.AuditContext;
import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.common.WorkflowVersionStatus;
import com.ocbc.infinity.workflowengine.definition.WorkflowDefinitionEntity;
import com.ocbc.infinity.workflowengine.definition.WorkflowDefinitionRepository;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import org.flowable.engine.ManagementService;
import org.flowable.engine.ProcessMigrationService;
import org.flowable.engine.RuntimeService;
import org.flowable.job.api.Job;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionEntity;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionRepository;

@Service
public class AdminOperationService {

    private static final int MANUAL_RETRY_COUNT = 1;

    private final ManagementService managementService;
    private final ProcessMigrationService processMigrationService;
    private final RuntimeService runtimeService;
    private final WorkflowDefinitionRepository definitionRepository;
    private final WorkflowDefinitionVersionRepository versionRepository;
    private final AuditService auditService;

    public AdminOperationService(
            ManagementService managementService,
            ProcessMigrationService processMigrationService,
            RuntimeService runtimeService,
            WorkflowDefinitionRepository definitionRepository,
            WorkflowDefinitionVersionRepository versionRepository,
            AuditService auditService
    ) {
        this.managementService = managementService;
        this.processMigrationService = processMigrationService;
        this.runtimeService = runtimeService;
        this.definitionRepository = definitionRepository;
        this.versionRepository = versionRepository;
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
        if (request.fromVersion() == null || request.toVersion() == null) {
            throw new ApiException(ErrorCode.MIGRATION_UNSAFE, HttpStatus.BAD_REQUEST, "fromVersion and toVersion are required");
        }
        if (request.processInstanceIds() == null || request.processInstanceIds().isEmpty()) {
            throw new ApiException(ErrorCode.MIGRATION_UNSAFE, HttpStatus.BAD_REQUEST, "At least one process instance id is required");
        }

        var definition = definition(workflowKey);
        var sourceVersion = version(definition, request.fromVersion());
        var targetVersion = version(definition, request.toVersion());
        if (targetVersion.getStatus() == WorkflowVersionStatus.SUSPENDED) {
            throw new ApiException(ErrorCode.MIGRATION_UNSAFE, HttpStatus.CONFLICT, "Cannot migrate to a suspended workflow version");
        }

        var validationErrors = validateMigrationRequest(request.processInstanceIds(), sourceVersion, targetVersion);
        if (!validationErrors.isEmpty()) {
            throw new ApiException(ErrorCode.MIGRATION_UNSAFE, HttpStatus.CONFLICT, String.join("; ", validationErrors));
        }

        if (request.dryRun()) {
            auditService.record(
                    AuditEventType.MIGRATION,
                    AuditResult.SUCCESS,
                    "Migration dry run passed for " + workflowKey,
                    new AuditContext(workflowKey, request.toVersion(), null, null, null, "MigrationDryRun", null)
            );
            return "Migration dry run passed for " + request.processInstanceIds().size() + " process instance(s)";
        }

        for (String processInstanceId : request.processInstanceIds()) {
            processMigrationService.createProcessInstanceMigrationBuilder()
                    .migrateToProcessDefinition(targetVersion.getFlowableProcessDefinitionId())
                    .migrate(processInstanceId);
        }
        auditService.record(
                AuditEventType.MIGRATION,
                AuditResult.SUCCESS,
                "Migrated " + request.processInstanceIds().size() + " instance(s) for " + workflowKey,
                new AuditContext(workflowKey, request.toVersion(), null, null, null, "Migration", null)
        );
        return "Migrated " + request.processInstanceIds().size() + " process instance(s)";
    }

    private List<String> validateMigrationRequest(
            List<String> processInstanceIds,
            WorkflowDefinitionVersionEntity sourceVersion,
            WorkflowDefinitionVersionEntity targetVersion
    ) {
        var errors = new ArrayList<String>();
        for (String processInstanceId : processInstanceIds) {
            var processInstance = runtimeService.createProcessInstanceQuery()
                    .processInstanceId(processInstanceId)
                    .singleResult();
            if (processInstance == null) {
                errors.add("Process instance not found: " + processInstanceId);
                continue;
            }
            if (!sourceVersion.getFlowableProcessDefinitionId().equals(processInstance.getProcessDefinitionId())) {
                errors.add("Process instance " + processInstanceId + " is not running on source version " + sourceVersion.getVersionNo());
                continue;
            }
            var validationResult = processMigrationService.createProcessInstanceMigrationBuilder()
                    .migrateToProcessDefinition(targetVersion.getFlowableProcessDefinitionId())
                    .validateMigration(processInstanceId);
            if (validationResult.hasErrors()) {
                errors.add("Process instance " + processInstanceId + ": " + String.join(", ", validationResult.getValidationMessages()));
            }
        }
        return errors;
    }

    private WorkflowDefinitionEntity definition(String workflowKey) {
        return definitionRepository.findByWorkflowKey(workflowKey)
                .orElseThrow(() -> new ApiException(ErrorCode.WORKFLOW_NOT_FOUND, HttpStatus.NOT_FOUND, "Workflow not found"));
    }

    private WorkflowDefinitionVersionEntity version(WorkflowDefinitionEntity definition, Integer versionNo) {
        return versionRepository.findByWorkflowDefinitionIdAndVersionNo(definition.getId(), versionNo)
                .orElseThrow(() -> new ApiException(ErrorCode.WORKFLOW_NOT_FOUND, HttpStatus.NOT_FOUND, "Workflow version not found"));
    }
}
