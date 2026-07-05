package com.ocbc.infinity.workflowengine.version;

import java.time.Instant;

import com.ocbc.infinity.workflowengine.common.WorkflowVersionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "wf_definition_version")
public class WorkflowDefinitionVersionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "workflow_definition_id", nullable = false)
    private Long workflowDefinitionId;

    @Column(name = "version_no", nullable = false)
    private Integer versionNo;

    @Column(name = "flowable_deployment_id", nullable = false, length = 100)
    private String flowableDeploymentId;

    @Column(name = "flowable_process_definition_id", nullable = false, length = 100)
    private String flowableProcessDefinitionId;

    @Column(name = "process_definition_key", nullable = false, length = 100)
    private String processDefinitionKey;

    @Column(name = "bpmn_resource_name", nullable = false, length = 255)
    private String bpmnResourceName;

    @Column(name = "bpmn_sha256", nullable = false, length = 64)
    private String bpmnSha256;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 40)
    private WorkflowVersionStatus status;

    @Column(name = "migration_policy", length = 40)
    private String migrationPolicy;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;

    @Column(name = "activated_by", length = 100)
    private String activatedBy;

    @Column(name = "activated_on")
    private Instant activatedOn;

    public Long getId() {
        return id;
    }

    public Long getWorkflowDefinitionId() {
        return workflowDefinitionId;
    }

    public void setWorkflowDefinitionId(Long workflowDefinitionId) {
        this.workflowDefinitionId = workflowDefinitionId;
    }

    public Integer getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(Integer versionNo) {
        this.versionNo = versionNo;
    }

    public String getFlowableDeploymentId() {
        return flowableDeploymentId;
    }

    public void setFlowableDeploymentId(String flowableDeploymentId) {
        this.flowableDeploymentId = flowableDeploymentId;
    }

    public String getFlowableProcessDefinitionId() {
        return flowableProcessDefinitionId;
    }

    public void setFlowableProcessDefinitionId(String flowableProcessDefinitionId) {
        this.flowableProcessDefinitionId = flowableProcessDefinitionId;
    }

    public String getProcessDefinitionKey() {
        return processDefinitionKey;
    }

    public void setProcessDefinitionKey(String processDefinitionKey) {
        this.processDefinitionKey = processDefinitionKey;
    }

    public String getBpmnResourceName() {
        return bpmnResourceName;
    }

    public void setBpmnResourceName(String bpmnResourceName) {
        this.bpmnResourceName = bpmnResourceName;
    }

    public String getBpmnSha256() {
        return bpmnSha256;
    }

    public void setBpmnSha256(String bpmnSha256) {
        this.bpmnSha256 = bpmnSha256;
    }

    public WorkflowVersionStatus getStatus() {
        return status;
    }

    public void setStatus(WorkflowVersionStatus status) {
        this.status = status;
    }

    public String getMigrationPolicy() {
        return migrationPolicy;
    }

    public void setMigrationPolicy(String migrationPolicy) {
        this.migrationPolicy = migrationPolicy;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Instant getCreatedOn() {
        return createdOn;
    }

    public void setCreatedOn(Instant createdOn) {
        this.createdOn = createdOn;
    }

    public String getActivatedBy() {
        return activatedBy;
    }

    public void setActivatedBy(String activatedBy) {
        this.activatedBy = activatedBy;
    }

    public Instant getActivatedOn() {
        return activatedOn;
    }

    public void setActivatedOn(Instant activatedOn) {
        this.activatedOn = activatedOn;
    }
}
