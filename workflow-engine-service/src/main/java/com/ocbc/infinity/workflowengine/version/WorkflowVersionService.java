package com.ocbc.infinity.workflowengine.version;

import java.time.Clock;
import java.time.Instant;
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
import com.ocbc.infinity.workflowengine.identity.JwtIdentityService;
import org.flowable.engine.RepositoryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkflowVersionService {

    private final WorkflowDefinitionRepository definitionRepository;
    private final WorkflowDefinitionVersionRepository versionRepository;
    private final RepositoryService repositoryService;
    private final JwtIdentityService identityService;
    private final AuditService auditService;
    private final Clock clock;

    public WorkflowVersionService(
            WorkflowDefinitionRepository definitionRepository,
            WorkflowDefinitionVersionRepository versionRepository,
            RepositoryService repositoryService,
            JwtIdentityService identityService,
            AuditService auditService,
            Clock clock
    ) {
        this.definitionRepository = definitionRepository;
        this.versionRepository = versionRepository;
        this.repositoryService = repositoryService;
        this.identityService = identityService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public WorkflowDefinitionVersionEntity activeVersion(String workflowKey) {
        var definition = definition(workflowKey);
        if (definition.getActiveVersionId() == null) {
            throw new ApiException(ErrorCode.WORKFLOW_VERSION_NOT_ACTIVE, HttpStatus.CONFLICT, "No active workflow version");
        }
        return versionRepository.findById(definition.getActiveVersionId())
                .filter(version -> version.getStatus() == WorkflowVersionStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(ErrorCode.WORKFLOW_VERSION_NOT_ACTIVE, HttpStatus.CONFLICT, "No active workflow version"));
    }

    @Transactional(readOnly = true)
    public List<WorkflowVersionResponse> versions(String workflowKey) {
        var definition = definition(workflowKey);
        return versionRepository.findByWorkflowDefinitionIdOrderByVersionNoDesc(definition.getId()).stream()
                .map(version -> toResponse(workflowKey, version))
                .toList();
    }

    @Transactional
    public WorkflowVersionResponse activate(String workflowKey, int versionNo) {
        var definition = definition(workflowKey);
        var target = version(definition, versionNo);
        if (target.getStatus() == WorkflowVersionStatus.SUSPENDED) {
            throw new ApiException(ErrorCode.WORKFLOW_VERSION_NOT_ACTIVE, HttpStatus.CONFLICT, "Suspended version cannot be activated");
        }
        versionRepository.findByWorkflowDefinitionIdAndStatus(definition.getId(), WorkflowVersionStatus.ACTIVE)
                .ifPresent(active -> {
                    active.setStatus(WorkflowVersionStatus.INACTIVE);
                    versionRepository.save(active);
                });
        var user = identityService.currentUser();
        target.setStatus(WorkflowVersionStatus.ACTIVE);
        target.setActivatedBy(user.userId());
        target.setActivatedOn(Instant.now(clock));
        versionRepository.save(target);
        repositoryService.activateProcessDefinitionById(target.getFlowableProcessDefinitionId());
        definition.setActiveVersionId(target.getId());
        definitionRepository.save(definition);
        auditService.record(
                AuditEventType.VERSION,
                AuditResult.SUCCESS,
                "Activated " + workflowKey + " v" + versionNo,
                new AuditContext(workflowKey, versionNo, null, null, null, "Activate", null)
        );
        return toResponse(workflowKey, target);
    }

    @Transactional
    public WorkflowVersionResponse suspend(String workflowKey, int versionNo) {
        var definition = definition(workflowKey);
        var target = version(definition, versionNo);
        target.setStatus(WorkflowVersionStatus.SUSPENDED);
        versionRepository.save(target);
        repositoryService.suspendProcessDefinitionById(target.getFlowableProcessDefinitionId());
        if (target.getId().equals(definition.getActiveVersionId())) {
            definition.setActiveVersionId(null);
            definitionRepository.save(definition);
        }
        auditService.record(
                AuditEventType.VERSION,
                AuditResult.SUCCESS,
                "Suspended " + workflowKey + " v" + versionNo,
                new AuditContext(workflowKey, versionNo, null, null, null, "Suspend", null)
        );
        return toResponse(workflowKey, target);
    }

    @Transactional
    public WorkflowVersionResponse rollback(String workflowKey, int versionNo) {
        auditService.record(
                AuditEventType.VERSION,
                AuditResult.SUCCESS,
                "Rollback requested for " + workflowKey + " v" + versionNo,
                new AuditContext(workflowKey, versionNo, null, null, null, "Rollback", null)
        );
        return activate(workflowKey, versionNo);
    }

    private WorkflowDefinitionEntity definition(String workflowKey) {
        return definitionRepository.findByWorkflowKey(workflowKey)
                .orElseThrow(() -> new ApiException(ErrorCode.WORKFLOW_NOT_FOUND, HttpStatus.NOT_FOUND, "Workflow not found"));
    }

    private WorkflowDefinitionVersionEntity version(WorkflowDefinitionEntity definition, int versionNo) {
        return versionRepository.findByWorkflowDefinitionIdAndVersionNo(definition.getId(), versionNo)
                .orElseThrow(() -> new ApiException(ErrorCode.WORKFLOW_NOT_FOUND, HttpStatus.NOT_FOUND, "Workflow version not found"));
    }

    private static WorkflowVersionResponse toResponse(String workflowKey, WorkflowDefinitionVersionEntity version) {
        return new WorkflowVersionResponse(
                workflowKey,
                version.getVersionNo(),
                version.getStatus().name(),
                version.getFlowableProcessDefinitionId()
        );
    }
}
