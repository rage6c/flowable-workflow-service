package com.ocbc.infinity.workflowengine.deployment;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;

import com.ocbc.infinity.workflowengine.audit.AuditContext;
import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.common.WorkflowVersionStatus;
import com.ocbc.infinity.workflowengine.definition.WorkflowDefinitionEntity;
import com.ocbc.infinity.workflowengine.definition.WorkflowDefinitionRepository;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import com.ocbc.infinity.workflowengine.identity.JwtIdentityService;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionEntity;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionRepository;
import org.flowable.engine.RepositoryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class WorkflowDeploymentService {

    private final RepositoryService repositoryService;
    private final WorkflowDefinitionRepository definitionRepository;
    private final WorkflowDefinitionVersionRepository versionRepository;
    private final JwtIdentityService identityService;
    private final AuditService auditService;
    private final Clock clock;

    public WorkflowDeploymentService(
            RepositoryService repositoryService,
            WorkflowDefinitionRepository definitionRepository,
            WorkflowDefinitionVersionRepository versionRepository,
            JwtIdentityService identityService,
            AuditService auditService,
            Clock clock
    ) {
        this.repositoryService = repositoryService;
        this.definitionRepository = definitionRepository;
        this.versionRepository = versionRepository;
        this.identityService = identityService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public WorkflowDeploymentResponse deployNewWorkflow(MultipartFile bpmnFile, DeploymentMetadataRequest metadata) {
        if (definitionRepository.existsByWorkflowKey(metadata.workflowKey())) {
            throw new ApiException(
                    ErrorCode.TASK_ACTION_NOT_ALLOWED,
                    HttpStatus.CONFLICT,
                    "Workflow already exists: " + metadata.workflowKey()
            );
        }

        var user = identityService.currentUser();
        var now = Instant.now(clock);
        var definition = new WorkflowDefinitionEntity();
        definition.setWorkflowKey(metadata.workflowKey());
        definition.setDisplayName(metadata.displayName());
        definition.setDescription(metadata.description());
        definition.setPrefix(metadata.prefix());
        definition.setStatus("ACTIVE");
        definition.setCreatedBy(user.userId());
        definition.setCreatedOn(now);
        definition = definitionRepository.save(definition);

        var version = versionRepository.save(createFlowableVersion(definition, bpmnFile, metadata, 1, now, user.userId()));
        if (metadata.activate()) {
            version.setStatus(WorkflowVersionStatus.ACTIVE);
            version.setActivatedBy(user.userId());
            version.setActivatedOn(now);
            version = versionRepository.save(version);
            definition.setActiveVersionId(version.getId());
        }
        definitionRepository.save(definition);

        auditService.record(
                AuditEventType.DEPLOYMENT,
                AuditResult.SUCCESS,
                "Deployed workflow " + metadata.workflowKey(),
                AuditContext.workflow(metadata.workflowKey())
        );
        return toResponse(definition.getWorkflowKey(), version);
    }

    @Transactional
    public WorkflowDeploymentResponse deployNewVersion(String workflowKey, MultipartFile bpmnFile, DeploymentMetadataRequest metadata) {
        var definition = definitionRepository.findByWorkflowKey(workflowKey)
                .orElseThrow(() -> new ApiException(ErrorCode.WORKFLOW_NOT_FOUND, HttpStatus.NOT_FOUND, "Workflow not found"));
        var latest = versionRepository.findTopByWorkflowDefinitionIdOrderByVersionNoDesc(definition.getId())
                .map(WorkflowDefinitionVersionEntity::getVersionNo)
                .orElse(0);
        var user = identityService.currentUser();
        var version = createFlowableVersion(definition, bpmnFile, metadata, latest + 1, Instant.now(clock), user.userId());
        versionRepository.save(version);
        auditService.record(
                AuditEventType.VERSION,
                AuditResult.SUCCESS,
                "Deployed new version for " + workflowKey,
                new AuditContext(workflowKey, version.getVersionNo(), null, null, null, null, null)
        );
        return toResponse(workflowKey, version);
    }

    private WorkflowDefinitionVersionEntity createFlowableVersion(
            WorkflowDefinitionEntity definition,
            MultipartFile bpmnFile,
            DeploymentMetadataRequest metadata,
            int versionNo,
            Instant now,
            String userId
    ) {
        try {
            var bytes = bpmnFile.getBytes();
            var resourceName = bpmnFile.getOriginalFilename() == null ? definition.getWorkflowKey() + ".bpmn" : bpmnFile.getOriginalFilename();
            var deployment = repositoryService.createDeployment()
                    .name(definition.getWorkflowKey() + "-v" + versionNo)
                    .addBytes(resourceName, bytes)
                    .deploy();
            var processDefinition = repositoryService.createProcessDefinitionQuery()
                    .deploymentId(deployment.getId())
                    .singleResult();
            if (processDefinition == null) {
                throw new ApiException(ErrorCode.TASK_ACTION_NOT_ALLOWED, HttpStatus.UNPROCESSABLE_ENTITY, "No executable process found in BPMN");
            }

            var version = new WorkflowDefinitionVersionEntity();
            version.setWorkflowDefinitionId(definition.getId());
            version.setVersionNo(versionNo);
            version.setFlowableDeploymentId(deployment.getId());
            version.setFlowableProcessDefinitionId(processDefinition.getId());
            version.setProcessDefinitionKey(processDefinition.getKey());
            version.setBpmnResourceName(resourceName);
            version.setBpmnSha256(sha256(bytes));
            version.setStatus(WorkflowVersionStatus.INACTIVE);
            version.setMigrationPolicy(metadata.migrationPolicy());
            version.setCreatedBy(userId);
            version.setCreatedOn(now);
            return version;
        } catch (IOException exception) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, HttpStatus.BAD_REQUEST, "Unable to read BPMN upload");
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static WorkflowDeploymentResponse toResponse(String workflowKey, WorkflowDefinitionVersionEntity version) {
        return new WorkflowDeploymentResponse(
                workflowKey,
                version.getVersionNo(),
                version.getFlowableDeploymentId(),
                version.getFlowableProcessDefinitionId(),
                version.getStatus().name()
        );
    }
}
