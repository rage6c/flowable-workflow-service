package com.ocbc.infinity.workflowengine.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.WorkflowVersionStatus;
import com.ocbc.infinity.workflowengine.definition.WorkflowDefinitionEntity;
import com.ocbc.infinity.workflowengine.definition.WorkflowDefinitionRepository;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionEntity;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionRepository;
import org.flowable.engine.ManagementService;
import org.flowable.engine.ProcessMigrationService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.migration.ProcessInstanceMigrationBuilder;
import org.flowable.engine.migration.ProcessInstanceMigrationValidationResult;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.job.api.DeadLetterJobQuery;
import org.flowable.job.api.Job;
import org.flowable.job.api.JobQuery;
import org.flowable.job.api.SuspendedJobQuery;
import org.flowable.job.api.TimerJobQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AdminOperationServiceTest {

    @Mock
    ManagementService managementService;

    @Mock
    ProcessMigrationService processMigrationService;

    @Mock
    RuntimeService runtimeService;

    @Mock
    WorkflowDefinitionRepository definitionRepository;

    @Mock
    WorkflowDefinitionVersionRepository versionRepository;

    @Mock
    AuditService auditService;

    AdminOperationService service;

    @BeforeEach
    void setUp() {
        service = new AdminOperationService(
                managementService,
                processMigrationService,
                runtimeService,
                definitionRepository,
                versionRepository,
                auditService
        );
    }

    @Test
    void retryExecutesExecutableJob() {
        var job = job("job-1");
        var jobQuery = mock(JobQuery.class);
        when(managementService.createJobQuery()).thenReturn(jobQuery);
        when(jobQuery.jobId("job-1")).thenReturn(jobQuery);
        when(jobQuery.singleResult()).thenReturn(job);

        var result = service.retryJob("job-1", new RetryRequest("try again"));

        assertThat(result).contains("Retried executable job");
        verify(managementService).executeJob("job-1");
    }

    @Test
    void retryMovesDeadLetterJobBackToExecutable() {
        var executableQuery = mock(JobQuery.class);
        var deadLetterQuery = mock(DeadLetterJobQuery.class);
        var deadLetterJob = mock(Job.class);
        var movedJob = job("job-2-exec");
        when(managementService.createJobQuery()).thenReturn(executableQuery);
        when(executableQuery.jobId("job-2")).thenReturn(executableQuery);
        when(executableQuery.singleResult()).thenReturn(null);
        when(managementService.createDeadLetterJobQuery()).thenReturn(deadLetterQuery);
        when(deadLetterQuery.jobId("job-2")).thenReturn(deadLetterQuery);
        when(deadLetterQuery.singleResult()).thenReturn(deadLetterJob);
        when(managementService.moveDeadLetterJobToExecutableJob("job-2", 1)).thenReturn(movedJob);

        var result = service.retryJob("job-2", new RetryRequest("try again"));

        assertThat(result).contains("dead-letter");
        verify(managementService).executeJob("job-2-exec");
    }

    @Test
    void retryRejectsMissingJob() {
        var jobQuery = emptyJobQuery();
        var deadLetterQuery = emptyDeadLetterQuery();
        var timerQuery = emptyTimerQuery();
        var suspendedQuery = emptySuspendedQuery();
        when(managementService.createJobQuery()).thenReturn(jobQuery);
        when(managementService.createDeadLetterJobQuery()).thenReturn(deadLetterQuery);
        when(managementService.createTimerJobQuery()).thenReturn(timerQuery);
        when(managementService.createSuspendedJobQuery()).thenReturn(suspendedQuery);

        assertThatThrownBy(() -> service.retryJob("missing", new RetryRequest("try again")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not found");
    }

    @Test
    void migrateDryRunValidatesSelectedInstances() {
        var definition = definition("MSMod");
        var source = version(1, "source-definition", WorkflowVersionStatus.ACTIVE);
        var target = version(2, "target-definition", WorkflowVersionStatus.ACTIVE);
        var processInstance = mock(ProcessInstance.class);
        when(processInstance.getProcessDefinitionId()).thenReturn("source-definition");
        var processInstanceQuery = mock(org.flowable.engine.runtime.ProcessInstanceQuery.class);
        when(runtimeService.createProcessInstanceQuery()).thenReturn(processInstanceQuery);
        when(processInstanceQuery.processInstanceId("proc-1")).thenReturn(processInstanceQuery);
        when(processInstanceQuery.singleResult()).thenReturn(processInstance);
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(null, 1)).thenReturn(Optional.of(source));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(null, 2)).thenReturn(Optional.of(target));
        var migrationBuilder = mock(ProcessInstanceMigrationBuilder.class);
        when(processMigrationService.createProcessInstanceMigrationBuilder()).thenReturn(migrationBuilder);
        when(migrationBuilder.migrateToProcessDefinition("target-definition")).thenReturn(migrationBuilder);
        when(migrationBuilder.validateMigration("proc-1")).thenReturn(new ProcessInstanceMigrationValidationResult());

        var result = service.migrate("MSMod", new MigrationRequest(1, 2, List.of("proc-1"), "safe", true));

        assertThat(result).contains("dry run passed");
    }

    @Test
    void migrateRejectsUnsafeValidationResult() {
        var definition = definition("MSMod");
        var source = version(1, "source-definition", WorkflowVersionStatus.ACTIVE);
        var target = version(2, "target-definition", WorkflowVersionStatus.ACTIVE);
        var processInstance = mock(ProcessInstance.class);
        when(processInstance.getProcessDefinitionId()).thenReturn("source-definition");
        var processInstanceQuery = mock(org.flowable.engine.runtime.ProcessInstanceQuery.class);
        when(runtimeService.createProcessInstanceQuery()).thenReturn(processInstanceQuery);
        when(processInstanceQuery.processInstanceId("proc-1")).thenReturn(processInstanceQuery);
        when(processInstanceQuery.singleResult()).thenReturn(processInstance);
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(null, 1)).thenReturn(Optional.of(source));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(null, 2)).thenReturn(Optional.of(target));
        var validationResult = new ProcessInstanceMigrationValidationResult().addValidationMessage("activity missing");
        var migrationBuilder = mock(ProcessInstanceMigrationBuilder.class);
        when(processMigrationService.createProcessInstanceMigrationBuilder()).thenReturn(migrationBuilder);
        when(migrationBuilder.migrateToProcessDefinition("target-definition")).thenReturn(migrationBuilder);
        when(migrationBuilder.validateMigration("proc-1")).thenReturn(validationResult);

        assertThatThrownBy(() -> service.migrate("MSMod", new MigrationRequest(1, 2, List.of("proc-1"), "unsafe", true)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("activity missing");
    }

    @Test
    void migrateExecutesSelectedInstancesAfterValidation() {
        var definition = definition("MSMod");
        var source = version(1, "source-definition", WorkflowVersionStatus.ACTIVE);
        var target = version(2, "target-definition", WorkflowVersionStatus.ACTIVE);
        var processInstance = mock(ProcessInstance.class);
        when(processInstance.getProcessDefinitionId()).thenReturn("source-definition");
        var processInstanceQuery = mock(org.flowable.engine.runtime.ProcessInstanceQuery.class);
        when(runtimeService.createProcessInstanceQuery()).thenReturn(processInstanceQuery);
        when(processInstanceQuery.processInstanceId("proc-1")).thenReturn(processInstanceQuery);
        when(processInstanceQuery.singleResult()).thenReturn(processInstance);
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(null, 1)).thenReturn(Optional.of(source));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(null, 2)).thenReturn(Optional.of(target));
        var validationBuilder = mock(ProcessInstanceMigrationBuilder.class);
        var executionBuilder = mock(ProcessInstanceMigrationBuilder.class);
        when(processMigrationService.createProcessInstanceMigrationBuilder()).thenReturn(validationBuilder, executionBuilder);
        when(validationBuilder.migrateToProcessDefinition("target-definition")).thenReturn(validationBuilder);
        when(validationBuilder.validateMigration("proc-1")).thenReturn(new ProcessInstanceMigrationValidationResult());
        when(executionBuilder.migrateToProcessDefinition("target-definition")).thenReturn(executionBuilder);

        var result = service.migrate("MSMod", new MigrationRequest(1, 2, List.of("proc-1"), "go", false));

        assertThat(result).contains("Migrated 1");
        verify(executionBuilder).migrate("proc-1");
    }

    private static Job job(String id) {
        var job = mock(Job.class);
        when(job.getId()).thenReturn(id);
        return job;
    }

    private static JobQuery emptyJobQuery() {
        var query = mock(JobQuery.class);
        when(query.jobId("missing")).thenReturn(query);
        when(query.singleResult()).thenReturn(null);
        return query;
    }

    private static DeadLetterJobQuery emptyDeadLetterQuery() {
        var query = mock(DeadLetterJobQuery.class);
        when(query.jobId("missing")).thenReturn(query);
        when(query.singleResult()).thenReturn(null);
        return query;
    }

    private static TimerJobQuery emptyTimerQuery() {
        var query = mock(TimerJobQuery.class);
        when(query.jobId("missing")).thenReturn(query);
        when(query.singleResult()).thenReturn(null);
        return query;
    }

    private static SuspendedJobQuery emptySuspendedQuery() {
        var query = mock(SuspendedJobQuery.class);
        when(query.jobId("missing")).thenReturn(query);
        when(query.singleResult()).thenReturn(null);
        return query;
    }

    private static WorkflowDefinitionEntity definition(String workflowKey) {
        var definition = new WorkflowDefinitionEntity();
        definition.setWorkflowKey(workflowKey);
        definition.setDisplayName(workflowKey);
        definition.setStatus("ACTIVE");
        definition.setCreatedOn(Instant.parse("2026-07-05T00:00:00Z"));
        return definition;
    }

    private static WorkflowDefinitionVersionEntity version(
            int versionNo,
            String processDefinitionId,
            WorkflowVersionStatus status
    ) {
        var version = new WorkflowDefinitionVersionEntity();
        version.setVersionNo(versionNo);
        version.setFlowableProcessDefinitionId(processDefinitionId);
        version.setStatus(status);
        version.setFlowableDeploymentId("deployment-" + versionNo);
        version.setProcessDefinitionKey("MSMod");
        version.setBpmnResourceName("MSMod.bpmn");
        version.setBpmnSha256("0".repeat(64));
        version.setCreatedOn(Instant.parse("2026-07-05T00:00:00Z"));
        return version;
    }
}
