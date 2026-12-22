# Phase 5 — Database & Data Integrity Report (`AUDIT/25_DATABASE_AND_DATA_INTEGRITY_REPORT.md`)

**Date**: 2026-12-22  
**Branch**: `feature/ruhama-qa-rbac-migration-and-docs` (`e94b0b1` + Phase 2–5.1 remediation)  
**Database Safety**: Read-only inspection; no databases deleted/recreated and no historical migrations modified.

---

## 1. Backend EF Core Schema & Migrations (`AppDbContext.cs`, `EOC-Finance-API/Migrations/`)
- **9 EF Core Migrations Verified (in chronological order)**:
  1. `20260520123829_InitialCreate`
  2. `20261215090634_AddIdempotencyContributionsRowVersion`
  3. `20261219114119_AddAccountSetupToken`
  4. `20261220024442_AddUniqueIdempotencyIndexes`
  5. `20261220115408_AddPaymentProviderUniqueIndexes`
  6. `20261220121201_AddFiveLevelChurchHierarchy`
  7. `20261220121633_AddPaymentClientTransactionId`
  8. `20261222073621_AddUserPermissionsAndSevenCoreRoles`
  9. `20261222082437_AddDepartmentIdForeignKeys`
- **Primary & Foreign Keys (5-Level Hierarchy)**:
  - `IntermediateUnits.DioceseId -> Dioceses.Id` (`DeleteBehavior.Restrict`)
  - `Churches.DioceseId -> Dioceses.Id`
  - `Churches.IntermediateUnitId -> IntermediateUnits.Id` (`DeleteBehavior.SetNull`)
  - `ChurchDepartments.ChurchId -> Churches.Id` (`DeleteBehavior.Cascade`)
  - `Income.DepartmentId`, `Expense.DepartmentId`, `Budget.DepartmentId -> ChurchDepartments.Id` (`DeleteBehavior.SetNull`)
  - `UserPermissions.UserId -> Users.Id` (`DeleteBehavior.Cascade`)
- **Uniqueness & Duplicate Transaction Protection**:
  - `Users(Email)` unique index
  - `UserPermissions(UserId, Permission)` unique index
  - Filtered unique indexes (`[ClientTransactionId] IS NOT NULL`) on `(ChurchId, ClientTransactionId)` for `IncomeRecords`, `Expenses`, `MemberContributions`, and `Payments`
  - Filtered unique indexes on `Payments(ChurchId, ReferenceNumber)`, `Payments(ProviderEventId)`, and `Payments(ProviderTransactionId)`

---

## 2. Android Room Database & Offline Persistence (`AppDatabase.kt`, `SyncDao.kt`, `FinanceRepository.kt`)
- **Room Version**: `29` (`exportSchema = true`), using `@TypeConverters(MoneyTypeConverters::class)` (`BigDecimal` stored as exact `TEXT`).
- **Explicit Migration Chain**: `MIGRATION_25_26` -> `MIGRATION_26_27` -> `MIGRATION_27_28` -> `MIGRATION_28_29` (converts `payments.amount` and `payments.originalAmount` via `PRINTF('%.2f', ...)` to `TEXT` without data loss).
- **Production Safety**: `fallbackToDestructiveMigration()` is enabled only when `BuildConfig.DEBUG == true`.
- **Offline Queue Consistency**:
  - `FinanceRepository.addIncome`, `addExpense`, and `initiateGatewayPayment` insert the entity and its `SyncQueue` entry inside `db.withTransaction`.
  - `SyncQueue.isSynced` states: `0 = Pending`, `1 = Synced`, `2 = Failed Permanent` (preserving payload, `retryCount`, and `lastError` for manual inspection/retry via `retryFailedItem(id)`).
  - `SyncDao.removeByEntity("PAYMENT", localPaymentId)` deletes only the matching payment queue record upon confirmed server initiation.

---

## 3. Conclusion
No new EF Core or Room migration is required. Referential integrity, unique idempotency indexes, exact decimal storage, and offline-to-online reconciliation keys are consistent across backend and Android.
