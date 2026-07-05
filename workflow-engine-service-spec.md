# Flowable Workflow Engine Service Specification

## 1. Purpose

This document defines a Spring Boot based Flowable workflow engine service for orchestration only.
The service owns workflow deployment, versioning, process routing, task orchestration, callback
correlation, retries, task notification emails, audit, and diagram/status queries. It does not own
MSMod business rules.

The MSMod requirements in `workflow-requirements-msmod.md` are treated as the first workflow to
support:

- Workflow key: `MSMod`
- Workflow id: `206`
- Prefix: `MSD`
- Display name: `Microservice Modification`
- States: `Initiation`, `TAApproval`, `ITSOApproval`, `Closure`
- Actions: `Submit`, `Discard`, `TAApprove`, `TAReject`, `ITSOApprove`, `ITSOReject`,
  `Cancel`
- Save-Draft is a data-only operation (form persistence) handled entirely outside the
  workflow engine. The workflow engine is not involved when the user clicks Save-Draft.

All validation, assignment calculation, TA bypass detection, draft mutation, competing-draft
handling, business-specific notification decisions, transaction-to-master update, and
workflow-specific authorization rules are delegated to backend .NET REST services.

## 2. Target Stack

- JDK 21
- Spring Boot 4
- Flowable 8
- SQL Server
- JWT authentication
- HSMA/HMAC signing key metadata stored in SQL Server
- Authorization groups supplied in JWT claims
- External business services implemented in .NET

## 3. Service Boundary

### 3.1 In Scope

- Deploy BPMN definitions.
- Create immutable workflow versions.
- Activate, suspend, and roll back workflow versions.
- Start, cancel, query, and migrate process instances.
- Query, claim, and complete user tasks.
- Send notification emails when each user task is created or assigned.
- Execute service-task orchestration by calling .NET REST endpoints.
- Receive async callbacks from .NET services.
- Retry failed orchestration steps.
- Record audit trail for deployments, versions, tasks, processes, callbacks, and admin operations.
- Expose BPMN XML and current activity information for diagram rendering.

### 3.2 Out of Scope

- Business validation logic.
- Business data persistence outside orchestration metadata.
- Master or transaction microservice table updates.
- Business-specific email content/routing decisions beyond generic user-task notification delivery.
- Group membership lookup from database or LDAP.
- Reimplementing existing stored procedure behavior inside Java.

## 4. Package And Folder Structure

```text
workflow-engine-service/
`-- src/main/java/com/ocbc/infinity/workflowengine/
    |-- config/
    |-- security/
    |-- common/
    |-- exception/
    |-- definition/
    |-- deployment/
    |-- version/
    |-- process/
    |-- task/
    |-- variable/
    |-- identity/
    |-- delegate/
    |-- callback/
    |-- integration/
    |-- audit/
    `-- admin/
```

### 4.1 Module Responsibilities

| Package | Responsibility |
|---|---|
| `config` | Spring configuration, Flowable engine setup, SQL Server datasource, transaction manager, Jackson, async executor, OpenAPI, REST client configuration. |
| `security` | JWT filter, signing-key provider, principal model, method-security annotations, admin checks, task-action authorization helpers. |
| `common` | Shared DTOs, enums, pagination, response envelopes, correlation IDs, constants, clock abstraction. |
| `exception` | Domain exceptions, REST error mapping, Flowable error translation, callback validation failures. |
| `definition` | Workflow catalog, BPMN metadata, action metadata, state definitions, workflow key validation. |
| `deployment` | BPMN upload, BPMN validation, Flowable deployment, deployment audit, duplicate detection. |
| `version` | Active/inactive version policy, suspension, rollback, version metadata, migration compatibility checks. |
| `process` | Start, cancel, query, current state, status projection, process history. |
| `task` | My tasks, candidate tasks, claim, unclaim, complete action, user-task notification trigger, task history projection. |
| `variable` | Process/task variable read/write facade, safe variable filtering for UI/backend responses. |
| `identity` | User and group projection from JWT and request/form data; no persistent identity store. |
| `delegate` | Flowable JavaDelegate implementations and service-task orchestration adapters. |
| `callback` | Async callback endpoints, callback correlation, result handling, idempotency, callback audit. |
| `integration` | REST clients for .NET workflow business services, SMTP/mail gateway, and optional notification/business APIs. |
| `audit` | Append-only audit events, audit queries, audit writers used by all modules. |
| `admin` | Admin-only operations: retries, migration, version force actions, operational diagnostics. |

## 5. Core Design Principles

1. Flowable is the source of truth for process and task state.
2. The workflow catalog is the source of truth for active workflow version selection.
3. .NET services are the source of truth for business decisions.
4. JWT claims are the source of truth for current user identity and groups.
5. Workflow versions are immutable after deployment.
6. Updating a workflow creates a new version; old versions remain queryable.
7. Starting new instances is allowed only on the active, non-suspended version.
8. Running instances stay on their original version unless explicitly migrated.
9. Every external call is correlated, audited, and idempotency-aware.
10. Draft operations that do not route the ticket (Save-Draft) are handled entirely outside the
    workflow engine. The engine is only involved when the user takes a routing action.

## 6. Security Specification

### 6.1 Authentication

All public endpoints require JWT authentication unless explicitly marked internal health checks.

The service validates JWTs using an HSMA/HMAC signing key configured in SQL Server. The key provider
loads active key records at startup and refreshes them on a short cache interval.

Suggested table:

| Column | Description |
|---|---|
| `key_id` | Key identifier, matched against JWT `kid` when present. |
| `algorithm` | Expected algorithm, for example `HS256` or the bank-approved HSMA variant. |
| `secret_ciphertext` | Encrypted symmetric signing secret. |
| `active` | Whether this key can validate incoming JWTs. |
| `valid_from` | Start timestamp. |
| `valid_to` | Optional expiry timestamp. |
| `created_on` | Audit timestamp. |
| `rotated_on` | Last rotation timestamp. |

Implementation classes:

- `security/JwtAuthenticationFilter`
- `security/JwtKeyProvider`
- `security/JwtPrincipal`
- `security/SecurityConfig`

### 6.2 Required JWT Claims

| Claim | Required | Usage |
|---|---:|---|
| `sub` | Yes | Stable user id. |
| `preferred_username` | Yes | Display/login name. |
| `email` | No | Audit and notification payloads. |
| `name` | No | Human-readable display. |
| `groups` | Yes | Authorization and task candidate matching. |
| `roles` | No | Optional coarse role mapping. |
| `permissions` | No | Optional fine-grained permission mapping. |

The service must normalize group names case-sensitively or case-insensitively by configuration. The
chosen strategy must be consistent for task queries, task completion, and admin checks.

### 6.3 Authorization

Authorization is enforced in the Java service before calling Flowable APIs and again before calling
business action endpoints.

| Operation | Required Authorization |
|---|---|
| Deploy/update/activate/suspend/rollback/migrate | JWT group contains configured workflow admin group. |
| Start process | Authenticated user or backend client group. Workflow-specific start checks delegated to .NET. |
| Cancel process | Requestor, current eligible actor, admin group, or .NET-approved business decision. |
| Query process | Requestor, current/past participant, candidate approver group, backend client, or admin. |
| Query my tasks | Authenticated user; candidate tasks filtered by JWT groups. |
| Claim task | User belongs to candidate group or is direct candidate user. |
| Complete task | Claimed owner, direct assignee, eligible candidate if auto-claim is enabled, or admin override. |
| Retry service task | Admin group or system retry scheduler. |
| Callback | Authenticated via valid JWT token. Callback payload validated against correlation record. |

The Java service does not resolve group membership from database. It uses only JWT claims and
process variables supplied by the .NET business service.

## 7. Workflow Catalog And Version Model

### 7.1 Workflow Definition Metadata

Each workflow definition has a stable business key independent of Flowable deployment ids.

Suggested table: `wf_definition`

| Column | Description |
|---|---|
| `id` | Internal numeric or UUID id. |
| `workflow_key` | Stable key, for example `MSMod`. |
| `display_name` | User-facing workflow name. |
| `description` | Description. |
| `prefix` | Request prefix, for example `MSD`. |
| `active_version_id` | Current active version id. |
| `status` | `ACTIVE`, `INACTIVE`, `RETIRED`. |
| `created_by` | Creator user id. |
| `created_on` | Creation timestamp. |
| `updated_by` | Last updater user id. |
| `updated_on` | Last update timestamp. |

### 7.2 Workflow Version Metadata

Suggested table: `wf_definition_version`

| Column | Description |
|---|---|
| `id` | Internal version id. |
| `workflow_definition_id` | Parent workflow definition id. |
| `version_no` | Monotonic business version. |
| `flowable_deployment_id` | Flowable deployment id. |
| `flowable_process_definition_id` | Flowable process definition id. |
| `process_definition_key` | BPMN process key. |
| `bpmn_resource_name` | Uploaded BPMN filename. |
| `bpmn_sha256` | Content hash for deduplication and audit. |
| `status` | `DRAFT`, `ACTIVE`, `INACTIVE`, `SUSPENDED`, `RETIRED`. |
| `migration_policy` | `MANUAL_ONLY`, `AUTO_COMPATIBLE`, `BLOCKED`. |
| `created_by` | User id. |
| `created_on` | Timestamp. |
| `activated_by` | User id. |
| `activated_on` | Timestamp. |
| `suspended_by` | User id. |
| `suspended_on` | Timestamp. |

### 7.3 Version Rules

- A deployed BPMN file creates a new `wf_definition_version`.
- A version record is immutable except status, migration policy, and operational metadata.
- Only one version can be active per `workflow_key`.
- Activating one version automatically marks the previously active version as inactive.
- Suspending a version prevents new starts from that version.
- Suspending the active version also removes active status unless another version is activated in the same transaction.
- Rollback is implemented as activating a previous version.
- Flowable deployment artifacts are never overwritten.

## 8. Flowable Engine Conventions

### 8.1 Process Definition Keys

The BPMN process id should equal the workflow key where possible:

```xml
<process id="MSMod" name="Microservice Modification" isExecutable="true">
```

If multiple BPMN process ids exist in an upload, the deployment endpoint must reject the upload
unless the request explicitly names the process id to register.

### 8.2 Business Key

The process instance business key should be the external request number when already available.
For MSMod, use the request number with prefix `MSD` once the .NET service returns it.

If the request number is not available at start time, the service can start with a generated
correlation key and update a `requestNumber` process variable after the .NET start call returns.

### 8.3 Standard Process Variables

| Variable | Type | Description |
|---|---|---|
| `workflowKey` | String | Stable workflow key. |
| `workflowVersion` | Integer | Business version selected by catalog. |
| `requestId` | String/Long | Business request id. |
| `requestNumber` | String | User-facing request number. |
| `requestorUserId` | String | JWT subject for starter/requestor. |
| `requestorName` | String | Display name. |
| `formData` | JSON | Submitted form payload, filtered if exposed to UI. |
| `currentBusinessStatus` | String | Status returned by .NET business service. |
| `currentQueue` | String | Logical queue/state. |
| `candidateUsers` | JSON array | Direct candidates for the current task. |
| `candidateGroups` | JSON array | Candidate groups for the current task. |
| `taApprovers` | JSON array | TA candidate users/groups. |
| `itsoApprovers` | JSON array | ITSO candidate users/groups. |
| `actionCode` | String | Last action code. |
| `actionRemarks` | String | Last action remarks. |
| `bypassTAApproval` | Boolean | Decision returned by .NET for MSMod submit. |
| `backendCorrelationId` | String | Correlation id for async backend work. |
| `backendStatus` | String | `PENDING`, `SUCCESS`, `FAILED`, `TIMED_OUT`. |
| `lastBackendError` | String | Last backend error code/message. |

### 8.4 User Task Identity Links

Candidate users and groups are set from variables returned by the .NET assignment endpoint or action
evaluation endpoint. The Java service maps them into Flowable identity links.

Examples:

- TA approval: candidate groups from `taApproverGroups`; completion condition is any one approval.
- ITSO approval: candidate users/groups from `itsoApprovers`; completion rule is workflow metadata
  driven and can be all approvers for selected workflows.
- Admin override: configured admin group can complete or cancel through explicit admin endpoints.

## 9. MSMod Orchestration Model

### 9.1 BPMN States

| Logical State | Flowable Element | Notes |
|---|---|---|
| `Initiation` | User task | Requestor draft/submit/discard task. |
| `TAApproval` | User task | Candidate TA users/groups. Any one TA approval can move forward. |
| `ITSOApproval` | User task or multi-instance user task | Candidate ITSO users/groups. Supports all-approver policy if configured. |
| `Closure` | End event | Terminal state after approved/rejected/discarded/cancelled. |

### 9.2 MSMod Actions

| Current State | Action | Engine Behavior |
|---|---|---|
| `Initiation` | `Submit` | Call .NET action evaluation. Complete task only on success. Route to `TAApproval` or `ITSOApproval` based on returned `bypassTAApproval`. |
| `Initiation` | `Discard` | Call .NET action evaluation. On success complete to `Closure`. |
| `TAApproval` | `TAApprove` | Call .NET action evaluation. On success complete to `ITSOApproval`. |
| `TAApproval` | `TAReject` | Require remarks. Call .NET action evaluation. On success complete to `Closure`. |
| `TAApproval` | `Cancel` | Require remarks. Authorize requestor/admin locally, call .NET action evaluation, then complete to `Closure`. |
| `ITSOApproval` | `ITSOApprove` | Call .NET action evaluation. On final approval route to closure service task and end. |
| `ITSOApproval` | `ITSOReject` | Require remarks. Call .NET action evaluation. On success complete to `Closure`. |
| `ITSOApproval` | `Cancel` | Require remarks. Authorize requestor/admin locally, call .NET action evaluation, then complete to `Closure`. |

### 9.3 Delegated Business Logic For MSMod

The following MSMod behaviors from the source requirements must remain in .NET services:

- Mandatory field validation.
- Service name length and character validation.
- Deployment validation.
- Concurrent modification guard.
- Master-to-transaction draft copy.
- Existing draft updates.
- TA bypass detection.
- Auto-discard of competing drafts.
- Business status updates.
- Business-specific email or notification eligibility/content decisions.
- Transaction-to-master update after ITSO approval.
- Workflow-specific visibility masking.
- Workflow-specific cancel authorization beyond the local requestor/admin guard.

The Java service may store returned status and routing variables, but it must not duplicate these
business decisions.

### 9.4 Suggested BPMN Shape

```text
Start
  |
  v
ServiceTask: initializeRequest
  |
  v
UserTask: Initiation
  |
  +-- Submit --------> ServiceTask: evaluateAction --------> Gateway: bypassTA?
  |                                                        |-- true  -> ITSOApproval
  |                                                        |-- false -> TAApproval
  |
  +-- Discard -------> ServiceTask: evaluateAction --------> End: Closure

TAApproval
  |
  +-- TAApprove -----> ServiceTask: evaluateAction --------> ITSOApproval
  +-- TAReject ------> ServiceTask: evaluateAction --------> End: Closure
  +-- Cancel --------> ServiceTask: evaluateAction --------> End: Closure

ITSOApproval
  |
  +-- ITSOApprove ---> ServiceTask: evaluateAction --------> ServiceTask: finalizeBusinessUpdate
  |                                                        -> End: Closure
  +-- ITSOReject ----> ServiceTask: evaluateAction --------> End: Closure
  +-- Cancel --------> ServiceTask: evaluateAction --------> End: Closure
```

Save-Draft is a data-only operation (form persistence) that is handled outside the workflow
engine entirely — it is not a workflow action and does not involve Flowable. The workflow
engine is only invoked on `Submit`, which persists data AND routes the ticket.

## 10. .NET Integration Contract

### 10.1 Client Configuration

Package: `integration`

Suggested clients:

- `WorkflowBusinessClient`
- `WorkflowAssignmentClient`
- `WorkflowServiceTaskClient`
- `WorkflowNotificationClient`, optional if notifications are separate

Each outbound call includes:

- `X-Correlation-Id`
- `X-Workflow-Key`
- `X-Workflow-Version`
- `X-Process-Instance-Id`
- `X-Business-Key`, when available
- `X-Actor-User-Id`
- `Authorization`, either forwarded JWT or service-to-service token by policy

### 10.2 Start Evaluation

```http
POST /api/workflow-orchestration/start
```

Request:

```json
{
  "workflowKey": "MSMod",
  "workflowVersion": 3,
  "businessKey": null,
  "requestor": {
    "userId": "U12345",
    "name": "Jane Tan",
    "groups": ["START Microservice Requestor"]
  },
  "formData": {
    "Pmt_Id": "PMT001",
    "MicroserviceID": 123,
    "ServiceType": "api",
    "ServiceName": "customer-profile"
  }
}
```

Response:

```json
{
  "accepted": true,
  "requestId": "123456",
  "requestNumber": "MSD000123",
  "businessStatus": "Draft",
  "variables": {
    "requestId": "123456",
    "requestNumber": "MSD000123"
  },
  "candidateUsers": [],
  "candidateGroups": ["START Microservice Requestor"]
}
```

### 10.3 Action Evaluation

```http
POST /api/workflow-orchestration/actions/evaluate
```

Request:

```json
{
  "workflowKey": "MSMod",
  "workflowVersion": 3,
  "processInstanceId": "flowable-process-id",
  "taskId": "flowable-task-id",
  "currentState": "Initiation",
  "actionCode": "Submit",
  "remarks": null,
  "actor": {
    "userId": "U12345",
    "groups": ["START Microservice Requestor"]
  },
  "formData": {
    "Pmt_Id": "PMT001",
    "MicroserviceID": 123
  },
  "variables": {
    "requestId": "123456",
    "requestNumber": "MSD000123"
  }
}
```

Success response:

```json
{
  "decision": "SUCCESS",
  "businessStatus": "Pending IT System Owner Approval",
  "nextState": "ITSOApproval",
  "route": {
    "bypassTAApproval": true,
    "completeCurrentTask": true
  },
  "variables": {
    "bypassTAApproval": true,
    "currentQueue": "ITSOApproval"
  },
  "candidateUsers": [],
  "candidateGroups": ["ITSO-GROUP-001"],
  "auditMessage": "Auto approved by system on behalf of TA"
}
```

Failure response:

```json
{
  "decision": "FAILURE",
  "businessStatus": "Draft",
  "errorCode": "MSMOD_VALIDATION_FAILED",
  "message": "Service Type is mandatory for submission",
  "fieldErrors": [
    {
      "field": "ServiceType",
      "message": "Service Type is mandatory for submission"
    }
  ],
  "completeCurrentTask": false
}
```

The Java service only routes on `decision`, `nextState`, and explicit route flags. It should not
parse business messages to infer behavior.

### 10.4 Service Task Execution

```http
POST /api/workflow-orchestration/service-tasks/execute
```

Request:

```json
{
  "workflowKey": "MSMod",
  "workflowVersion": 3,
  "processInstanceId": "flowable-process-id",
  "businessKey": "MSD000123",
  "activityId": "finalizeBusinessUpdate",
  "operation": "MSMOD_FINALIZE_APPROVED_CHANGE",
  "variables": {
    "requestId": "123456",
    "requestNumber": "MSD000123"
  }
}
```

Synchronous success:

```json
{
  "mode": "SYNC",
  "status": "SUCCESS",
  "businessStatus": "Approved",
  "variables": {
    "currentBusinessStatus": "Approved"
  }
}
```

Async accepted:

```json
{
  "mode": "ASYNC",
  "status": "ACCEPTED",
  "backendCorrelationId": "cb-20260705-0001",
  "callbackTimeoutSeconds": 900
}
```

### 10.5 Async Callback From .NET

```http
POST /api/workflow-engine/callbacks
```

Request:

```json
{
  "backendCorrelationId": "cb-20260705-0001",
  "workflowKey": "MSMod",
  "processInstanceId": "flowable-process-id",
  "activityId": "finalizeBusinessUpdate",
  "status": "SUCCESS",
  "businessStatus": "Approved",
  "variables": {
    "currentBusinessStatus": "Approved"
  },
  "message": "Master record updated successfully"
}
```

Callback rules:

- Callback is idempotent by `backendCorrelationId`.
- Callback must be authenticated using a valid JWT token (same JWT validation as all other endpoints).
- Callback must match the expected process instance and waiting activity.
- `SUCCESS` resumes the process.
- `FAILURE` records failure and moves the orchestration item to retryable state if configured.
- Duplicate callbacks return the original processed result.

## 11. REST API Specification

All endpoints are under `/api/workflow-engine`.

### 11.1 Deploy New Workflow

```http
POST /api/workflow-engine/admin/workflows
Content-Type: multipart/form-data
```

Purpose: admin uploads a new BPMN file and deploys it as a new workflow definition.

Request parts:

- `bpmnFile`: BPMN 2.0 XML.
- `metadata`: JSON containing `workflowKey`, `displayName`, `description`, `prefix`,
  `migrationPolicy`.

Behavior:

1. Validate admin authorization.
2. Validate BPMN syntax and executable process.
3. Validate process id matches `workflowKey`, unless explicitly mapped.
4. Deploy to Flowable.
5. Create `wf_definition`.
6. Create `wf_definition_version` with version `1`.
7. Optionally activate the version if `activate=true`.
8. Write deployment audit.

### 11.2 Update Existing Workflow

```http
POST /api/workflow-engine/admin/workflows/{workflowKey}/versions
Content-Type: multipart/form-data
```

Purpose: admin uploads updated BPMN; system creates a new version and never overwrites old
versions.

Behavior:

1. Validate workflow exists.
2. Validate BPMN.
3. Compare content hash with previous versions.
4. Deploy as new Flowable deployment.
5. Create next `version_no`.
6. Mark new version `INACTIVE` unless `activate=true`.
7. Write version audit.

### 11.3 Activate Workflow Version

```http
POST /api/workflow-engine/admin/workflows/{workflowKey}/versions/{versionNo}/activate
```

Behavior:

1. Validate target version exists and is not suspended.
2. Mark current active version inactive.
3. Mark target version active.
4. Update catalog active pointer.
5. Write audit event.

New process instances use this version after the transaction commits.

### 11.4 Suspend Workflow Version

```http
POST /api/workflow-engine/admin/workflows/{workflowKey}/versions/{versionNo}/suspend
```

Behavior:

1. Validate admin authorization.
2. Set version status to `SUSPENDED`.
3. Call Flowable repository service to suspend process definition if policy requires.
4. Reject new starts for this version.
5. Running instances continue unless admin also suspends instances through a separate operation.

### 11.5 Rollback Workflow Version

```http
POST /api/workflow-engine/admin/workflows/{workflowKey}/versions/{versionNo}/rollback
```

Behavior:

1. Validate selected previous version is deployable and not suspended.
2. Activate the selected version.
3. Mark previously active version inactive.
4. Running instances remain on their current process definition.
5. Write audit with rollback reason.

Rollback is active-version switching, not BPMN deletion.

### 11.6 Start Process Instance

```http
POST /api/workflow-engine/process-instances
```

Request:

```json
{
  "workflowKey": "MSMod",
  "businessKey": null,
  "formData": {
    "Pmt_Id": "PMT001",
    "MicroserviceID": 123,
    "ServiceType": "api",
    "ServiceName": "customer-profile",
    "Description": "Modify existing microservice",
    "Ta": "U11111,U22222",
    "SelectedTools": "jira,bitbucket",
    "BitbucketProject": "BB001",
    "PriorityClass": "P2"
  }
}
```

Behavior:

1. Resolve active workflow version.
2. Reject if no active version or active version is suspended.
3. Call .NET start endpoint.
4. Start Flowable process instance using resolved process definition id.
5. Set standard process variables.
6. Create initiation task or proceed according to BPMN start flow.
7. Write process-start audit.

### 11.7 Cancel Process Instance

```http
POST /api/workflow-engine/process-instances/{processInstanceId}/cancel
```

Request:

```json
{
  "reason": "No longer required",
  "actionCode": "Cancel"
}
```

Behavior:

1. Load process and current state.
2. Validate local authorization.
3. Call .NET action evaluation with `Cancel`.
4. On success, complete or terminate according to BPMN state.
5. On failure, keep process in current state.
6. Write cancel audit.

### 11.8 Query Process Instance

```http
GET /api/workflow-engine/process-instances/{processInstanceId}
```

Response includes:

- Process instance id.
- Workflow key and version.
- Business key/request number.
- Current state/current activity id.
- Current task ids.
- Business status.
- Visible variables.
- Candidate users/groups for current tasks.
- History summary.
- Audit event references.

### 11.9 Query My Tasks

```http
GET /api/workflow-engine/tasks/my?workflowKey=MSMod&status=OPEN&page=0&size=20
```

Behavior:

1. Read user id and groups from JWT.
2. Query assigned tasks for user.
3. Query candidate tasks for JWT groups.
4. Apply workflow/action visibility masking using metadata and .NET result if required.
5. Return task cards with allowed actions.

### 11.10 Claim Task

```http
POST /api/workflow-engine/tasks/{taskId}/claim
```

Behavior:

1. Validate task is open.
2. Validate user is candidate user/group member through JWT claims.
3. Claim task in Flowable.
4. Write audit.

### 11.11 Complete Task

```http
POST /api/workflow-engine/tasks/{taskId}/complete
```

Request:

```json
{
  "actionCode": "TAApprove",
  "remarks": null,
  "formData": {
    "Description": "Updated description"
  }
}
```

Behavior:

1. Validate task exists and is active.
2. Validate action is allowed for current state.
3. Validate remarks when action metadata requires remarks.
4. Validate task ownership/candidate/admin authorization.
5. Call .NET action evaluation.
6. If .NET returns failure, keep task active and return validation errors.
7. If .NET returns success, set returned variables.
8. Complete task or keep task open based on `completeCurrentTask`.
9. Write task-action audit.

### 11.12 Multi-Approver Handling

Supported policies:

| Policy | Behavior |
|---|---|
| `ANY_ONE` | First eligible approver completes the task. Used for TA approval. |
| `ALL` | All required approvers must approve. Rejection by any approver can terminate or follow configured route. |
| `QUORUM` | Configurable minimum approvals. Optional future policy. |
| `ADMIN_OVERRIDE` | Admin group may complete approval through explicit override action. |

Implementation options:

- `ANY_ONE`: single user task with candidate users/groups.
- `ALL`: parallel multi-instance user task with completion condition based on required approval count.
- `ADMIN_OVERRIDE`: admin endpoint validates override reason, calls .NET, then completes/terminates
  process through Flowable APIs.

The .NET action evaluation response supplies approver lists and policy selection per workflow/state.

**MSMod ITSO Approval Requirement:** ITSO approval requires ALL selected ITSO approvers to
approve the ticket (the current DB-based workflow does not support this — it is a new capability
that Flowable must implement). The engine uses a parallel multi-instance user task with a
completion condition that requires all instances to complete. A rejection by any ITSO
approver follows the configured route (typically closure). The .NET action evaluation response
supplies the list of individual ITSO approvers as candidate users in `candidateUsers`.

### 11.13 Service Task Execution

Flowable service tasks are implemented as Java delegates in `delegate`.

Delegate behavior:

1. Build service-task request from process variables.
2. Call .NET service-task endpoint.
3. If response is synchronous success, store returned variables and continue.
4. If response is asynchronous accepted, store `backendCorrelationId` and wait at a receive task or message catch event.
5. If response is failure, throw BPMN error or incident exception according to retry policy.
6. Write service-task audit.

### 11.14 Async Callback Handling

```http
POST /api/workflow-engine/callbacks
```

Behavior:

1. Authenticate service caller using JWT token validation (same filter as public endpoints).
2. Validate callback schema.
3. Resolve correlation record by `backendCorrelationId`.
4. Reject mismatched workflow/process/activity.
5. If already processed, return stored result.
6. Store returned variables and status.
7. Correlate Flowable message or complete waiting receive task.
8. Write callback audit.

### 11.15 Retry Failed Service Task

```http
POST /api/workflow-engine/admin/service-tasks/{executionId}/retry
```

or:

```http
POST /api/workflow-engine/admin/jobs/{jobId}/retry
```

Behavior:

1. Validate admin authorization.
2. Load failed job or failed callback correlation.
3. Validate retry policy and max attempts.
4. Reset Flowable job retries or re-dispatch .NET operation.
5. Write retry audit.

System retry may run from the Flowable async executor or a Spring scheduled job, depending on the
failure type.

### 11.16 Audit Workflow Activity

```http
GET /api/workflow-engine/audit?workflowKey=MSMod&businessKey=MSD000123
```

Audit events are append-only and include:

- Deployment created.
- Version created.
- Version activated/suspended/rolled back.
- Process started/cancelled/completed.
- User task notification email queued/sent/failed.
- Task claimed/unclaimed/completed.
- Approval action performed.
- Service task dispatched.
- Callback received.
- Retry attempted.
- Migration planned/executed.
- Admin override performed.

### 11.17 View Workflow Diagram And Current Step

```http
GET /api/workflow-engine/process-instances/{processInstanceId}/diagram
GET /api/workflow-engine/workflows/{workflowKey}/versions/{versionNo}/bpmn
GET /api/workflow-engine/process-instances/{processInstanceId}/activities/current
```

The UI can render the BPMN XML and highlight active activity ids from Flowable runtime APIs.

Response for current activities:

```json
{
  "processInstanceId": "flowable-process-id",
  "currentActivities": [
    {
      "activityId": "ITSOApproval",
      "activityName": "IT System Owner Approval",
      "activityType": "userTask"
    }
  ],
  "completedActivities": ["StartEvent", "Initiation", "TAApproval"]
}
```

### 11.18 Migrate Running Instances

```http
POST /api/workflow-engine/admin/workflows/{workflowKey}/migrations
```

Request:

```json
{
  "fromVersion": 2,
  "toVersion": 3,
  "processInstanceIds": ["p1", "p2"],
  "reason": "Move safe instances to corrected ITSO approval path",
  "dryRun": true
}
```

Behavior:

1. Validate admin authorization.
2. Validate source and target versions.
3. Compare BPMN activity ids and migration policy.
4. Reject unsafe migrations unless explicit admin force is enabled.
5. For dry run, return migration plan and blockers.
6. For execution, call Flowable migration APIs.
7. Write migration audit.

Safe migration criteria:

- Current activity id exists in target BPMN or has explicit mapping.
- Required variables are compatible.
- Multi-instance scopes are compatible.
- No pending backend callback is waiting unless callback activity is mapped.
- Target version is not suspended.

### 11.19 Send User Task Notification Emails

The workflow engine service sends a notification email every time a user task becomes available.
This applies to all user tasks in MSMod and future workflows, including `Initiation`, `TAApproval`,
and `ITSOApproval`.

This is a generic engine-level process, not workflow-specific BPMN logic. BPMN files should not add
mail service tasks or repeated per-task notification listeners for the standard user-task email.
The service registers one global task-create listener or equivalent Flowable event subscriber that
applies to every user task in every deployed workflow.

Mandatory notification trigger:

1. A Flowable user task is created.
2. The generic notification listener receives the task-created event.
3. Candidate users/groups or assignee are resolved from task attributes and process variables.
4. A notification job is written after the Flowable transaction commits.
5. The notification job sends email through the configured mail gateway or notification API.
6. The send result is audited.

Notification recipients:

| Task Assignment Type | Recipient Rule |
|---|---|
| `flowable:assignee` | Send to the assignee user. |
| `flowable:candidateUsers` | Send to every candidate user. |
| `flowable:candidateGroups` | Send to configured group mailbox or expand the group through an external identity/notification service. |
| Mixed users and groups | De-duplicate recipients before sending. |

The engine must not infer all group members from JWT claims. JWT groups only prove the current
user's membership. For group notifications such as `TA Admin`, the service must use one of these
configured strategies:

- Static group mailbox mapping, for example `TA Admin -> ta-admin@bank.example`.
- External .NET identity/notification API to expand a group into users/email addresses.
- Notification API that accepts group ids and owns delivery.

Email payload:

| Field | Description |
|---|---|
| `workflowKey` | Workflow key, for example `MSMod`. |
| `workflowVersion` | Active version used by the instance. |
| `processInstanceId` | Flowable process instance id. |
| `taskId` | Flowable task id. |
| `taskName` | User task display name. |
| `businessKey` | Request number, for example `MSD000123`. |
| `businessStatus` | Business status returned by .NET. |
| `candidateUsers` | Candidate users snapshot. |
| `candidateGroups` | Candidate groups snapshot. |
| `taskUrl` | Deep link to UI task page. |
| `summary` | Sanitized business summary from .NET or workflow variables. |

The email body must use only whitelisted variables. Sensitive form data must not be included unless
explicitly whitelisted by workflow metadata.

Reliability rules:

- Notification sending is asynchronous and must not block Flowable task creation.
- Notification failures do not roll back the process or task transaction.
- Failed sends are retryable with bounded retry attempts.
- Duplicate sends are prevented by idempotency key:
  `processInstanceId + taskId + notificationType`.
- Every attempted send writes an audit event.

## 12. Audit Data Model

Suggested table: `wf_audit_event`

| Column | Description |
|---|---|
| `id` | Event id. |
| `event_type` | Deployment, version, process, task, notification, callback, retry, migration, admin. |
| `workflow_key` | Workflow key. |
| `workflow_version` | Business version. |
| `process_instance_id` | Flowable process instance id. |
| `task_id` | Flowable task id, if applicable. |
| `business_key` | Request number/business key. |
| `actor_user_id` | Acting user or `SYSTEM`. |
| `actor_groups` | JWT groups snapshot. |
| `action_code` | Workflow action code, if applicable. |
| `result` | `SUCCESS`, `FAILURE`, `REJECTED`, `RETRYING`. |
| `message` | Human-readable summary. |
| `payload_json` | Sanitized event payload. |
| `correlation_id` | Request/callback correlation id. |
| `created_on` | Event timestamp. |

Sensitive form fields must be redacted before audit persistence.

## 13. Callback Correlation Data Model

Suggested table: `wf_callback_correlation`

| Column | Description |
|---|---|
| `backend_correlation_id` | Unique callback id returned by .NET. |
| `workflow_key` | Workflow key. |
| `workflow_version` | Business version. |
| `process_instance_id` | Flowable process instance id. |
| `execution_id` | Flowable execution id waiting for callback. |
| `activity_id` | Waiting BPMN activity id. |
| `operation` | Backend operation name. |
| `status` | `PENDING`, `SUCCESS`, `FAILED`, `TIMED_OUT`. |
| `attempt_count` | Number of dispatch/retry attempts. |
| `last_error_code` | Last backend error code. |
| `last_error_message` | Last backend error message. |
| `request_payload_json` | Sanitized outbound payload. |
| `response_payload_json` | Sanitized callback payload. |
| `created_on` | Created timestamp. |
| `updated_on` | Updated timestamp. |
| `expires_on` | Callback timeout timestamp. |

## 14. Error Handling

### 14.1 REST Error Envelope

```json
{
  "timestamp": "2026-07-05T10:00:00Z",
  "correlationId": "req-123",
  "errorCode": "TASK_ACTION_NOT_ALLOWED",
  "message": "Action TAApprove is not allowed for state Initiation",
  "details": []
}
```

### 14.2 Error Categories

| Category | HTTP Status | Result |
|---|---:|---|
| Authentication failed | 401 | Request rejected. |
| Authorization failed | 403 | Request rejected. |
| Workflow/version not found | 404 | Request rejected. |
| Invalid action/state | 409 | Task/process unchanged. |
| Business validation failure from .NET | 422 | Task/process unchanged. |
| Backend dependency unavailable | 503 | Retry policy applies if operation is retryable. |
| Callback mismatch | 409 | Callback rejected and audited. |
| Migration unsafe | 409 | Migration not executed. |

## 15. MSMod Action Metadata

Suggested catalog entry:

| State | Action | Remarks Required | Completion |
|---|---|---:|---|
| `Initiation` | `Submit` | No | Complete task on .NET success. |
| `Initiation` | `Discard` | No | Complete to closure on .NET success. |
| `TAApproval` | `TAApprove` | No | Complete to ITSO approval on .NET success. |
| `TAApproval` | `TAReject` | Yes | Complete to closure on .NET success. |
| `TAApproval` | `Cancel` | Yes | Complete to closure on .NET success. |
| `ITSOApproval` | `ITSOApprove` | No | Complete/finalize on .NET success. |
| `ITSOApproval` | `ITSOReject` | Yes | Complete to closure on .NET success. |
| `ITSOApproval` | `Cancel` | Yes | Complete to closure on .NET success. |

No `SendForClarification` action is defined for MSMod.

## 16. Configuration

Example configuration keys:

```yaml
workflow-engine:
  security:
    jwt:
      issuer: "ocbc-infinity"
      audience: "workflow-engine-service"
      key-cache-seconds: 300
      groups-claim: "groups"
      admin-groups:
        - "START Microservice TA Admin"
        - "WORKFLOW_ENGINE_ADMIN"
  integration:
    business-service:
      base-url: "https://business-service.internal"
      connect-timeout-ms: 3000
      read-timeout-ms: 30000
      retry:
        max-attempts: 3
        backoff-ms: 1000
    mail:
      mode: "SMTP"
      from-address: "workflow-engine@bank.example"
      task-url-template: "https://start.example/tasks/{taskId}"
      group-mailboxes:
        "TA Admin": "ta-admin@bank.example"
      retry:
        max-attempts: 5
        backoff-ms: 30000
  flowable:
    async-executor-enabled: true
    history-level: full
  callbacks:
    default-timeout-seconds: 900
    max-retry-attempts: 5
```

## 17. Implementation Class Sketch

| Package | Key Classes |
|---|---|
| `definition` | `WorkflowDefinitionController`, `WorkflowDefinitionService`, `WorkflowCatalogRepository`, `ActionMetadataService` |
| `deployment` | `WorkflowDeploymentController`, `BpmnValidationService`, `FlowableDeploymentService` |
| `version` | `WorkflowVersionController`, `WorkflowVersionService`, `WorkflowActivationService`, `MigrationPolicyService` |
| `process` | `ProcessInstanceController`, `ProcessInstanceService`, `ProcessQueryService`, `ProcessCancelService` |
| `task` | `TaskController`, `TaskQueryService`, `TaskClaimService`, `TaskCompletionService`, `TaskAuthorizationService`, `GenericUserTaskNotificationListener` |
| `variable` | `WorkflowVariableService`, `VariableSanitizer` |
| `identity` | `JwtIdentityService`, `CandidateResolver` |
| `delegate` | `BusinessServiceTaskDelegate`, `AsyncBusinessServiceTaskDelegate`, `CallbackWaitDelegate` |
| `callback` | `CallbackController`, `CallbackCorrelationService`, `CallbackIdempotencyService` |
| `integration` | `WorkflowBusinessClient`, `MailNotificationClient`, `BusinessClientErrorMapper`, `OutboundCorrelationInterceptor` |
| `audit` | `AuditService`, `AuditRepository`, `AuditEventFactory` |
| `admin` | `AdminRetryController`, `AdminMigrationController`, `OperationalDiagnosticsController` |

## 18. Acceptance Criteria

The service is acceptable when:

1. An admin can deploy MSMod BPMN as version 1.
2. An admin can upload a changed MSMod BPMN as version 2 without overwriting version 1.
3. Only one MSMod version can be active at a time.
4. Suspended versions cannot start new process instances.
5. Rollback switches active version to a previous deployed version.
6. Starting MSMod calls .NET and creates a Flowable process instance with standard variables.
7. Completing `Submit` calls .NET and routes based on returned TA bypass decision.
8. Save-Draft (form persistence) is handled outside the workflow engine and does not involve Flowable.
9. Task queries use JWT user id and group claims.
10. Claim and complete enforce JWT-based authorization.
11. Multi-approver policy supports any-one TA and all-ITSO patterns.
12. Every created user task triggers the generic notification process, which queues and sends email to assignees, candidate users, or configured candidate group recipients.
13. Service tasks call .NET and support synchronous and asynchronous completion.
14. Async callbacks are authenticated, idempotent, and correlated to waiting executions.
15. Failed service tasks can be retried according to retry policy.
16. Deployment, version, process, task, notification, callback, retry, and migration activity is audited.
17. The UI can fetch BPMN XML and active activity ids to highlight the current step.
18. Running instances can be migrated only when compatibility checks pass.
19. No MSMod business validation or master-data mutation is implemented inside Java.
