package com.ocbc.infinity.workflowengine.audit;

import java.time.Clock;
import java.time.Instant;

import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditEventRepository repository;
    private final Clock clock;

    public AuditService(AuditEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditEventType type, AuditResult result, String message) {
        var event = new AuditEventEntity();
        event.setEventType(type);
        event.setResult(result);
        event.setMessage(message);
        event.setCreatedOn(Instant.now(clock));
        repository.save(event);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordTaskEvent(String workflowKey, String processInstanceId, String taskId, String message) {
        var event = new AuditEventEntity();
        event.setEventType(AuditEventType.TASK);
        event.setResult(AuditResult.SUCCESS);
        event.setWorkflowKey(workflowKey);
        event.setProcessInstanceId(processInstanceId);
        event.setTaskId(taskId);
        event.setMessage(message);
        event.setCreatedOn(Instant.now(clock));
        repository.save(event);
    }

    public java.util.List<AuditEventEntity> recentForBusinessKey(String workflowKey, String businessKey) {
        return repository.findTop100ByWorkflowKeyAndBusinessKeyOrderByCreatedOnDesc(workflowKey, businessKey);
    }
}
