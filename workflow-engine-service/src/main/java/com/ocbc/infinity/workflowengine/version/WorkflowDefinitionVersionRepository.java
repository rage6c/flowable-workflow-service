package com.ocbc.infinity.workflowengine.version;

import java.util.List;
import java.util.Optional;

import com.ocbc.infinity.workflowengine.common.WorkflowVersionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowDefinitionVersionRepository extends JpaRepository<WorkflowDefinitionVersionEntity, Long> {

    Optional<WorkflowDefinitionVersionEntity> findByWorkflowDefinitionIdAndVersionNo(
            Long workflowDefinitionId,
            Integer versionNo
    );

    Optional<WorkflowDefinitionVersionEntity> findByWorkflowDefinitionIdAndStatus(
            Long workflowDefinitionId,
            WorkflowVersionStatus status
    );

    List<WorkflowDefinitionVersionEntity> findByWorkflowDefinitionIdOrderByVersionNoDesc(Long workflowDefinitionId);

    Optional<WorkflowDefinitionVersionEntity> findTopByWorkflowDefinitionIdOrderByVersionNoDesc(Long workflowDefinitionId);
}
