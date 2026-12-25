# Mobile Bugs and Fixes (`ORTHODOXAPP2`)

## P0 — Critical (Security, Data Loss, Auth, Financial Integrity)

1. **Bug ID:** `MOB-P0-01` | **Severity:** P0
   - **File Path:** `app/src/main/java/com/example/orthodoxapp/data/local/AppDatabase.kt` & `security/DatabaseKeyManager.kt`
   - **Class/Function:** `AppDatabase.getDatabase()`
   - **Problem:** `DatabaseKeyManager` exists, but `Room.databaseBuilder` does not attach SQLCipher (`SupportFactory`), leaving `orthodox_database` unencrypted on disk.
   - **Root Cause:** SQLCipher `SupportFactory` was never wired into `AppDatabase.getDatabase()`.
   - **Expected Behavior:** Local Room financial/user data encrypted at rest using Keystore-backed key from `DatabaseKeyManager`.
   - **Recommended Fix:** Wire SQLCipher `SupportFactory` (with safe migration/rekeying for existing unencrypted DBs).
   - **Related Test Case:** `TC-SEC-01`

2. **Bug ID:** `MOB-P0-02` | **Severity:** P0
   - **File Path:** `app/src/main/java/com/example/orthodoxapp/data/repository/FinanceRepository.kt`
   - **Class/Function:** `FinanceRepository.login()`
   - **Problem:** Calls `SecurityManager.authenticate(userEntity, body.token)` without passing `body.user.permissions`, AND ignores `errorBody()` message on HTTP `403`.
   - **Root Cause:** `permissions` parameter omitted in `FinanceRepository.login()`; `ErrorHandler.toUserMessage(response.code())` called without `serverMessage`.
   - **Expected Behavior:** `grantedPermissions` populated from `body.user.permissions`; `PENDING_VERIFICATION` / `REJECTED` server reason displayed to user.
   - **Recommended Fix:** Pass `body.user.permissions` to `SecurityManager.authenticate(...)` and parse `message` from `response.errorBody()`.
   - **Related Test Case:** `TC-AUTH-02`, `TC-RBAC-01`

3. **Bug ID:** `MOB-P0-03` | **Severity:** P0
   - **File Path:** `app/src/main/java/com/example/orthodoxapp/security/SecurityManager.kt`
   - **Class/Function:** `SecurityManager.initialize()`
   - **Problem:** On app process restart, `authToken` is restored from `EncryptedSharedPreferences`, but `authenticatedUser` and `grantedPermissions` are in-memory only and reset to `null`/empty.
   - **Root Cause:** No serialized user profile / permissions cache in `EncryptedSharedPreferences` or `/me` hydration on startup.
   - **Expected Behavior:** Restored session preserves user scope (`organizationType`, `organizationId`, `roleId`) and permissions or forces clean re-authentication.
   - **Recommended Fix:** Persist minimal non-secret session metadata (`organizationId`, `organizationType`, `permissions`) in `SharedPrefsHelper.securePrefs` or fetch `/api/v1/auth/me` on launch.
   - **Related Test Case:** `TC-AUTH-04`

## P1 — High (Core Functionality, Role Access, API Integration, Sync)

4. **Bug ID:** `MOB-P1-01` | **Severity:** P1
   - **File Path:** `app/src/main/java/com/example/orthodoxapp/ui/NavGraph.kt` & `ui/SyncScreen.kt`
   - **Class/Function:** `NavGraph`
   - **Problem:** `SyncScreen.kt` exists but is not registered in `NavGraph.kt`, so users cannot view pending/failed offline sync queue items.
   - **Root Cause:** Route missing in `NavGraph.kt`.
   - **Expected Behavior:** Staff can open Offline Sync Status screen and retry failed items.
   - **Recommended Fix:** Add `Screen.Sync` route to `NavGraph.kt` and link from `ChurchDashboardScreen` / `SettingsScreen`.
   - **Related Test Case:** `TC-SYNC-03`

5. **Bug ID:** `MOB-P1-02` | **Severity:** P1
   - **File Path:** `app/src/main/java/com/example/orthodoxapp/data/repository/SyncManager.kt`
   - **Class/Function:** `SyncManager.processSyncItem()`
   - **Problem:** Only syncs `INCOME`, `EXPENSE`, and `PAYMENT`. Does not support `CONTRIBUTION`, `FUND_TRANSFER`, `IN_KIND_DONATION`, or `ASSET`.
   - **Root Cause:** SRS Phase 3–6 modules not yet implemented.
   - **Expected Behavior:** All offline-supported SRS entities synchronize via `ClientTransactionId`.
   - **Recommended Fix:** Expand `SyncManager` in Phase 3/6 alongside backend endpoints.
   - **Related Test Case:** `TC-SYNC-04`

6. **Bug ID:** `MOB-P1-03` | **Severity:** P1
   - **File Path:** `app/src/main/java/com/example/orthodoxapp/ui/GlobalPaymentScreen.kt`
   - **Class/Function:** `GlobalPaymentScreen`
   - **Problem:** Uses `simulateLocalPayment` instead of server-verified Telebirr/Bank payment confirmation.
   - **Root Cause:** Live payment provider callback/verification flow not wired on Android UI.
   - **Expected Behavior:** Digital payments require server/provider confirmation before being marked `Completed` (SRS FR-06).
   - **Recommended Fix:** Poll `v1/payment/status/{receiptNumber}` / require server verification before issuing Official Receipt.
   - **Related Test Case:** `TC-PAY-01`

## P2 — Medium (UI/UX, Validation, Maintainability)

7. **Bug ID:** `MOB-P2-01` | **Severity:** P2
   - **File Path:** `app/src/main/java/com/example/orthodoxapp/ui/FinancialViewModel.kt`
   - **Class/Function:** `FinancialViewModel`
   - **Problem:** Monolithic ~1,300-line ViewModel + duplicate legacy `AuthViewModel` / `AuthRepository`.
   - **Root Cause:** Incremental feature additions without modular ViewModel splitting.
   - **Expected Behavior:** Feature-scoped ViewModels (`AuthViewModel`, `OrganizationViewModel`, `ApprovalViewModel`, `TransferViewModel`) sharing base helpers.
   - **Recommended Fix:** Split cleanly module-by-module in upcoming phases using OOP base classes.
   - **Related Test Case:** `TC-ARCH-01`

8. **Bug ID:** `MOB-P2-02` | **Severity:** P2
   - **File Path:** `app/src/main/java/com/example/orthodoxapp/ui/UsersScreen.kt`
   - **Class/Function:** `AddUserDialog`
   - **Problem:** Staff creation dialog does not collect optional `Phone` number (though backend `CreateAccountDto` now checks duplicate phone).
   - **Root Cause:** Dialog was built prior to `CreateAccountDto.Phone` addition.
   - **Expected Behavior:** Admin can enter staff `Phone` in `AddUserDialog`.
   - **Recommended Fix:** Add `Phone` `OutlinedTextField` to `AddUserDialog`.
   - **Related Test Case:** `TC-STAFF-01`

9. **Bug ID:** `MOB-P2-03` | **Severity:** P2
   - **File Path:** `app/src/main/java/com/example/orthodoxapp/util/ErrorHandler.kt`
   - **Class/Function:** `ErrorHandler.logError()`
   - **Problem:** Logs raw `details` (e.g., email on login attempt) to `Log.e` and local `AuditLog`.
   - **Root Cause:** Unredacted `details` parameter passed from `FinanceRepository.login()`.
   - **Expected Behavior:** Avoid logging PII (emails/phones) in `Log.e`.
   - **Recommended Fix:** Redact or omit raw email/phone in `ErrorHandler.logError`.
   - **Related Test Case:** `TC-SEC-02`

## P3 — Low (Cleanup & Dead Code)

10. **Bug ID:** `MOB-P3-01` | **Severity:** P3
    - **File Path:** `app/src/main/java/com/example/orthodoxapp/ui/` (11 unwired `*Screen.kt` files) + `MoreScreen.kt` referencing missing `Screen.Roles`
    - **Problem:** Duplicate/orphan screens (`AccountantDashboardScreen`, `AuditorDashboardScreen`, `AddIncomeScreen`, `AnalyticsScreen`, `AdvancedAnalyticsScreen`, etc.) clutter the UI package.
    - **Recommended Fix:** Archive or remove dead screens after verifying no references remain.
    - **Related Test Case:** `TC-UI-01`
