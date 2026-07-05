package com.ocbc.infinity.workflowengine.callback;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "wf_callback_correlation")
public class CallbackCorrelationEntity {

    @Id
    @Column(name = "backend_correlation_id", length = 100)
    private String backendCorrelationId;

    @Column(name = "workflow_key", length = 100)
    private String workflowKey;

    @Column(name = "workflow_version")
    private Integer workflowVersion;

    @Column(name = "process_instance_id", length = 100)
    private String processInstanceId;

    @Column(name = "execution_id", length = 100)
    private String executionId;

    @Column(name = "activity_id", length = 100)
    private String activityId;

    @Column(name = "operation_name", length = 120)
    private String operation;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 40)
    private CallbackStatus status;

    @Column(name = "attempt_count")
    private int attemptCount;

    @Column(name = "last_error_code", length = 120)
    private String lastErrorCode;

    @Column(name = "last_error_message", columnDefinition = "nvarchar(1000)")
    private String lastErrorMessage;

    @Column(name = "request_payload_json", columnDefinition = "nvarchar(max)")
    private String requestPayloadJson;

    @Column(name = "response_payload_json", columnDefinition = "nvarchar(max)")
    private String responsePayloadJson;

    @Column(name = "created_on")
    private Instant createdOn;

    @Column(name = "updated_on")
    private Instant updatedOn;

    @Column(name = "expires_on")
    private Instant expiresOn;

    public String getBackendCorrelationId() {
        return backendCorrelationId;
    }

    public void setBackendCorrelationId(String backendCorrelationId) {
        this.backendCorrelationId = backendCorrelationId;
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

    public String getExecutionId() {
        return executionId;
    }

    public void setExecutionId(String executionId) {
        this.executionId = executionId;
    }

    public String getActivityId() {
        return activityId;
    }

    public void setActivityId(String activityId) {
        this.activityId = activityId;
    }

    public String getOperation() {
        return operation;
    }

    public void setOperation(String operation) {
        this.operation = operation;
    }

    public CallbackStatus getStatus() {
        return status;
    }

    public void setStatus(CallbackStatus status) {
        this.status = status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public void setAttemptCount(int attemptCount) {
        this.attemptCount = attemptCount;
    }

    public String getLastErrorCode() {
        return lastErrorCode;
    }

    public void setLastErrorCode(String lastErrorCode) {
        this.lastErrorCode = lastErrorCode;
    }

    public String getLastErrorMessage() {
        return lastErrorMessage;
    }

    public void setLastErrorMessage(String lastErrorMessage) {
        this.lastErrorMessage = lastErrorMessage;
    }

    public String getRequestPayloadJson() {
        return requestPayloadJson;
    }

    public void setRequestPayloadJson(String requestPayloadJson) {
        this.requestPayloadJson = requestPayloadJson;
    }

    public String getResponsePayloadJson() {
        return responsePayloadJson;
    }

    public void setResponsePayloadJson(String responsePayloadJson) {
        this.responsePayloadJson = responsePayloadJson;
    }

    public Instant getCreatedOn() {
        return createdOn;
    }

    public void setCreatedOn(Instant createdOn) {
        this.createdOn = createdOn;
    }

    public Instant getUpdatedOn() {
        return updatedOn;
    }

    public void setUpdatedOn(Instant updatedOn) {
        this.updatedOn = updatedOn;
    }

    public Instant getExpiresOn() {
        return expiresOn;
    }

    public void setExpiresOn(Instant expiresOn) {
        this.expiresOn = expiresOn;
    }
}
