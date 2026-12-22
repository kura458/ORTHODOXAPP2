# Phase 4 — Financial Accuracy and Data Integrity Audit (`AUDIT/16_PHASE_4_FINANCIAL_ACCURACY_AND_DATA_INTEGRITY_AUDIT.md`)

**Audit Date**: 2026-12-22  
**Branch**: `feature/ruhama-qa-rbac-migration-and-docs` (`b54729c` / `e94b0b1` + Phase 2–3 remediation)  
**Mode**: Read-only audit  

---

## 1. Status Matrix

| Area | Status | Evidence | Remaining risk |
| :--- | :--- | :--- | :--- |
| Android transaction amounts | **IMPLEMENTED AND VERIFIED** (core synced tables); **PARTIALLY IMPLEMENTED** (secondary local tables) | `Income.amount`, `Income.originalAmount`, `Expense.amount`, `Payment.amount`, `Payment.originalAmount` use `BigDecimal` (`MoneyTypeConverters`); `AddIncomeScreen`, `RecordIncomeScreen`, `RecordExpenseScreen` parse via `MoneyUtils` | Secondary local-only tables (`Account`, `Budget`, `Employee`, `Salary`, `Chure*`, `LedgerEntry`) still use `Double`; `GlobalPaymentScreen` converts from `Double` `enteredAmount` |
| Backend transaction amounts | **IMPLEMENTED AND VERIFIED** | All backend models/DTOs (`Income`, `Expense`, `Payment`, `Budget`, `MemberContribution`) use C# `decimal` / `decimal(18,2)` | None on core ledger |
| SQLite storage | **IMPLEMENTED AND VERIFIED** (synced tables) | `MoneyTypeConverters` stores `BigDecimal` as normalized 2-decimal `TEXT`; `MIGRATION_28_29` converts existing `REAL` columns via `PRINTF('%.2f', ...)` | Secondary local-only tables still use `REAL` |
| SQL Server storage | **IMPLEMENTED AND VERIFIED** | `[Column(TypeName = "decimal(18,2)")]` on amounts and `decimal(18,4)` on `Payment.ExchangeRate` | None |
| JSON serialization | **IMPLEMENTED AND VERIFIED** | ASP.NET Core `System.Text.Json` `decimal` ↔ Android Retrofit/Gson `BigDecimal` | None |
| Department attribution | **PARTIALLY IMPLEMENTED** | Structured `DepartmentId` FK on `Income`, `Expense`, `Budget`, `User` + backend validation + `ReportService` query | `SyncManager.syncIncome`/`syncExpense` and `FinanceRepository.addIncome`/`addExpense` do not forward `departmentId` yet |
| Financial calculations | **PARTIALLY IMPLEMENTED** | `GetApprovedTotals` filters `APPROVED` + `Currency` + `DepartmentId`; `ReportService` filters `APPROVED` | `BudgetService.GetBudgetVsActualAsync` uses legacy `"FINAL_APPROVED"`; `ReportService` sums across currencies without filtering |
| Payment idempotency | **IMPLEMENTED — FURTHER TESTING REQUIRED** | `Payment` has unique `(ChurchId, ClientTransactionId)` + `(ChurchId, ReferenceNumber)` + `ProviderEventId` indexes; `FinanceRepository` persists UUID before API call | `PaymentService.InitiatePaymentAsync` does not catch concurrent `DbUpdateException` on `(ChurchId, ClientTransactionId)` |
| Transaction consistency | **IMPLEMENTED AND VERIFIED** (workflow & `IdempotencyHelper`) | `ApprovalWorkflowService` & `IdempotencyHelper` wrap entity + `AuditLog` in DB transactions with `RowVersion` | `PaymentService.InitiatePaymentAsync` lacks `DbUpdateException` idempotency fallback |
| Financial audit trail | **IMPLEMENTED AND VERIFIED** | `AuditLogs` recorded on create, modify (`DRAFT`/`REJECTED` only), submit, approve, reject, audit, and payment initiate | `ReportService.GenerateReportAsync` still creates placeholder PDF `Document` URL |

---

## 2. Secondary Android `Double` Tables Classification

| Entity / Field (`Entities.kt`) | Classification | Justification |
| :--- | :--- | :--- |
| `Account.balance`, `Budget.amount`, `LedgerEntry.debit`/`credit`, `FinancialTransaction.amount` | **Financially critical — requires conversion** | Represents accounting balances/budgets in Room. |
| `Employee.salary`, `Salary.amount`, `SalaryPayment.amountPaid`, `SalaryLedgerEntry.debit`/`credit`/`balanceAfter` | **Financially critical — requires conversion** | Payroll ledger amounts. |
| `ChureGroup.contributionAmount`, `ChureMember.contributionAmount`, `ChurePayment.amount`, `ChurePayout.amount` | **Financially critical — requires conversion** | *Chure* mutual aid contributions/payouts (currently deferred module). |
| `ChurchAsset.value` | **Display / Valuation estimate** | Non-transactional asset valuation. |
| `Currency.rateToEtb` | **Multiplier — convert to `BigDecimal`** | Used to compute ETB equivalents. |
| `Church.latitude`, `Church.longitude` | **Non-financial** | GPS coordinates. |

---

## 3. Verified Findings

### Finding FIN-01 (HIGH) — `BudgetService.GetBudgetVsActualAsync` Queries Legacy `"FINAL_APPROVED"` and Ignores `DepartmentId`
- **File & Method**: `EOC-Finance-API/Services/BudgetService.cs` — `GetBudgetVsActualAsync` (lines 42–73).
- **Evidence**: Filters `e.Status == "FINAL_APPROVED"` instead of `TransactionStatuses.Approved` (`"APPROVED"`), and matches `e.Category == budget.Category` without checking `e.DepartmentId == budget.DepartmentId`.
- **Failure Scenario**: A church sets a monthly Maintenance budget of 5,000 ETB and approves a 2,000 ETB Maintenance expense (`Status = "APPROVED"`). `GetBudgetVsActualAsync` returns `ActualSpent = 0`.
- **Impact**: Budget utilization and over-budget alerts are silently wrong.
- **Recommended Fix**: Use `TransactionStatuses.Approved` and match `budget.DepartmentId` when set (`!budget.DepartmentId.HasValue || e.DepartmentId == budget.DepartmentId`).
- **Required Regression Test**: Unit/integration test with `APPROVED` expenses verifying accurate `ActualSpent`, `RemainingBalance`, and department budget isolation.

### Finding FIN-02 (HIGH) — `SyncManager` & `FinanceRepository` Omit `departmentId` When Syncing Offline Income/Expense
- **File & Method**: `app/src/main/java/com/example/orthodoxapp/data/repository/SyncManager.kt` (`syncIncome` lines 124–138, `syncExpense` lines 151–163) and `FinanceRepository.kt` (`addIncome`, `addExpense`).
- **Evidence**: `CreateIncomeRequestDto` and `CreateExpenseRequestDto` include `departmentId: Long?`, but `SyncManager` does not pass `income.departmentId` or `expense.departmentId`.
- **Failure Scenario**: A church-level treasurer records an offline income for Department 701 (`Income.departmentId = 701`). When synced, `departmentId` is sent as `null`.
- **Impact**: Loss of department attribution on offline-created records.
- **Recommended Fix**: Pass `departmentId = income.departmentId` / `expense.departmentId` in `SyncManager` and add optional `departmentId: Long? = null` to `FinanceRepository.addIncome`/`addExpense`.
- **Required Regression Test**: Android unit test verifying `SyncManager` forwards `departmentId` in `CreateIncomeRequestDto` and `CreateExpenseRequestDto`.

### Finding FIN-03 (MEDIUM) — `ReportService` Sums Across Currencies Without Currency Filtering or Conversion
- **File & Method**: `EOC-Finance-API/Services/ReportService.cs` — `GenerateChurchReportAsync` (lines 50–65) and `GenerateDepartmentReportAsync` (lines 115–128).
- **Evidence**: Sums `i.Amount` / `e.Amount` without filtering by `Currency` (unlike `FinancialController.GetApprovedTotals`, which filters `i.Currency == normalizedCurrency`).
- **Failure Scenario**: Church 10 has `100.00 USD` and `1,000.00 ETB` approved income; `GenerateChurchReportAsync` reports `TotalIncome = 1100.00`.
- **Impact**: Misleading multi-currency totals in hierarchy reports.
- **Recommended Fix**: Accept/filter by `currency` (default `"ETB"`) or normalize foreign currency records via `CurrencyService` before summing.
- **Required Regression Test**: Integration test with `ETB` and `USD` approved income verifying currency-isolated report totals.

### Finding FIN-04 (MEDIUM) — `PaymentService.InitiatePaymentAsync` Lacks Concurrent `DbUpdateException` Idempotency Fallback
- **File & Method**: `EOC-Finance-API/Services/PaymentService.cs` — `InitiatePaymentAsync` (lines 222–288).
- **Evidence**: Checks `FirstOrDefaultAsync` for `(ChurchId, ClientTransactionId)` before inserting, then calls `SaveChangesAsync()` directly without catching unique-index `DbUpdateException`.
- **Failure Scenario**: Two concurrent retries with the same `ClientTransactionId` pass the initial read simultaneously; one fails with HTTP `500` instead of returning the existing payment.
- **Impact**: Client retry receives `500` on race condition.
- **Recommended Fix**: Catch unique-constraint `DbUpdateException` (similar to `IdempotencyHelper`) and re-query the existing `Payment`.
- **Required Regression Test**: Concurrent `InitiatePaymentAsync` test with identical `ClientTransactionId`.

### Finding FIN-05 (MEDIUM) — `GlobalPaymentScreen.kt` Uses `Double` (`enteredAmount`) Before `BigDecimal` Conversion
- **File & Method**: `app/src/main/java/com/example/orthodoxapp/ui/GlobalPaymentScreen.kt:181`.
- **Evidence**: `originalAmount = java.math.BigDecimal.valueOf(enteredAmount)` converts from a `Double`.
- **Recommended Fix**: Parse `amountInput` directly with `MoneyUtils.parseExactOrNull`.
- **Required Regression Test**: Unit test for exact decimal parsing on `GlobalPaymentScreen` input.

### Finding FIN-06 (MEDIUM) — Secondary Local Room Tables Still Use `Double`
- **File**: `app/src/main/java/com/example/orthodoxapp/data/model/Entities.kt`.
- **Recommended Fix**: Migrate `Account`, `Budget`, `LedgerEntry`, `Employee`, `Salary*`, and `Chure*` tables to `BigDecimal` in a future Room migration when those modules are activated.

### Finding FIN-07 (INFORMATIONAL) — `ReportService.GenerateReportAsync` Stores Placeholder PDF URL
- **File & Method**: `EOC-Finance-API/Services/ReportService.cs:232-254`.
- **Evidence**: Writes `BlobStorageUrl = "https://api.tewahedo-finance.org/reports/{docId}.pdf"` without generating a physical PDF file. Documented as NOT IMPLEMENTED.
