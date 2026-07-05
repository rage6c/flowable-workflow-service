package com.ocbc.infinity.workflowengine.audit;

import java.time.Instant;

import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "wf_audit_event")
public class AuditEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 40)
    private AuditEventType eventType;

    @Column(name = "workflow_key", length = 100)
    private String workflowKey;

    @Column(name = "workflow_version")
    private Integer workflowVersion;

    @Column(name = "process_instance_id", length = 100)
    private String processInstanceId;

    @Column(name = "task_id", length = 100)
    private String taskId;

    @Column(name = "business_key", length = 100)
    private String businessKey;

    @Column(name = "actor_user_id", length = 100)
    private String actorUserId;

    @Column(name = "actor_groups", columnDefinition = "nvarchar(max)")
    private String actorGroups;

    @Column(name = "action_code", length = 80)
    private String actionCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false, length = 40)
    private AuditResult result;

    @Column(name = "message", columnDefinition = "nvarchar(1000)")
    private String message;

    @Column(name = "payload_json", columnDefinition = "nvarchar(max)")
    private String payloadJson;

    @Column(name = "correlation_id", length = 100)
    private String correlationId;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;

    public Long getId() {
        return id;
    }

    public AuditEventType getEventType() {
        return eventType;
    }

    public void setEventType(AuditEventType eventType) {
        this.eventType = eventType;
    }

    public String getWorkflowKey() {
        return workflowKey;
    }

    public void setWorkflowKey(String workflowKey) {
        this.workflowKey = workflowKey;
    }

    public Integer getWorkflowVersion() {
        return workflowVersion;
    }

    public void setWorkflowVersion(Integer workflowVersion) {
        this.workflowVersion = workflowVersion;
    }

    public String getProcessInstanceId() {
        return processInstanceId;
    }

    public void setProcessInstanceId(String processInstanceId) {
        this.processInstanceId = processInstanceId;
    }

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public String getBusinessKey() {
        return businessKey;
    }

    public void setBusinessKey(String businessKey) {
        this.businessKey = businessKey;
    }

    public String getActorUserId() {
        return actorUserId;
    }

    public void setActorUserId(String actorUserId) {
        this.actorUserId = actorUserId;
    }

    public String getActorGroups() {
        return actorGroups;
    }

    public void setActorGroups(String actorGroups) {
        this.actorGroups = actorGroups;
    }

    public String getActionCode() {
        return actionCode;
    }

    public void setActionCode(String actionCode) {
        this.actionCode = actionCode;
    }

    public AuditResult getResult() {
        return result;
    }

    public void setResult(AuditResult result) {
        this.result = result;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public void setPayloadJson(String payloadJson) {
        this.payloadJson = payloadJson;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public void setCorrelationId(String correlationId) {
        this.correlationId = correlationId;
    }

    public Instant getCreatedOn() {
        return createdOn;
    }

    public void setCreatedOn(Instant createdOn) {
        this.createdOn = createdOn;
    }
}
