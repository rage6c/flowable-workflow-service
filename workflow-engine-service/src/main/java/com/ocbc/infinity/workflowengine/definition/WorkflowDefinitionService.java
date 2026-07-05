package com.ocbc.infinity.workflowengine.definition;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionRepository;
import org.flowable.engine.RepositoryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkflowDefinitionService {

    private final WorkflowDefinitionRepository definitionRepository;
    private final WorkflowDefinitionVersionRepository versionRepository;
    private final RepositoryService repositoryService;

    public WorkflowDefinitionService(
            WorkflowDefinitionRepository definitionRepository,
            WorkflowDefinitionVersionRepository versionRepository,
            RepositoryService repositoryService
    ) {
        this.definitionRepository = definitionRepository;
        this.versionRepository = versionRepository;
        this.repositoryService = repositoryService;
    }

    @Transactional(readOnly = true)
    public List<WorkflowDefinitionResponse> definitions() {
        return definitionRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public String bpmnXml(String workflowKey, int versionNo) {
        var definition = definitionRepository.findByWorkflowKey(workflowKey)
                .orElseThrow(() -> new ApiException(ErrorCode.WORKFLOW_NOT_FOUND, HttpStatus.NOT_FOUND, "Workflow not found"));
        var version = versionRepository.findByWorkflowDefinitionIdAndVersionNo(definition.getId(), versionNo)
                .orElseThrow(() -> new ApiException(ErrorCode.WORKFLOW_NOT_FOUND, HttpStatus.NOT_FOUND, "Workflow version not found"));
        try (var stream = repositoryService.getProcessModel(version.getFlowableProcessDefinitionId())) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, HttpStatus.INTERNAL_SERVER_ERROR, "Unable to read BPMN XML");
        }
    }

    private WorkflowDefinitionResponse toResponse(WorkflowDefinitionEntity entity) {
        return new WorkflowDefinitionResponse(
                entity.getWorkflowKey(),
                entity.getDisplayName(),
                entity.getDescription(),
                entity.getPrefix(),
                entity.getActiveVersionId(),
                entity.getStatus()
        );
    }
}
