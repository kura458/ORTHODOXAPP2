# Phase 4 — Financial Accuracy Remediation Report (`AUDIT/17_PHASE_4_FINANCIAL_ACCURACY_REMEDIATION_REPORT.md`)

**Date**: 2026-12-22  
**Branch**: `feature/ruhama-qa-rbac-migration-and-docs`  
**Base Commit (`HEAD`)**: `e94b0b14293697ddcb169e5fa45c2b03b3e86e3c`  
**Working Tree**: Uncommitted Phase 2–3 + Phase 4 remediation edits (24 tracked modified files + `AUDIT/`)  

---

## 1. `FIN-03` Verification — Currency Filtering in Reports
- **Intentional Exclusion of Other Currencies**: Yes. `ReportService.GenerateChurchReportAsync` and `GenerateDepartmentReportAsync` default `currency = "ETB"` (normalized uppercase) and filter `i.Currency == normalizedCurrency` and `e.Currency == normalizedCurrency`.
- **Separate Non-ETB Representation**: Foreign-currency reports are supported by passing `currency` (e.g., `"USD"`) to `GenerateChurchReportAsync(..., currency: "USD")` or `GenerateDepartmentReportAsync(..., currency: "USD")` (and `GET /api/v1/financial/totals?currency=USD`).
- **No Mixed-Currency Summation**: Confirmed — `GenerateChurchReportAsync` and `GenerateDepartmentReportAsync` never combine amounts across different currencies, and `GenerateIntermediateUnitReportAsync`, `GenerateDioceseReportAsync`, and `GenerateNationalReportAsync` all aggregate from `GenerateChurchReportAsync` (`ETB` default).

---

## 2. `FIN-02` Verification — End-to-End `departmentId` Flow
1. **Android Entity**: `Income.departmentId: Long?` and `Expense.departmentId: Long?` in `Entities.kt` (Room v29, `MIGRATION_28_29`).
2. **Repository**: `FinanceRepository.addIncome` and `addExpense` accept `departmentId: Long? = null` and persist it in Room + enqueue `SyncQueue`.
3. **Sync Manager**: `SyncManager.syncIncome` and `syncExpense` forward `departmentId = income.departmentId` / `expense.departmentId` in `CreateIncomeRequestDto` and `CreateExpenseRequestDto` (retried with the same `SyncQueue` item & `clientTransactionId`, preserving `departmentId` on retries).
4. **API & Backend Validation**: `FinancialController.RecordIncome` and `RecordExpense` call `ResolveAndValidateDepartmentAsync`:
   - Rejects cross-department attribution (`403 DEPARTMENT_SCOPE_FORBIDDEN`) if the caller has a `DepartmentId` claim and submits a different `DepartmentId`.
   - Verifies `ChurchDepartments` contains `DepartmentId` under `request.ChurchId` (`400 INVALID_DEPARTMENT_ID` otherwise).
   - Verifies `CanAccessDepartmentAsync` (`403 DEPARTMENT_SCOPE_FORBIDDEN`).
5. **Database Persistence**: Stored on `Income.DepartmentId` / `Expense.DepartmentId` with `SetNull` FK to `ChurchDepartments`.

---

## 3. `FIN-04` Verification — Concurrent Payment Idempotency
- `PaymentService.InitiatePaymentAsync` delegates persistence to `IdempotencyHelper.CreateAtomicWithIdempotencyAsync`.
- **Concurrent Requests**: Inside a relational DB transaction, `SaveChangesAsync` is attempted; on `DbUpdateException` matching `IdempotencyHelper.IsUniqueConstraintViolation` (SQL Server `2601`/`2627` or SQLite `19`), the transaction rolls back, the new `Payment` entity is detached, and `findExistingAsync()` returns the winning `Payment` for `(ChurchId, ClientTransactionId)`.
- **Unrelated Exceptions**: Non-unique-constraint `DbUpdateException`s do not match the `when (IsUniqueConstraintViolation(ex))` filter and are rethrown without swallowing.
- **No Duplicate Payments**: Enforced by both the `(ChurchId, ClientTransactionId)` unique filtered index in `AppDbContext` and `IdempotencyHelper`.

---

## 4. `FIN-07` & CSV Export Verification
- **PDF Generation**: Explicitly **NOT IMPLEMENTED** (`ReportService.GenerateReportAsync` creates `Document` metadata only; no fake PDF file download endpoint exists).
- **CSV Export**: `ReportController.ExportChurchSummaryCsv` (`GET /api/v1/report/church/{churchId}/export`) remains functional, enforcing `VIEW_FINANCIAL_REPORTS` and `CanReadChurchFinancialsAsync` and returning UTF-8 `text/csv`.

---

## 5. Finding, Implementation Evidence, and Test Evidence Matrix

| Finding | Status | Implementation Evidence | Test Evidence |
| :--- | :--- | :--- | :--- |
| **FIN-01** (Budget status & `DepartmentId`) | **Fixed & Verified** | `BudgetService.cs` (`TransactionStatuses.Approved`, `budget.DepartmentId` filter, `Amount > 0` guard) | **New**: `FIN01_FIN03_FIN04_BudgetDepartmentIsolation_CurrencyReportIsolation_AndConcurrentPaymentIdempotency` (56/56 backend pass) |
| **FIN-02** (Offline sync `departmentId`) | **Fixed & Verified** | `FinanceRepository.kt` (`departmentId` param), `SyncManager.kt` (`CreateIncomeRequestDto`/`CreateExpenseRequestDto` `departmentId`), `FinancialController.cs` (`ResolveAndValidateDepartmentAsync`) | **Updated**: `SyncExtendedUnitTest.syncIncome_reconcilesLocalStatusWithServerResponse_andRetains409Conflicts` (`capturedDepartmentId == 701L`); **Existing**: `DepartmentId_StructuredAttribution_EnforcesValidationScopeAndQueries` |
| **FIN-03** (Mixed-currency reports) | **Fixed & Verified** | `ReportService.cs` (`currency = "ETB"` filter + exact `decimal` `.Sum()`) | **New**: `FIN01_FIN03_FIN04_BudgetDepartmentIsolation_CurrencyReportIsolation_AndConcurrentPaymentIdempotency` (`etbChurchReport = 1000m`, `usdDeptReport = 250m`) |
| **FIN-04** (Concurrent payment idempotency) | **Fixed & Verified** | `PaymentService.cs` (`IdempotencyHelper.CreateAtomicWithIdempotencyAsync` + `(ChurchId, ClientTransactionId)` lookup) | **New**: `FIN01_FIN03_FIN04_...` (same UUID same church -> same `PaymentId`; same UUID different church -> distinct `PaymentId`; 2 rows total); **Existing**: `PaymentWorkflow_PersistedUuidIdempotency_PreventsDuplicatePayments` |
| **FIN-05** (`GlobalPaymentScreen` exact parsing) | **Fixed & Verified** | `GlobalPaymentScreen.kt` (`MoneyUtils.parseExactOrNull`, `MoneyUtils.formatBigDecimal`) | **New**: `ValidationUnitTest.moneyUtils_parseExactOrNull_handlesPrecisionAndInvalidInputs` (`testDebugUnitTest` BUILD SUCCESSFUL) |
| **FIN-07** (PDF generation) | **Documented NOT IMPLEMENTED** | `ReportService.cs`, `ReportController.cs` (CSV export functional) | **Existing**: `ReportExport_ReturnsCsvForAuthorizedStaff_AndForbidsCrossScope` |
