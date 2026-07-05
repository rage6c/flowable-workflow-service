package com.ocbc.infinity.workflowengine.audit;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEventRepository extends JpaRepository<AuditEventEntity, Long> {

    List<AuditEventEntity> findTop100ByWorkflowKeyAndBusinessKeyOrderByCreatedOnDesc(
            String workflowKey,
            String businessKey
    );
}
