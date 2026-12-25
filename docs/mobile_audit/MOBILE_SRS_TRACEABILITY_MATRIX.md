# Mobile SRS Requirements Traceability Matrix (RTM)

Allowed statuses: `IMPLEMENTED`, `PARTIALLY_IMPLEMENTED`, `MISSING`, `BROKEN`, `NOT_TESTED`.

| Requirement | Android Implementation | Status | Evidence | Required Fix |
|---|---|---|---|---|
| **Sec 2.1: 4-Level Hierarchy (`PATRIARCHATE`, `DIOCESE`, `WOREDA`, `LOCAL_CHURCH`)** | `OrganizationTypes`, `OrganizationEntity`, `MIGRATION_29_30`, `OrganizationManagementScreen` | **IMPLEMENTED** | `Entities.kt`, `AppDatabase.kt`, `OrganizationHierarchyAndSyncUnitTest.kt` | Verify interactively on physical phone `R83L4192D9T`. |
| **Sec 2.1: Remove `INTERMEDIATE_UNIT` level** | Removed from `UserRole`, `ApiService`, `AddOrganizationScreen` | **IMPLEMENTED** | `Entities.kt`, `ApiService.kt`, `AddOrganizationScreen.kt` | Clean legacy `intermediateUnitId` field after data backfill stabilizes. |
| **Sec 3.1: 4 Functional Roles (`ADMIN`, `CASHIER`, `CONTROLLER`, `MEMBER`)** | `UserRole`, `SecurityManager`, `Constants`, `NavGraph`, `MainActivity` | **IMPLEMENTED** | `SecurityAndSyncUnitTest.kt`, `assembleDebug` | Pass `permissions` in `FinanceRepository.login()`. |
| **Sec 4.2: Member Self-Registration (`MEMBER` only, direct Admin verification)** | `SplashScreen`, `RegistrationScreen`, `UsersScreen` (`Pending` tab) | **PARTIALLY_IMPLEMENTED** | `RegistrationScreen.kt`, `UsersScreen.kt`, `ApiService.kt` | Apply live SQL Server `AddMemberRegistrationAndVerification` & test on `R83L4192D9T`. |
| **FR-01: Auth, Session & Logout** | `LoginScreen`, `SharedPrefsHelper` (`EncryptedSharedPreferences`), `SecurityManager` | **PARTIALLY_IMPLEMENTED** | `SharedPrefsHelper.kt`, `SecurityManager.kt` | Persist `authenticatedUser` & `permissions` across process restart; add token refresh/expiry handling. |
| **FR-02/03: Contribution & Income Management** | `IncomeScreen`, `RecordIncomeScreen`, `GlobalPaymentScreen` | **PARTIALLY_IMPLEMENTED** | `IncomeScreen.kt`, `RecordIncomeScreen.kt` | Align with Phase 2 `Pending -> Verified -> Approved` workflow. |
| **FR-04/05: Expense & Multi-Step Approval (`Verified`, `Approved`, `Paid`)** | `ExpenseScreen`, `RecordExpenseScreen`, `ApprovalsScreen` | **PARTIALLY_IMPLEMENTED** | `ApprovalsScreen.kt` | Implement Phase 2 `Verified`, `Paid`, `ReturnedForCorrection`, and `ApprovalThresholds`. |
| **FR-06: Payment Verification (Telebirr/Bank)** | `GlobalPaymentScreen` (local simulation only) | **PARTIALLY_IMPLEMENTED** | `GlobalPaymentScreen.kt` | Replace local simulation with server callback/reference verification. |
| **FR-07: Fund Transfer Management** | None | **MISSING** | Not in `Entities.kt`, `ApiService.kt`, or `ui/` | Build Phase 3 `FundTransfer` module. |
| **FR-08: Hierarchical Correction Return Flow** | None | **MISSING** | Not in `ApprovalsScreen.kt` | Build Phase 2 `ReturnedForCorrection` flow. |
| **FR-09: In-kind Donation Management** | None (`ChurchAsset` only) | **MISSING** | Not in `Entities.kt`, `ApiService.kt`, or `ui/` | Build Phase 3 `InKindDonation` intake, valuation & acknowledgment. |
| **FR-11: Budget Management & Over-Budget Warning** | `Budget` Room entity only | **MISSING** | No UI screen or over-budget warning | Build Budget screen & expense warning (Phase 3/5). |
| **FR-12: Official vs Provisional Receipt** | `TransactionReceiptScreen` | **PARTIALLY_IMPLEMENTED** | `TransactionReceiptScreen.kt` | Restrict Official Receipt to server `APPROVED` transactions. |
| **FR-13: Full SRS Financial Reports** | `ReportsScreen`, `ReportExportUtility` | **PARTIALLY_IMPLEMENTED** | `ReportsScreen.kt` | Add Fund Transfer, In-kind, Budget, and Consolidated org reports. |
| **Sec 6: Offline-First Room + WorkManager Sync** | `AppDatabase` (v30), `SyncManager`, `SyncWorker`, `SyncScreen` (unwired) | **PARTIALLY_IMPLEMENTED** | `SyncWorker.kt`, `SyncManager.kt` | Wire `SyncScreen` into `NavGraph`, encrypt Room via SQLCipher, expand sync to Transfers/In-kind/Contributions. |
