CREATE TABLE wf_definition (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    workflow_key NVARCHAR(100) NOT NULL UNIQUE,
    display_name NVARCHAR(200) NOT NULL,
    description NVARCHAR(1000) NULL,
    prefix NVARCHAR(20) NULL,
    active_version_id BIGINT NULL,
    status NVARCHAR(40) NOT NULL,
    created_by NVARCHAR(100) NULL,
    created_on DATETIME2 NOT NULL,
    updated_by NVARCHAR(100) NULL,
    updated_on DATETIME2 NULL
);

CREATE TABLE wf_definition_version (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    workflow_definition_id BIGINT NOT NULL,
    version_no INT NOT NULL,
    flowable_deployment_id NVARCHAR(100) NOT NULL,
    flowable_process_definition_id NVARCHAR(100) NOT NULL,
    process_definition_key NVARCHAR(100) NOT NULL,
    bpmn_resource_name NVARCHAR(255) NOT NULL,
    bpmn_sha256 CHAR(64) NOT NULL,
    status NVARCHAR(40) NOT NULL,
    migration_policy NVARCHAR(40) NULL,
    created_by NVARCHAR(100) NULL,
    created_on DATETIME2 NOT NULL,
    activated_by NVARCHAR(100) NULL,
    activated_on DATETIME2 NULL,
    CONSTRAINT uq_wf_definition_version UNIQUE (workflow_definition_id, version_no),
    CONSTRAINT fk_wf_definition_version_definition FOREIGN KEY (workflow_definition_id) REFERENCES wf_definition(id)
);

ALTER TABLE wf_definition
ADD CONSTRAINT fk_wf_definition_active_version FOREIGN KEY (active_version_id) REFERENCES wf_definition_version(id);

CREATE TABLE wf_audit_event (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    event_type NVARCHAR(40) NOT NULL,
    workflow_key NVARCHAR(100) NULL,
    workflow_version INT NULL,
    process_instance_id NVARCHAR(100) NULL,
    task_id NVARCHAR(100) NULL,
    business_key NVARCHAR(100) NULL,
    actor_user_id NVARCHAR(100) NULL,
    actor_groups NVARCHAR(MAX) NULL,
    action_code NVARCHAR(80) NULL,
    result NVARCHAR(40) NOT NULL,
    message NVARCHAR(1000) NULL,
    payload_json NVARCHAR(MAX) NULL,
    correlation_id NVARCHAR(100) NULL,
    created_on DATETIME2 NOT NULL
);

CREATE TABLE wf_callback_correlation (
    backend_correlation_id NVARCHAR(100) PRIMARY KEY,
    workflow_key NVARCHAR(100) NULL,
    workflow_version INT NULL,
    process_instance_id NVARCHAR(100) NULL,
    execution_id NVARCHAR(100) NULL,
    activity_id NVARCHAR(100) NULL,
    operation_name NVARCHAR(120) NULL,
    status NVARCHAR(40) NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    last_error_code NVARCHAR(120) NULL,
    last_error_message NVARCHAR(1000) NULL,
    request_payload_json NVARCHAR(MAX) NULL,
    response_payload_json NVARCHAR(MAX) NULL,
    created_on DATETIME2 NULL,
    updated_on DATETIME2 NULL,
    expires_on DATETIME2 NULL
);

CREATE TABLE wf_jwt_signing_key (
    key_id NVARCHAR(100) PRIMARY KEY,
    algorithm NVARCHAR(40) NOT NULL,
    secret_ciphertext NVARCHAR(MAX) NOT NULL,
    active BIT NOT NULL,
    valid_from DATETIME2 NOT NULL,
    valid_to DATETIME2 NULL,
    created_on DATETIME2 NOT NULL,
    rotated_on DATETIME2 NULL
);
