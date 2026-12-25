# Mobile Screen Inventory (`ORTHODOXAPP2`)

**Total `*Screen.kt` files found:** 46 (`35` wired in `NavGraph.kt`, `11` unwired/orphan).

## 1. Member Screens (SRS Sec 12.1)

| SRS Screen | Actual Screen / File Path | ViewModel / Repo / API | Required Role | Status | Bugs / Missing / SRS Compliance |
|---|---|---|---|---|---|
| Welcome | `SplashScreen` (`ui/SplashScreen.kt`) | `NavGraph` | Public | **IMPLEMENTED** | Dual-entry Staff Login + Member Login + Register as Member. |
| Registration | `RegistrationScreen` (`ui/RegistrationScreen.kt`) | `FinancialViewModel` / `FinanceRepository` / `GET v1/auth/public-churches`, `POST v1/auth/register-member` | Public (MEMBER only) | **PARTIALLY_IMPLEMENTED** | Direct `PENDING_VERIFICATION` works in code/tests; **not yet verified on live SQL Server/phone UI**. |
| Login | `LoginScreen` (`ui/LoginScreen.kt`) | `FinancialViewModel` / `FinanceRepository` / `POST v1/auth/login` | Public | **PARTIALLY_IMPLEMENTED** | `FinanceRepository.login` drops `permissions` and `403` error body message. |
| Member Dashboard | `DashboardScreen` (`ui/DashboardScreen.kt`) | `FinancialViewModel` | `MEMBER` | **IMPLEMENTED** | Needs live UI verification after member approval. |
| Make Contribution / Payment Method | `GlobalPaymentScreen` (`ui/GlobalPaymentScreen.kt`) | `FinancialViewModel` / `v1/payment/*` | `MEMBER`, `CASHIER` | **PARTIALLY_IMPLEMENTED** | Uses local payment simulation; no real Telebirr/Bank server verification. |
| Contribution History | `TransactionsListScreen` (`ui/TransactionsListScreen.kt`) | `FinancialViewModel` | `MEMBER`, Staff | **PARTIALLY_IMPLEMENTED** | Shared list; lacks dedicated Member-only contribution filter & rejection reason banner. |
| Receipt | `TransactionReceiptScreen` (`ui/TransactionReceiptScreen.kt`) | `FinancialViewModel` | `MEMBER`, Staff | **PARTIALLY_IMPLEMENTED** | Does not clearly separate Provisional Offline Acknowledgment vs Official Server-Approved Receipt. |
| Profile | `ProfileScreen` (`ui/ProfileScreen.kt`) | `FinancialViewModel` / `PUT v1/auth/profile` | All | **IMPLEMENTED** | Displays role & organization scope; logout clears session. |
| Notifications | `NotificationsScreen` (`ui/NotificationsScreen.kt`) | `FinancialViewModel` | All | **PARTIALLY_IMPLEMENTED** | Reads local Room notifications; needs server notification sync. |

## 2. Staff Screens (SRS Sec 12.2)

| SRS Screen | Actual Screen / File Path | Required Role | Status | Bugs / Missing / SRS Compliance |
|---|---|---|---|---|
| Staff Login | `LoginScreen` (`ui/LoginScreen.kt`) | Staff | **PARTIALLY_IMPLEMENTED** | Shares screen with Member Login; `403` body message & `permissions` missing in `FinanceRepository.login`. |
| Staff Dashboards | `AdminDashboardScreen`, `DioceseDashboardScreen`, `HierarchyTreeViewScreen`, `ChurchDashboardScreen` | `ADMIN`, `CASHIER` | **PARTIALLY_IMPLEMENTED** | 4-level routing wired; Woreda & Patriarchate headers updated; **requires live device UI verification**. |
| Organization Overview | `OrganizationManagementScreen`, `AddOrganizationScreen` | `ADMIN` | **PARTIALLY_IMPLEMENTED** | `Dioceses`, `Woredas`, `Churches` tabs wired; Woreda edit/create polish needed. |
| Member Management | `MemberManagementScreen`, `UsersScreen` (`Pending` tab) | `ADMIN` | **PARTIALLY_IMPLEMENTED** | Approve/Reject pending members wired; pending live SQL Server columns. |
| Income Management | `IncomeScreen`, `RecordIncomeScreen` | `ADMIN`, `CASHIER`, `CONTROLLER` | **IMPLEMENTED** | Missing SRS `Verified` state display (Phase 2). |
| Expense Management | `ExpenseScreen`, `RecordExpenseScreen` | `ADMIN`, `CASHIER`, `CONTROLLER` | **PARTIALLY_IMPLEMENTED** | Missing `Verified -> Approved -> Paid` distinction & `PaidBy/PaidDate` (Phase 2). |
| Payment Verification | — | `CONTROLLER`, `ADMIN` | **MISSING** | No dedicated Telebirr/Bank verification screen. |
| Approval Requests | `ApprovalsScreen` (`ui/ApprovalsScreen.kt`) | `ADMIN`, `CONTROLLER` | **PARTIALLY_IMPLEMENTED** | Currently single-step `Approve`/`Reject`; missing `Verify` & `Return for Correction` (Phase 2). |
| Fund Transfer | — | `CASHIER`, `CONTROLLER`, `ADMIN` | **MISSING** | Planned for Phase 3 (`FR-07`). |
| In-kind Donation | — | `CASHIER`, `CONTROLLER`, `ADMIN` | **MISSING** | Planned for Phase 3 (`FR-09`). |
| Asset Management | `AssetsScreen` (`ui/AssetsScreen.kt`) | `ADMIN` | **PARTIALLY_IMPLEMENTED** | Basic asset list; not linked to In-kind Donations. |
| Budget Management | — | `ADMIN`, `CASHIER` | **MISSING** | Room/Backend `Budget` model exists; no Android Budget screen or over-budget warning. |
| Reports | `ReportsScreen` (`ui/ReportsScreen.kt`) | `ADMIN`, `CASHIER`, `CONTROLLER` | **PARTIALLY_IMPLEMENTED** | Basic report & CSV/PDF export; missing National Consolidated, Fund Transfer, In-kind, Budget Utilization reports. |
| Audit Logs | `AuditLogScreen` (`ui/AuditLogScreen.kt`) | `ADMIN`, `CONTROLLER` | **PARTIALLY_IMPLEMENTED** | Shows local audit logs; needs full server-synced audit filter by org/entity. |
| Offline Sync Status | `SyncScreen` (`ui/SyncScreen.kt`) | Staff | **BROKEN / UNWIRED** | File exists but **not wired in `NavGraph.kt`** (`InNavGraph=False`). |
| User & Role Management | `UsersScreen` (`ui/UsersScreen.kt`) | `ADMIN` | **PARTIALLY_IMPLEMENTED** | Directory + Pending Members + Password Reset; `AddUserDialog` lacks Phone field & `Screen.Roles` route is missing. |

## 3. Unwired / Legacy Duplicate Screens (`InNavGraph=False`)
`AccountantDashboardScreen.kt`, `AccountsScreen.kt`, `AddChureGroupScreen.kt`, `AddIncomeScreen.kt`, `AdvancedAnalyticsScreen.kt`, `AnalyticsScreen.kt`, `AuditorDashboardScreen.kt`, `MoreScreen.kt`, `SalaryManagementScreen.kt`, `SyncScreen.kt`, `TransactionDetailsScreen.kt`.
