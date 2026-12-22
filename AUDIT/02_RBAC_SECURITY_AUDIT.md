# Phase 2 — Seven-Role RBAC Security Audit (`AUDIT/02_RBAC_SECURITY_AUDIT.md`)

**Audit Date**: 2026-12-22  
**Branch**: `feature/ruhama-qa-rbac-migration-and-docs` (`e94b0b1`)  
**Mode**: Read-only source & test audit  

---

## 1. Seven-Role Model & Legacy Role Removal Verification

| Requirement | Verification Result | Evidence |
| :--- | :--- | :--- |
| 7 core roles (`SYNOD_ADMIN`, `DIOCESE_ADMIN`, `INTERMEDIATE_UNIT_ADMIN`, `CHURCH_ADMIN`, `TREASURER`, `FINANCIAL_CONTROLLER`, `MEMBER`) | **Implemented** | `EOC-Finance-API/Constants/AppRoles.cs`, `app/.../Entities.kt` (`UserRole`), `app/.../Constants.kt` |
| Legacy `APPROVER`, `AUDITOR`, `DEPARTMENT_MANAGER` removed as independent core roles | **Implemented** | Removed from `AppRoles.cs`, `UserRole` enum, `SecurityManager.kt`, `NavGraph.kt` |
| 13 centralized permissions in `AppPermissions` | **Implemented** | `EOC-Finance-API/Constants/AppPermissions.cs`, `app/.../Constants.kt` (`AppPermissions`) |
| DB-backed permissions & immediate revocation on next request | **Implemented** (core financial & auth), **Partial** (secondary endpoints) | `Models/UserPermission.cs`, `Services/PermissionService.cs` (`HasPermissionAsync` queries `Users` + `UserPermissions` per call) |
| Unknown role IDs fail closed (never become `MEMBER`) | **Implemented** | `AppRoles.FromRoleId` returns `null`; `AuthService.LoginAsync` logs `LOGIN_UNKNOWN_ROLE` & returns `null`; `SecurityManager.getRoleFromId` returns `null` |
| `FINANCIAL_CONTROLLER` does not automatically receive approval + audit | **Implemented** | `AppPermissions.GetDefaultPermissionsForRole(FinancialController)` grants only `VIEW_FINANCIAL_RECORDS`, `VIEW_FINANCIAL_REPORTS`, `VIEW_AUDIT_LOGS` |
| Separation of duties (creator != approver; auditor != creator/approver) | **Implemented** (with 1 Synod Admin exception) | `ApprovalWorkflowService.cs:175` (`SELF_APPROVAL_NOT_ALLOWED`), `FinancialController.cs:607` (`SELF_AUDIT_NOT_ALLOWED`) |

---

## 2. Role-Permission Baseline Matrix (`AppPermissions.GetDefaultPermissionsForRole`)

| Permission | `SYNOD_ADMIN` | `DIOCESE_ADMIN` | `INTERMEDIATE_UNIT_ADMIN` | `CHURCH_ADMIN` | `TREASURER` | `FINANCIAL_CONTROLLER` | `MEMBER` |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| `MANAGE_ORGANIZATION` | Yes | Yes | Yes | No | No | No | No |
| `MANAGE_USERS` | Yes | Yes | Yes | Yes | No | No | No |
| `MANAGE_DEPARTMENTS` | Yes | Yes | Yes | Yes | No | No | No |
| `RECORD_INCOME` | No | No | No | No | Yes | No | No |
| `RECORD_EXPENSE` | No | No | No | No | Yes | No | No |
| `EDIT_FINANCIAL_RECORDS` | No | No | No | No | Yes | No | No |
| `VIEW_FINANCIAL_RECORDS` | Yes | Yes | Yes | Yes | Yes | Yes | No |
| `VIEW_FINANCIAL_REPORTS` | Yes | Yes | Yes | Yes | Yes | Yes | No |
| `APPROVE_TRANSACTIONS` | No | Yes | Yes | Yes | No | **Explicit Grant Only** | No |
| `REJECT_TRANSACTIONS` | No | Yes | Yes | Yes | No | **Explicit Grant Only** | No |
| `AUDIT_FINANCES` | No | No | No | No | No | **Explicit Grant Only** | No |
| `VIEW_AUDIT_LOGS` | Yes | Yes | Yes | Yes | No | Yes | No |
| `MANAGE_BUDGETS` | Yes | Yes | No | Yes | Yes | No | No |

---

## 3. Endpoint Authorization Matrix

| Endpoint | Role / Policy Gate | Permission Gate | Org / Ownership Scope Gate | Status |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/auth/login` | `[AllowAnonymous]` + rate limit | — | Active user + known `RoleId` | **OK** |
| `POST /api/v1/auth/accounts` | `Synod,Diocese,Unit,Church` | `MANAGE_USERS` | `AuthService.CreateManagedAccountAsync` | **OK** (see Finding 3) |
| `POST /api/v1/auth/users/{id}/permissions/grant\|revoke` | `Synod,Diocese,Unit,Church` | `MANAGE_USERS` | **MISSING target user org scope & escalation check** | **CRITICAL (Finding 1)** |
| `GET /api/v1/financial/income` | `FinancialReadRoles` | `VIEW_FINANCIAL_RECORDS` | `GetScopedChurchIdsAsync` + `DepartmentId` | **OK** |
| `POST /api/v1/financial/income` | `Treasurer,ChurchAdmin,Synod` | `RECORD_INCOME` | `CanAccessChurchAsync` + `DepartmentId` | **OK** |
| `PUT /api/v1/financial/income/{id}` | `CreatorRoles` | `EDIT_FINANCIAL_RECORDS` | `CanAccessChurchAsync` (`DRAFT`/`REJECTED` only) | **OK** (needs `DepartmentId` check on edit) |
| `POST /api/v1/financial/income\|expense/{id}/approve\|reject` | `ApproverRoles` | `APPROVE_TRANSACTIONS` / `REJECT_TRANSACTIONS` | `CanAccessChurchAsync` + `createdBy != scope.UserId` | **HIGH/LOW** (Synod self-approval bypass: Finding 6) |
| `POST /api/v1/financial/audit/{type}/{id}` | `AuditReadRoles` | `AUDIT_FINANCES` | `CanAccessChurchAsync` + `ApprovedBy/CreatedBy != UserId` | **OK** |
| `GET /api/v1/financial/totals` | `FinancialReadRoles` | **Missing `VIEW_FINANCIAL_RECORDS`** | `GetScopedChurchIdsAsync` (**missing `DepartmentId` filter**) | **HIGH (Finding 2)** |
| `GET /api/v1/financial/contributions` & `summary` | `ContributionReadRoles` | **Missing permission check** | `GetScopedChurchIdsAsync` + `MemberId == UserId` | **MEDIUM** |
| `POST /api/v1/financial/contributions` | `Treasurer,ChurchAdmin,Synod` | **Missing `RECORD_INCOME`** | `CanAccessChurchAsync` + member in church | **MEDIUM** |
| `GET /api/v1/financial/audit-logs` | `AuditReadRoles` | `VIEW_AUDIT_LOGS` | `GetScopedChurchIdsAsync` | **OK** |
| `GET /api/v1/report/church/{id}` & `summary` & `export` & `POST generate` | `[Authorize]` | `VIEW_FINANCIAL_REPORTS` | `CanReadChurchFinancialsAsync` | **OK** |
| `GET /api/v1/report/intermediate-unit\|department\|diocese\|national/summary` | `[Authorize]` / `SynodAdmin` | **Missing `VIEW_FINANCIAL_REPORTS`** | `CanAccessIntermediateUnitAsync` / `CanAccessDepartmentAsync` / `DioceseId` | **HIGH (Finding 3)** |
| `GET /api/v1/backup/verify\|restore/{fileName}` | `SynodAdmin` | **Missing `MANAGE_ORGANIZATION`** | National | **MEDIUM (Finding 4)** |

---

## 4. Verified RBAC & Security Findings

### Finding RBAC-01 (CRITICAL) — Cross-Tenant & Privilege-Escalation IDOR in Permission Grant/Revoke
- **Location**: `EOC-Finance-API/Controllers/AuthController.cs` — `GrantUserPermission` (lines 57–67) and `RevokeUserPermission` (lines 69–80).
- **Evidence**: Both actions check `[Authorize(Roles = "...")]` and `_permissionService.HasPermissionAsync(User, AppPermissions.ManageUsers, ct)`, then immediately call `_permissionService.GrantPermissionAsync(userId, dto.Permission, scope.UserId, ct)` without checking:
  1. Whether the target `userId` belongs to the caller's church/unit/diocese.
  2. Whether the target user outranks the caller (e.g., `SYNOD_ADMIN`).
  3. Whether the caller is allowed to grant a permission they do not possess (e.g., `MANAGE_ORGANIZATION`, `AUDIT_FINANCES`, `APPROVE_TRANSACTIONS`).
- **Impact**: A `CHURCH_ADMIN` of Church A can grant themselves `AUDIT_FINANCES`, `APPROVE_TRANSACTIONS`, or `MANAGE_ORGANIZATION`, or revoke permissions from `SYNOD_ADMIN` or users in unrelated dioceses/churches.
- **Recommended Fix**: Enforce target-user organizational scope (via `ChurchScopeService` against target user's `ChurchId`/`IntermediateUnitId`/`DioceseId`), forbid modifying equal/higher-level roles, and require `SYNOD_ADMIN` (or possession of the permission) to grant/revoke privileged permissions.
- **Verification Test Needed**: Integration test verifying `CHURCH_ADMIN` of Church 10 receives `403` when attempting to grant/revoke permissions for a user in Church 20, a `SYNOD_ADMIN`, or granting `MANAGE_ORGANIZATION`.

### Finding RBAC-02 (HIGH) — `ReportController` Hierarchy Summary Endpoints Missing `VIEW_FINANCIAL_REPORTS` Permission Check & Blocking `FINANCIAL_CONTROLLER`
- **Location**: `EOC-Finance-API/Controllers/ReportController.cs` — `GetIntermediateUnitSummary` (lines 110–122), `GetDepartmentSummary` (lines 124–136), `GetDioceseSummary` (lines 138–156), `GetNationalSummary` (lines 158–163).
- **Evidence**: None of these 4 actions call `_permissionService.HasPermissionAsync(User, AppPermissions.ViewFinancialReports, ct)`. Additionally, `GetDioceseSummary` checks `scope.Role == AppRoles.DioceseAdmin`, excluding a diocese-scoped `FINANCIAL_CONTROLLER`.
- **Impact**: Revoking `VIEW_FINANCIAL_REPORTS` does not block these 4 report endpoints; a `MEMBER` with a `DepartmentId` could pass `CanAccessDepartmentAsync`; and a diocese-scoped `FINANCIAL_CONTROLLER` is erroneously denied diocese reports.
- **Recommended Fix**: Enforce `VIEW_FINANCIAL_REPORTS` on all report endpoints and allow diocese-scoped `FINANCIAL_CONTROLLER` in `GetDioceseSummary`.
- **Verification Test Needed**: Integration tests for revoked `VIEW_FINANCIAL_REPORTS` returning `403` on all 4 endpoints, `MEMBER` denied `403`, and diocese `FINANCIAL_CONTROLLER` allowed `200`.

### Finding RBAC-03 (HIGH) — `GetApprovedTotals` & `RecordContribution` Bypass Permission Revocation
- **Location**: `EOC-Finance-API/Controllers/FinancialController.cs` — `GetApprovedTotals` (line 301), `GetContributions` (line 340), `GetContributionSummary` (line 383), `RecordContribution` (line 421).
- **Evidence**: These endpoints check `[Authorize(Roles = ...)]` only and do not call `_permissionService.HasPermissionAsync(...)`.
- **Impact**: Revoking `VIEW_FINANCIAL_RECORDS` or `RECORD_INCOME` via `UserPermissions` does not take effect on subsequent calls to these endpoints.
- **Recommended Fix**: Add `HasPermissionAsync` checks (`VIEW_FINANCIAL_RECORDS` on `GetApprovedTotals`; `RECORD_INCOME` on `RecordContribution`).
- **Verification Test Needed**: Integration test revoking `VIEW_FINANCIAL_RECORDS` and asserting `GET /api/v1/financial/totals` returns `403`.

### Finding RBAC-04 (MEDIUM) — `BackupController.VerifyBackup` & `Restore` Missing `MANAGE_ORGANIZATION` Check
- **Location**: `EOC-Finance-API/Controllers/BackupController.cs` — `VerifyBackup` (line 42) and `Restore` (line 53).
- **Evidence**: `TriggerManualBackup` and `ListBackups` check `AppPermissions.ManageOrganization`, but `VerifyBackup` and `Restore` do not.
- **Impact**: If `MANAGE_ORGANIZATION` is revoked from a `SYNOD_ADMIN`, `Restore` remains accessible.
- **Recommended Fix**: Add `HasPermissionAsync(User, AppPermissions.ManageOrganization, ct)` to `VerifyBackup` and `Restore`.
- **Verification Test Needed**: Test asserting `403 PERMISSION_DENIED` when `MANAGE_ORGANIZATION` is revoked.

### Finding RBAC-05 (MEDIUM) — `FinanceDao.deactivateInactiveMembers` Queries Legacy `roleId = 6`
- **Location**: `app/src/main/java/com/example/orthodoxapp/data/local/dao/FinanceDao.kt:55`.
- **Evidence**: `WHERE roleId = 6 AND status = 'ACTIVE'` targets legacy `AUDITOR` (`6`), not `MEMBER` (`7`).
- **Impact**: Local inactive-member deactivation never matches `MEMBER` (`7`).
- **Recommended Fix**: Update to `WHERE roleId = 7`.
- **Verification Test Needed**: Room DAO unit/instrumented test for `deactivateInactiveMembers`.

### Finding RBAC-06 (LOW) — `ApprovalWorkflowService` Allows `SYNOD_ADMIN` Self-Approval
- **Location**: `EOC-Finance-API/Services/ApprovalWorkflowService.cs:175`.
- **Evidence**: `if (createdBy == scope.UserId && scope.Role != AppRoles.SynodAdmin)`.
- **Impact**: Violates strict separation-of-duties rule ("A transaction creator cannot approve their own transaction") for `SYNOD_ADMIN`.
- **Recommended Fix**: Remove `&& scope.Role != AppRoles.SynodAdmin` so no creator can self-approve.
- **Verification Test Needed**: Integration test verifying `SYNOD_ADMIN` receives `403 SELF_APPROVAL_NOT_ALLOWED` when approving own record.
