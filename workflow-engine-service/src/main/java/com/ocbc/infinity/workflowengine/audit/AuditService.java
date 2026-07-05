package com.ocbc.infinity.workflowengine.audit;

import java.time.Clock;
import java.time.Instant;

import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.config.RestClientConfig;
import org.slf4j.MDC;
import org.springframework.security.core.context.SecurityContextHolder;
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
        record(type, result, message, AuditContext.empty());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditEventType type, AuditResult result, String message, AuditContext context) {
        var event = new AuditEventEntity();
        event.setEventType(type);
        event.setResult(result);
        event.setMessage(message);
        applyContext(event, context);
        applyActor(event);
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
        applyActor(event);
        event.setCreatedOn(Instant.now(clock));
        repository.save(event);
    }

    public java.util.List<AuditEventEntity> recentForBusinessKey(String workflowKey, String businessKey) {
        return repository.findTop100ByWorkflowKeyAndBusinessKeyOrderByCreatedOnDesc(workflowKey, businessKey);
    }

    private static void applyContext(AuditEventEntity event, AuditContext context) {
        if (context == null) {
            context = AuditContext.empty();
        }
        event.setWorkflowKey(context.workflowKey());
        event.setWorkflowVersion(context.workflowVersion());
        event.setProcessInstanceId(context.processInstanceId());
        event.setTaskId(context.taskId());
        event.setBusinessKey(context.businessKey());
        event.setActionCode(context.actionCode());
        event.setCorrelationId(firstNonBlank(context.correlationId(), MDC.get(RestClientConfig.CORRELATION_ID_MDC_KEY)));
    }

    private static void applyActor(AuditEventEntity event) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return;
        }
        event.setActorUserId(authentication.getName());
        var groups = authentication.getAuthorities().stream()
                .map(Object::toString)
                .toList();
        if (!groups.isEmpty()) {
            event.setActorGroups(String.join(",", groups));
        }
    }

    private static String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }
}
