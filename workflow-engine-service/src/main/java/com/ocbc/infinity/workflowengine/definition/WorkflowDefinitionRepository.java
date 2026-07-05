package com.ocbc.infinity.workflowengine.definition;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowDefinitionRepository extends JpaRepository<WorkflowDefinitionEntity, Long> {

    Optional<WorkflowDefinitionEntity> findByWorkflowKey(String workflowKey);

    boolean existsByWorkflowKey(String workflowKey);
}
