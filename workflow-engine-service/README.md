# Workflow Engine Service

Spring Boot 4 + Flowable 8 orchestration service for workflow deployment, versioning, process/task
runtime APIs, callbacks, retries, audit, and generic user-task email notification.

Business rules stay outside this service. The engine calls the configured .NET business service for
start/action/service-task decisions.

## Stack

- JDK 21
- Spring Boot 4.1.0
- Flowable 8.0.0
- SQL Server
- Flyway
- JWT resource-server authentication with HMAC key metadata in SQL Server

## Build

```bash
mvn -DskipTests compile
```

## Run

Set the SQL Server and integration environment variables first:

```bash
export DB_URL='jdbc:sqlserver://localhost:1433;databaseName=workflow_engine;encrypt=true;trustServerCertificate=true'
export DB_USERNAME='sa'
export DB_PASSWORD='ChangeMe!'
export JWT_SHARED_SECRET='change-me-change-me-change-me-change-me'
export BUSINESS_SERVICE_BASE_URL='http://localhost:8090'
mvn spring-boot:run
```

Flowable auto-deployment from classpath BPMN resources is disabled. Deploy BPMN through the admin
deployment API so the custom workflow catalog and version tables remain authoritative.

## Key Endpoints

```text
POST /api/workflow-engine/admin/workflows
POST /api/workflow-engine/admin/workflows/{workflowKey}/versions
POST /api/workflow-engine/admin/workflows/{workflowKey}/versions/{versionNo}/activate
POST /api/workflow-engine/process-instances
GET  /api/workflow-engine/process-instances/{processInstanceId}
GET  /api/workflow-engine/tasks/my
POST /api/workflow-engine/tasks/{taskId}/claim
POST /api/workflow-engine/tasks/{taskId}/complete
POST /api/workflow-engine/callbacks
GET  /api/workflow-engine/workflows/{workflowKey}/versions/{versionNo}/bpmn
```

## Generic User-Task Notification

`GenericUserTaskNotificationListener` subscribes to Flowable task-created events for every deployed
workflow. It resolves assignees, candidate users, and candidate groups, queues notification after
transaction commit, sends via `MailNotificationClient`, and writes audit events.

Do not add per-task mail service tasks to BPMN for the standard notification path.
