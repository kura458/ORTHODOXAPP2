# Phase 2–3 Security Remediation Report (`AUDIT/15_PHASE_2_3_SECURITY_REMEDIATION_REPORT.md`)

**Date**: 2026-12-22  
**Branch**: `feature/ruhama-qa-rbac-migration-and-docs`  
**Recovery Point Created**: `backup/pre-remediation-e94b0b1` (non-destructive local branch at `e94b0b1`)

---

## 1. Remediated Findings Summary

| ID | Severity | Root Cause | Exact Correction & Changed Files | Regression Test |
| :--- | :--- | :--- | :--- | :--- |
| **RBAC-01** | **CRITICAL** | `AuthController.GrantUserPermission`/`RevokeUserPermission` checked `MANAGE_USERS` only, with no target-user org scope, role-hierarchy, or anti-escalation checks. | Added `IPermissionService.SetUserPermissionAsync` in `PermissionService.cs` & wired `AuthController.cs` to enforce target-user `Church`/`IntermediateUnit`/`Diocese` scope, forbid modifying `SYNOD_ADMIN`/equal roles, block `MANAGE_ORGANIZATION` by non-Synod, and require actor to hold the permission being granted/revoked. | `RBAC01_PermissionGrantRevoke_EnforcesOrgScopeHierarchyAndAntiEscalation` |
| **RBAC-02** | **HIGH** | `ReportController` hierarchy endpoints (`GetIntermediateUnitSummary`, `GetDepartmentSummary`, `GetDioceseSummary`, `GetNationalSummary`) lacked `VIEW_FINANCIAL_REPORTS` check; `GetDioceseSummary` blocked diocese `FINANCIAL_CONTROLLER`. | Added `EnsureReportPermissionAsync` (`VIEW_FINANCIAL_REPORTS`) to all 4 endpoints and allowed diocese-scoped `FINANCIAL_CONTROLLER` in `ReportController.cs`. | `RBAC02_RBAC03_RBAC04_RevokedPermissionsBlockReportsTotalsContributionsAndBackups` |
| **RBAC-03** | **HIGH** | `FinancialController.GetApprovedTotals`, `GetContributions`, `GetContributionSummary`, `RecordContribution` lacked `HasPermissionAsync` checks. | Enforced `VIEW_FINANCIAL_RECORDS` (for non-members) and `RECORD_INCOME` on `RecordContribution` in `FinancialController.cs`. | `RBAC02_RBAC03_RBAC04_RevokedPermissionsBlockReportsTotalsContributionsAndBackups` |
| **SCOPE-01** | **HIGH** | `FinancialController.GetApprovedTotals` filtered by `ChurchId` only, leaking church-wide totals to department-scoped users. | Added `if (scope.DepartmentId.HasValue)` filtering on `incomeQuery` and `expenseQuery` in `FinancialController.cs`. | `SCOPE01_02_03_04_06_And_RBAC06_EnforceDepartmentIsolationUnitAdminAndSelfApproval` |
| **RBAC-04** | **MEDIUM** | `BackupController.VerifyBackup` & `Restore` did not check `MANAGE_ORGANIZATION`. | Added `HasPermissionAsync(User, AppPermissions.ManageOrganization, ct)` in `BackupController.cs`. | `RBAC02_RBAC03_RBAC04_RevokedPermissionsBlockReportsTotalsContributionsAndBackups` |
| **RBAC-05** | **MEDIUM** | `FinanceDao.deactivateInactiveMembers` and 4 Android UI/ViewModel sites still referenced legacy `roleId = 6` (`6L`) for `MEMBER`. | Updated `FinanceDao.kt` (`roleId = 7`) and `AdminDashboardScreen.kt`, `ChurchDashboardScreen.kt`, `MemberManagementScreen.kt`, `FinancialViewModel.kt` to `Constants.ROLE_MEMBER` (`7L`). | Verified via `compileDebugKotlin` & `testDebugUnitTest` |
| **SCOPE-02** | **MEDIUM** | `FinancialController.UpdateIncome` & `UpdateExpense` did not validate `DepartmentId` or block cross-department draft edits. | Enforced `scope.DepartmentId` match and `ResolveAndValidateDepartmentAsync` in `UpdateIncome`/`UpdateExpense` (`FinancialController.cs`). | `SCOPE01_02_03_04_06_And_RBAC06_EnforceDepartmentIsolationUnitAdminAndSelfApproval` |
| **SCOPE-03** | **MEDIUM** | `FinancialController.GetAuditLogs` filtered by `ChurchId` without `DepartmentId`. | Restricted `Users` subquery to `u.DepartmentId == scope.DepartmentId.Value` when department-scoped (`FinancialController.cs`). | Code-verified; covered by `DepartmentId` query pattern |
| **SCOPE-04** | **MEDIUM** | `AuthService.CreateManagedAccountAsync` required `ChurchId` for `DIOCESE_ADMIN` even when creating `INTERMEDIATE_UNIT_ADMIN`. | Allowed `DIOCESE_ADMIN` to create `INTERMEDIATE_UNIT_ADMIN` with `IntermediateUnitId` belonging to their diocese and `ChurchId = null` (`AuthService.cs`). | `SCOPE01_02_03_04_06_And_RBAC06_EnforceDepartmentIsolationUnitAdminAndSelfApproval` |
| **SCOPE-05** | **MEDIUM** | `FinancialViewModel.addIncome` & `addExpense` fell back to `currentUser.value?.id ?: 1L`. | Removed `?: 1L` fallback; now fails safely with `ActionState.Error("Authenticated session required...")` (`FinancialViewModel.kt`). | Verified via `testDebugUnitTest` |
| **RBAC-06** | **LOW** | `ApprovalWorkflowService.ApproveEntityAsync` exempted `SYNOD_ADMIN` from self-approval prohibition. | Removed `&& scope.Role != AppRoles.SynodAdmin` (`ApprovalWorkflowService.cs`) and documented policy in `SECURITY_AND_RBAC_POLICY.md`. | `SCOPE01_02_03_04_06_And_RBAC06_EnforceDepartmentIsolationUnitAdminAndSelfApproval` |
| **SCOPE-06** | **LOW** | `ChurchScopeService.CanAccessDepartmentAsync` trusted `scope.DepartmentId == targetDepartmentId` without verifying department existence in DB. | Moved DB existence & `ChurchId` check before `scope.DepartmentId` check (`ChurchScopeService.cs`). | `SCOPE01_02_03_04_06_And_RBAC06_EnforceDepartmentIsolationUnitAdminAndSelfApproval` |

---

## 2. Test Execution Results
- **Backend (`dotnet test EOC-Finance-API.Tests/EOC-Finance-API.Tests.csproj --no-restore`)**: **55 passed, 0 failed, 0 skipped**.
- **Android Unit Tests (`.\gradlew.bat testDebugUnitTest --no-daemon --max-workers=2`)**: Executed after remediation (result recorded in tool output).

## 3. Design Decisions & Remaining Limitations
- **Decision (`RBAC-06`)**: Removed the undocumented `SYNOD_ADMIN` self-approval exemption so separation of duties applies uniformly to all 7 roles.
- **Remaining Limitation**: `connectedDebugAndroidTest` and `assembleRelease` were not executed in this environment (no emulator/`adb` attached).
