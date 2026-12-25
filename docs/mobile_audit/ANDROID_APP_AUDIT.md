# Tewahedo Connect (ORTHODOXAPP2) — Complete Android Application Audit

**Audit Type:** Read-Only Phase 1 Technical & SRS Compliance Audit  
**Project Root:** `C:\Users\kura8\source\repos\ORTHODOXAPP2-GITHUB`  
**Package:** `com.example.orthodoxapp`  
**Target Backend:** `EOC-Finance-API` (`http://127.0.0.1:5000/api/` USB / `http://10.0.2.2:5000/api/` Emulator / LAN IP)  
**Target Device:** `R83L4192D9T`  
**Target Database:** `EOCFinanceDB`  

---

## 1. Project Configuration Verification
- **Package & Root:** Verified `applicationId = "com.example.orthodoxapp"`, `compileSdk = 35`, `minSdk = 24`, `targetSdk = 35` in `app/build.gradle.kts`.
- **Debug API URLs (`app/build.gradle.kts`):**
  - `API_BASE_URL` = `"http://10.0.2.2:5000/api/"`
  - `DEBUG_USB_API_URL` = `"http://127.0.0.1:5000/api/"`
  - `DEBUG_PHYSICAL_API_URL` = `"http://<lanHost>:5000/api/"`
  - `NetworkClient.kt` includes `dynamicBaseUrlInterceptor` and `debugUsbFallbackInterceptor` (automatically falls back to `127.0.0.1:5000` over ADB reverse if LAN IP fails in Debug).
- **Release Security:** `app/src/main/res/xml/network_security_config.xml` sets `cleartextTrafficPermitted="false"`; `AndroidManifest.xml` sets `allowBackup="false"`, `usesCleartextTraffic="false"`. Debug overrides are isolated to `app/src/debug/res/xml/network_security_config.xml`.

---

## 2. Android Architecture Audit (`Sec 3.A`)
- **UI & Navigation:** Jetpack Compose + Material 3 (`MainActivity.kt`, `NavGraph.kt`, 46 `*Screen.kt` files). **11 screens** exist in `ui/` but are **not wired** into `NavGraph.kt` (including `SyncScreen.kt`, `AccountantDashboardScreen.kt`, `AuditorDashboardScreen.kt`, `AddIncomeScreen.kt`, `MoreScreen.kt`, `TransactionDetailsScreen.kt`).
- **ViewModel & State Management:** `FinancialViewModel.kt` (~1,300 lines) acts as a monolithic "God ViewModel" handling auth, organizations, income, expenses, budgets, assets, salaries, chure, certificates, member registration, and reports. A legacy duplicate `viewmodel/AuthViewModel.kt` + `repository/AuthRepository.kt` also exists unused by `NavGraph`.
- **DI & Domain Layer:** No Hilt/Koin DI; `NetworkClient` and `AppDatabase` are manual singletons. No dedicated Domain/UseCase layer (business/validation rules sit inside `FinancialViewModel` and `FinanceRepository`).
- **Networking:** Retrofit + OkHttp (`NetworkClient.kt`, `ApiService.kt`, `ExchangeRateApiService.kt`). `HttpLoggingInterceptor.Level.BASIC` is enabled in Debug only with `Authorization`, `Cookie`, and `Set-Cookie` redacted.
- **Local DB & Background Sync:** Room v30 (`AppDatabase.kt`) with explicit non-destructive migrations (`MIGRATION_25_26` through `MIGRATION_29_30`) and no `fallbackToDestructiveMigration()`. `FinancialSyncService.kt` delegates immediately to `SyncWorker.enqueue()` (WorkManager with `NetworkType.CONNECTED`, `BackoffPolicy.EXPONENTIAL`, `ExistingWorkPolicy.KEEP`) and stops itself.

---

## 3. Authentication & Account Management Audit (`Sec 3.B`)
- **Entry Paths:** `SplashScreen.kt` provides **Staff Login**, **Member Login**, and **New Member? Register as a Member**.
- **Member Self-Registration (`RegistrationScreen.kt`):** Strictly `MEMBER`-only (no role picker), loads Local Churches from `GET v1/auth/public-churches`, submits to `POST v1/auth/register-member`, and displays `PENDING_VERIFICATION` with the Local Church Admin's name and phone (OTP intentionally omitted per approved design).
- **Staff Member Approval (`UsersScreen.kt`):** Authorized `ADMIN` sees `Directory` and `Pending` tabs, calling `GET v1/auth/pending-members`, `POST v1/auth/members/{id}/approve`, and `POST v1/auth/members/{id}/reject` (mandatory reason).
- **Defects Found:**
  1. `FinanceRepository.login()` calls `SecurityManager.authenticate(userEntity, body.token)` **without passing `body.user.permissions`**, leaving `grantedPermissions` empty.
  2. `FinanceRepository.login()` does not extract the server's `message` from `errorBody()` on `403`, masking `PENDING_VERIFICATION` / `REJECTED` reasons behind a generic permission error.
  3. `SecurityManager.initialize()` restores `authToken` from `EncryptedSharedPreferences` on restart, **but** `authenticatedUser` and `grantedPermissions` are in-memory only and become `null`/empty after process death.
  4. No token refresh endpoint or OkHttp `401` `Authenticator` exists; expired JWTs require manual re-login.

---

## 4. Role-Based UX & 4-Level Hierarchy Audit (`Sec 3.C`)
- **Canonical Roles:** `UserRole` (`ADMIN`, `CASHIER`, `CONTROLLER`, `MEMBER`) + `UserRole.normalize(...)` implemented in `Entities.kt`.
- **4-Level Hierarchy:** `OrganizationTypes` (`PATRIARCHATE`, `DIOCESE`, `WOREDA`, `LOCAL_CHURCH`) implemented in `Entities.kt`, `OrganizationManagementScreen.kt` (`Dioceses`, `Woredas`, `Churches` tabs), and `HierarchyTreeViewScreen.kt` (Woreda dashboard).
- **`INTERMEDIATE_UNIT` Removal Status:** Removed from `UserRole`, `OrganizationManagementScreen.kt`, `AddOrganizationScreen.kt`, and `ApiService.kt` endpoints (`intermediate-units` removed). Legacy `IntermediateUnit` Room entity and `User.intermediateUnitId` remain only for backward-compatible Room migration/filtering.

---

## 5. Local Database & Synchronization Audit (`Sec 3.F`)
- **Room v30 (`AppDatabase.kt`):** Non-destructive migrations `25->26->27->28->29->30`. `organizations` table (`OrganizationEntity`) added and synced via `FinanceRepository.syncOrganizationsFromServer()`.
- **Sync Gaps (`SyncManager.kt`):** Handles `INCOME`, `EXPENSE`, and `PAYMENT` with `ClientTransactionId` idempotency, **but** does not sync `CONTRIBUTION`, `FUND_TRANSFER`, `IN_KIND_DONATION`, or `ASSET`. `SyncScreen.kt` is not reachable from `NavGraph.kt`.
- **Local DB Encryption Gap:** `DatabaseKeyManager.kt` exists in `security/`, **but** `AppDatabase.getDatabase()` does not use SQLCipher/`SupportFactory`; the SQLite file is unencrypted at rest.

---

## 6. Security Audit (`Sec 3.G`)
- **Good Controls:** `EncryptedSharedPreferences` (`AES256_GCM`) for token/userId/roleId (`SharedPrefsHelper.kt`); `allowBackup="false"`; release `cleartextTrafficPermitted="false"`; backend enforces JWT & org scope.
- **Gaps:** Unencrypted Room SQLite (`DatabaseKeyManager` not wired); `ErrorHandler.logError()` writes raw `details` (including email during login error) to local `AuditLog` and `Log.e`; `SecurityManager` loses `authenticatedUser` & `permissions` on process restart; `Role`/`Permissions` screen (`Screen.Roles`) is referenced in `MoreScreen.kt` (unused) and not defined in `NavGraph.kt`.

---

## 7. API Integration Audit (`Sec 3.H`)
- **Aligned:** `v1/auth/login`, `v1/auth/public-churches`, `v1/auth/register-member`, `v1/auth/pending-members`, `v1/auth/members/{id}/approve|reject`, `v1/auth/accounts`, `v1/organization/organizations`, `v1/financial/income|expenses|totals|contributions`.
- **Mismatches / Missing:**
  - `ApiService.kt` lacks endpoints for `FundTransfer`, `InKindDonation`, `Budget` CRUD/over-budget check, `ApprovalPolicies/Thresholds`, `Payment` verification callback status, and `Income`/`Expense` `Verify` / `ReturnForCorrection` / `MarkPaid` actions (SRS Phases 2–5).
  - `GlobalPaymentScreen.kt` uses local simulation (`simulateLocalPayment`) instead of live server-verified Telebirr/Bank confirmation.
