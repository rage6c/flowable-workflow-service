# Workflow Requirements — MSMod (Microservice Modification)

 

## 1. Overview

- **WorkflowCode:** `MSMod`  ·  **WFL_ID:** 206  ·  **Prefix:** `MSD`
- **DisplayName:** Microservice Modification  ·  **Description:** Microservice modification workflow
- **Purpose:** Modify an **existing** microservice (from the master catalogue) through the same
  two-stage approval, then apply the update to the master record on closure.
- **State_Management_SP:** `ITSM.dbo.usp_MicroserviceModification_Workflow`
- **AssigneeCalcSP:** `ITSM.dbo.usp_CaclAsigneeMicroserviceModification`
- **Business handler:** `ITSM.dbo.usp_EATool_Handle_Microservice_Modification`
- **UI:** `/START/microservice-modification?requestId={{RequestID}}&mode=TU` (custom frontend).
- **DefaultViewAccessStaticType:** empty (no static-data access).

## 2. States (queues)

Identical to MicroserviceRequest: Initiation (initial) → TAApproval → ITSOApproval → Closure(final). All approval queues; assignees computed by the AssigneeCalcSP.

 

## 3. Actions

| Action_Code | UI Text | Remarks required | Notes |
|---|---|---|---|
| Submit | Submit | no | Initiation → TAApproval |
| Save | Save As Draft | no | stays in Initiation |
| Discard | Discard | no | Initiation → Closure |
| TAApprove | TA Approve | no | TAApproval → ITSOApproval |
| TAReject | TA Reject | yes | TAApproval → Closure |
| ITSOApprove | IT System Owner Approve | no | ITSOApproval → Closure |
| ITSOReject | IT System Owner Reject | yes | ITSOApproval → Closure |
| Cancel | Cancel Request | yes | approval queues → Closure |

*(No `SendForClarification` action — the only structural difference from MicroserviceRequest.)*

 

## 4. Transition matrix (active)

| From | Action | Success | Failure (=stay) |
|---|---|---|---|
| Initiation | Submit | TAApproval (or ITSOApproval if bypass) | Initiation |
| Initiation | Save | Initiation | Initiation |
| Initiation | Discard | Closure | Initiation |
| TAApproval | TAApprove | ITSOApproval | TAApproval |
| TAApproval | TAReject | Closure | TAApproval |
| TAApproval | Cancel | Closure | TAApproval |
| ITSOApproval | ITSOApprove | Closure | ITSOApproval |
| ITSOApproval | ITSOReject | Closure | ITSOApproval |
| ITSOApproval | Cancel | Closure | ITSOApproval |
 

> **Note on `Submit` Success queue:** the metadata maps `Submit -> TAApproval`, but when the
> handler detects only "minor" changes it sets `@IsBypassTAApproval=1` and the engine then
> auto-performs a `TAApprove` transition (`@UserID='SYSTEM'`) so the token lands directly in
> **ITSOApproval**. The effective Success queue is therefore conditional. See 4a.

 

### 4a. Detailed business & validation logic per transition

 

Source of truth: `ITSM.dbo.usp_MicroserviceModification_Workflow` (State_Management_SP, dispatcher) → `ITSM.dbo.usp_EATool_Handle_Microservice_Modification` (business handler). SP
bodies captured under `sql/sp_usp_*.sql`. The handler branches on `@ActionMode`; the **queue
transition itself is performed by the generic engine** (`usp_WorkflowTokenMovement[_WithActionRemark]`)
after the handler returns `Success`.

 

**No cross-workflow guard** in this SP (the MSD-prefix guard lives in the MicroserviceRequest SP
only). The dispatcher delegates straight to the handler once `@workflowCode = 'MSMod'`.
 

**Shared validation block (runs for `Submit` and `TAApprove` only).** Any `RAISERROR` below
yields `Failure` (token stays in source queue, no token movement, no email, no promotion). Note
this is a **subset** of MicroserviceRequest's checks — there is no duplicate-service-name check
(the service already exists in master) and no service-name-prefix-by-type check (the name is
fixed from master):

 

| # | Validation | Failure message |
|---|---|---|
| V1 | `Service_Type` not empty | `Service Type is mandatory for submission` |
| V2 | `Service_Name` not empty | `Service Name is mandatory for submission` |
| V3 | `LEN(Service_Name) <= 63` | `Service Name length cannot be longer than 63 characters` |
| V4 | `Service_Name` matches `[a-z0-9-]` only (`Latin1_General_BIN`, case-sensitive) | `Service Name contains invalid characters. Only small alphanumeric characters and hyphens are allowed.` |
| V5 | `Description` not empty | `Description is mandatory for submission` |
| V6 | `TA` not empty | `TA is mandatory for submission` |
| V7 | `TA` (CSV) does not contain the requestor | `TA cannot include the requestor/reporter` |
| V8 | `Bitbucket_Project` not empty | `Bitbucket Project is mandatory for submission` |
| V9 | `Priority_Class` not empty | `Priority Class is mandatory for submission` |
| V10 | >= 1 deployment row in `EA_tbl_T_Microservice_Deployment` | `At least one deployment record is mandatory for submission` |
| V11 | Every deployment name length <= 63 | `Deployment name length cannot be longer than 63 characters` |
 

#### Initiation — `Save` -> Initiation / Initiation

Handler branch `@ActionMode = 'Save'`.
- **New draft** (`@RequestId` NULL/empty):
  1. **Concurrent-modification guard:** looks for any other in-progress modification request for
     the same `@MicroserviceId` (joins `EA_tbl_M_Microservice` + `EA_tbl_T_Microservice` on
     `service_name` + `Workflow_Token` + `Workflow_Queue_Defination` where `Queue_Code` NOT IN
     `('Closure','Initiation')`). If found → `Failure` with the existing req#, creator and
     assignee names (`fn_GetUserNamesStr`).

  2. `INFSMT.dbo.usp_CreateTicketForWorkflow` -> `@RequestNumber`.
  3. **Master -> Transaction copy** (snapshot the existing master into the draft):
     - INSERT `EA_tbl_T_Microservice` FROM `EA_tbl_M_Microservice WHERE microservice_id=@MicroserviceId`,
       `request_status='Draft'`, `pmt_id` carried over. Validates `@@ROWCOUNT > 0` (else
       `Failure — "Failed to create microservice record - microservice not found"`). Retrieves
       `@NewMicroserviceId`.
     - INSERT `EA_tbl_T_Microservice_Deployment` FROM `EA_tbl_M_Microservice_Deployment`
       (carries `m_deployment_id` for traceability; `@@ROWCOUNT = 0` only PRINTs, not a failure).
     - INSERT `EA_tbl_T_Microservice_Deployment_System_Mapping` (joined via `m_deployment_id`).
     - INSERT `EA_tbl_T_Microservice_Linked_Jira` (DISTINCT by `jira_key,jira_type`) via
       `OUTPUT` into a table var, then INSERT `EA_tbl_T_Microservice_Linked_Jira_Ref`.
  4. Response `'Request saved as draft successfully.'`
- **Existing draft** (`@RequestId` provided):
  - **Concurrent-modification guard:** checks no other modification request exists for the same
    `pmt_id` (excludes self). If found → `Failure — "A modification request already exists for
    this microservice: <name>"`.
  - UPDATE `EA_tbl_T_Microservice` SET description/ta/selected_tools/bitbucket_project/priority_class
    + modified_by/on. **Does NOT update `service_type` or `service_name`** (fixed from master).
- **Post-success:** no token movement (Save excluded); `usp_EA_Modify_Microservice_Email` still
  invoked. No T->M update.
 

#### Initiation — `Submit` -> TAApproval (or ITSOApproval if bypass) / Initiation

Handler branch `@ActionMode IN ('Submit','TAApprove')` -> runs **V1-V11**.
- **Bypass-TA-Approval detection (`Submit` only):** computes `@OnlyMinorChanges` bit by
  comparing the transaction copy against master:
  
  - `ta` changed; **or**
  - any new deployment (`m_deployment_id IS NULL`); **or**
  - any deployment field changed: `namespace_name`, `deployment_name`, `deployment_status`,
    `ms_owner`, `openshift_cluster`, `country`, `oc_platform_version`
    (`service_mesh_onboarding` is **intentionally excluded** — i.e. toggling it is "minor"); **or**
  - any deployment deleted (in M but not in T); **or**
  - any deployment-system mapping added or removed for existing deployments.
  - `bitbucket_project` and `priority_class` changes are **intentionally excluded** (minor).
  - If `@OnlyMinorChanges=1 AND @ActionMode='Submit'`: `request_status='Pending IT System Owner
    Approval'`, `@IsBypassTAApproval=1`.
  - Else (Submit): `request_status='Pending TA Approval'`.

- UPDATE `EA_tbl_T_Microservice` SET `request_status` + form fields (incl. service_type/name)
  + modified_by/on.

- **Auto-discard of competing drafts:** cursor over all OTHER requests in `Initiation` queue for
  the same `pmt_id`; for each, calls `usp_WorkflowTokenMovement_WithActionRemark(ActionCode='Discard',
  UserID='SYSTEM', remark='<our#> submitted to TA Approval, discard all the other requests')` and
  UPDATEs their `request_status='Discard'`, `modified_by='SYSTEM'`. (Remark text says "TA
  Approval" even when bypassing TA — minor inconsistency, flagged in §10.)

- **Post-success:** token movement (`Submit`) + email. **If `@IsBypassTAApproval=1`:** the
  handler then **also** calls `usp_WorkflowTokenMovement_WithActionRemark(ActionCode='TAApprove',
  UserID='SYSTEM', remark='Auto approved by system on behalf of TA')` — i.e. the engine
  auto-performs the TA approval so the token lands in ITSOApproval. This is the actual mechanism
  by which TA is skipped. Audit line appended: `' | Auto approved by system on behalf of TA'`.
 

#### Initiation — `Discard` -> Closure / Initiation

Handler branch `@ActionMode = 'Discard'` (ELSE branch).
- UPDATE `EA_tbl_T_Microservice` SET `request_status='Discard'` (note: `'Discard'`, not
  `'Discarded by Creator'` as in MicroserviceRequest — **inconsistency**), modified_by/on.
  Audit line: `'<req#> was discard by <user>'` (typo "discard" vs "discarded"). The handler
  **overwrites `@ActionRemarks`** with `@Description` (user remarks are discarded).
- **Post-success:** token movement (`Discard`) + email. No promotion.

 

#### TAApproval — `TAApprove` -> ITSOApproval / TAApproval

Same handler branch as `Submit` -> runs **V1-V11** (no bypass logic — bypass is `Submit`-only).
- `request_status='Pending IT System Owner Approval'`. UPDATE form fields + modified_by/on.
- Auto-discard of competing `Initiation` drafts (same cursor logic as `Submit`).
- **Post-success:** token movement (`TAApprove`) + email. No promotion.
 

#### TAApproval — `TAReject` -> Closure / TAApproval

- UPDATE `EA_tbl_T_Microservice` SET `request_status='Rejected by TA'`, modified_by/on. Audit
  line: `'<req#> was rejected at TA Approval by <user>'`.

- **Post-success:** token movement (`TAReject`) + email. No promotion.

#### TAApproval — `Cancel` -> Closure / TAApproval

- **Authorization (handler-level):** only `@Requestor = @UserID` OR `@UserID` is a member of
  the `START Microservice TA Admin` group. Otherwise `Failure — "Only the requestor or TA Admin
  can cancel the request."` (no token movement, no email).

- On auth success: UPDATE `EA_tbl_T_Microservice` SET `request_status='Cancelled'`,
  modified_by/on. Token movement (`Cancel`) + email. No promotion.

 

#### ITSOApproval — `ITSOApprove` -> Closure / ITSOApproval

- UPDATE `EA_tbl_T_Microservice` SET `request_status='Approved'`, modified_by/on. Audit line:
  `'<req#> was approved and closed at IT System Owner Approval by <user>'`.
- **Post-success:** token movement (`ITSOApprove`) + email, **then T->M update**:
  `EXEC usp_EATool_UpdateMicroservice_T_to_M(@RequestId, @UserID)` — applies the modification to
  the master record (an **update**, not a move — different from MicroserviceRequest's
  `usp_EATool_MoveMicroservice_T_to_M`). **The handler does NOT check the result of this call**
  (unlike MicroserviceRequest which inspects `@MoveResult`) — silent-failure risk, flagged in §10.

 

#### ITSOApproval — `ITSOReject` -> Closure / ITSOApproval

- UPDATE `EA_tbl_T_Microservice` SET `request_status='Rejected by IT System Owner'`,
  modified_by/on. Audit line: `'<req#> was rejected at IT System Owner Approval by <user>'`.
- **Post-success:** token movement (`ITSOReject`) + email. No promotion.
 

#### ITSOApproval — `Cancel` -> Closure / ITSOApproval

Identical authorization + writes to the TAApproval `Cancel` branch.
 

#### Unhandled

- MSMod has no `SendForClarification` action (the only structural difference from
  MicroserviceRequest at the action level).

- Any `@ActionMode` not listed above hits the final `ELSE — "Invalid ActionMode or unsupported
  workflow state."` Failure branch.

 

### 4b. Action-visibility masking (enforced by `WFLTOKENENQ` mode of the State_Management_SP)
Identical to MicroserviceRequest: Initiation = requestor only; approval queues = current
assignee (Cancel hidden unless TA Admin) **or** requestor/TA-Admin acting from outside the
queue (approve/reject/clarification actions excluded, only Cancel available). Note the
`@ExcludedActions` literal still lists `SendForClarification` even though MSMod has no such
action — harmless but worth noting. Result returned via `INFCCM.dbo.GetWorkflowTokenDetails`.

 

## 5. Roles & lanes

Same four lanes and resolution logic as MicroserviceRequest (Requestor / TA / ITSO /
System-Closed). See `role-resolution-map.md`.

 

## 6. Business rules

- Same dynamic-assignee + per-user action-masking logic as MicroserviceRequest.
- Additional input fields `Pmt_Id` and `MicroserviceId` (targets the existing master record).
- On closure the update is applied to master via `usp_EATool_UpdateMicroservice_T_to_M`,
  including deployment/system re-mapping and Jira link updates.

 

## 7. Fields

JSON payload: `Pmt_Id, ServiceType, ServiceName, Description, Ta, SelectedTools, BitbucketProject,
PriorityClass, MicroserviceID` → `UDT_EA_Microservice_Request`. Not in `UI_Fields_Definition`.

 

## 8. Integrations

Workflow engine, email (`usp_EA_Modify_Microservice_Email`), Jira link tables, role groups, and
transaction→master promotion tables. Full list in `custom-logic-findings.md`.

 

## 9. BPMN diagram

`bpmn/MSMod.bpmn` (Flowable 8). Regenerate with
`node generator/generate-bpmn.js graph/MSMod.json`.
 

## 10. Open questions / risks
- Same dynamic-assignee executable-binding note as MicroserviceRequest.
- `TAReject` unused in the observed sample — confirm it is intended to remain.
- **T→M update silent failure (§4a `ITSOApprove`):** `usp_EATool_UpdateMicroservice_T_to_M` is
  called without inspecting its result/output parameters (unlike MicroserviceRequest's
  `Move...T_to_M`, which checks `@MoveResult`). A failed master update would not surface —
  confirm whether the SP raises internally or a return-code check should be added.
- **TA-bypass auto-discard remark inconsistency (§4a `Submit`):** the auto-`Discard` remark for
  competing drafts always says "submitted to TA Approval" even when `@IsBypassTAApproval=1`
  (token actually goes to ITSOApproval). Cosmetic, but misleading in audit history.
- **Discard status/typo inconsistency (§4a `Discard`):** writes `request_status='Discard'` and
  audit line "was discard by" — MicroserviceRequest writes `'Discarded by Creator'` / "was
  discarded by". Confirm which is canonical.
- **`Save` does not update `service_type`/`service_name`** for existing drafts (they are fixed
  from master) — confirm intended, since the JSON payload still carries them.