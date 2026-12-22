# Tewahedo Connect — API Contract (`v1`)

Base URLs:
- Versioned: `/api/v1/...` (backward-compatible alias: `/api/...`)
- All endpoints require a valid `Authorization: Bearer <JWT>` header unless explicitly marked `[AllowAnonymous]`.

## Authentication (`/api/v1/auth`)

| Method | Route | Policy / Roles | Request DTO | Response |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/login` | `[AllowAnonymous]`, `[EnableRateLimiting("login")]` | `LoginDto` (`Email`, `Password`) | `200 AuthResponseDto` (`Token`, `User` incl. `Permissions`) / `401` / `429` |
| `POST` | `/api/v1/auth/accounts` | `MANAGE_USERS` + Admin scope | `CreateAccountDto` (7 core roles + `IntermediateUnitId`, `DepartmentId`) | `200 CreateAccountResponseDto` / `400 INVALID_ROLE_ID` / `403` |
| `POST` | `/api/v1/auth/users/{userId}/permissions/grant` | `MANAGE_USERS` + Admin scope | `PermissionChangeDto` | `200` / `400 INVALID_PERMISSION` / `403` |
| `POST` | `/api/v1/auth/users/{userId}/permissions/revoke` | `MANAGE_USERS` + Admin scope | `PermissionChangeDto` | `200` / `400 INVALID_PERMISSION` / `403` |

## Financial Ledger & Contributions (`/api/v1/financial`)

| Method | Route | Policy / Roles | Request / Query | Response / Error Codes |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/financial/income` | `VIEW_FINANCIAL_RECORDS` + scope | `status`, `category`, `departmentId`, `page`, `pageSize` | `200 List<Income>` / `403 DEPARTMENT_SCOPE_FORBIDDEN` |
| `POST` | `/api/v1/financial/income` | `RECORD_INCOME` (`TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN`) | `CreateIncomeRequest` (`DepartmentId`, `ClientTransactionId`) | `200 Income` / `400 INVALID_AMOUNT` or `INVALID_DEPARTMENT_ID` / `403` |
| `PUT` | `/api/v1/financial/income/{id}` | `EDIT_FINANCIAL_RECORDS` (`DRAFT`/`REJECTED` only) | `UpdateIncomeRequest` | `200 Income` / `403` / `409 INVALID_TRANSACTION_STATE` |
| `POST` | `/api/v1/financial/income/{id}/submit` | `TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN` | — | `200 Income` / `403` / `404` / `409 INVALID_TRANSACTION_STATE` |
| `POST` | `/api/v1/financial/income/{id}/approve` | `APPROVE_TRANSACTIONS` + scope | — | `200` / `403 SELF_APPROVAL_NOT_ALLOWED` or `PERMISSION_DENIED` / `409` |
| `POST` | `/api/v1/financial/income/{id}/reject` | `REJECT_TRANSACTIONS` + scope | `RejectRequest` (`Reason` required) | `200` / `400 REJECTION_REASON_REQUIRED` / `403` / `409` |
| `GET` | `/api/v1/financial/expenses` | `VIEW_FINANCIAL_RECORDS` + scope | `status`, `category`, `departmentId`, `page`, `pageSize` | `200 List<Expense>` / `403 DEPARTMENT_SCOPE_FORBIDDEN` |
| `POST` | `/api/v1/financial/expenses` | `RECORD_EXPENSE` (`TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN`) | `CreateExpenseRequest` (`DepartmentId`, `ClientTransactionId`) | `200 Expense` / `400` / `403` |
| `PUT` | `/api/v1/financial/expenses/{id}` | `EDIT_FINANCIAL_RECORDS` (`DRAFT`/`REJECTED` only) | `UpdateExpenseRequest` | `200 Expense` / `403` / `409 INVALID_TRANSACTION_STATE` |
| `POST` | `/api/v1/financial/expenses/{id}/submit` | `TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN` | — | `200 Expense` / `403` / `409` |
| `POST` | `/api/v1/financial/expenses/{id}/approve` | `APPROVE_TRANSACTIONS` + scope | — | `200` / `403` / `409` |
| `POST` | `/api/v1/financial/expenses/{id}/reject` | `REJECT_TRANSACTIONS` + scope | `RejectRequest` (`Reason` required) | `200` / `400` / `403` / `409` |
| `POST` | `/api/v1/financial/audit/{recordType}/{id}` | `AUDIT_FINANCES` + scope (`income`, `expense`, `contribution`) | `AuditTransactionRequest` (`Notes`) | `200` / `403 SELF_AUDIT_NOT_ALLOWED` or `PERMISSION_DENIED` |
| `GET` | `/api/v1/financial/contributions` | Authenticated (member sees own; staff scoped by church) | `status`, `memberId`, `page`, `pageSize` | `200 List<MemberContribution>` |
| `POST` | `/api/v1/financial/contributions` | `TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN` | `CreateContributionRequest` | `200 MemberContribution` / `400 INVALID_MEMBER` / `403` |
| `POST` | `/api/v1/financial/contributions/{id}/approve` | `APPROVE_TRANSACTIONS` + scope | — | `200` / `403` / `409` |
| `POST` | `/api/v1/financial/contributions/{id}/reject` | `REJECT_TRANSACTIONS` + scope | `RejectRequest` (`Reason` required) | `200` / `400` / `403` / `409` |
| `GET` | `/api/v1/financial/totals` | Authenticated (church/diocese scoped) | `currency` (default `ETB`) | `200 { currency, approvedIncome, approvedExpenses, approvedBalance }` |
| `GET` | `/api/v1/financial/audit-logs` | `VIEW_AUDIT_LOGS` (`FINANCIAL_CONTROLLER`, admins) | `page`, `pageSize` | `200 List<AuditLog>` / `403` |

## Reports, Payments, Backup & SignalR

| Method | Route | Policy / Roles | Notes |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/report/church/{churchId}` | `VIEW_FINANCIAL_REPORTS` + `CanReadChurchFinancialsAsync` | Rejects `MEMBER` (`403`) |
| `POST` | `/api/v1/report/generate` | `VIEW_FINANCIAL_REPORTS` + `CanReadChurchFinancialsAsync` | Rejects `MEMBER` (`403`) |
| `GET` | `/api/v1/report/church/{churchId}/summary` | `VIEW_FINANCIAL_REPORTS` + `CanReadChurchFinancialsAsync` | `period=ALL\|DAILY\|MONTHLY\|YEARLY` |
| `GET` | `/api/v1/report/church/{churchId}/export` | `VIEW_FINANCIAL_REPORTS` + `CanReadChurchFinancialsAsync` | Downloadable UTF-8 CSV (`text/csv`) |
| `GET` | `/api/v1/report/intermediate-unit/{unitId}/summary` | `CanAccessIntermediateUnitAsync` | 5-level unit aggregation |
| `GET` | `/api/v1/report/department/{departmentId}/summary` | `CanAccessDepartmentAsync` | Structured `DepartmentId` aggregation |
| `GET` | `/api/v1/report/diocese/{dioceseId}/summary` | `SYNOD_ADMIN` or assigned `DIOCESE_ADMIN` | Diocese aggregation |
| `GET` | `/api/v1/report/national/summary` | `SYNOD_ADMIN` | National Synod aggregation |
| `POST` | `/api/v1/payment/initiate` | Authenticated + church/member ownership | UUID `ClientTransactionId` idempotency |
| `POST` | `/api/v1/payment/process` | `TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN` | Scoped to `dto.ChurchId`; requires valid UUID `ClientTransactionId` (`400 INVALID_CLIENT_TRANSACTION_ID` if missing/invalid) |
| `GET` | `/api/v1/payment/verify/{receiptNumber}` | `[AllowAnonymous]` | HTML-encoded receipt verification |
| `POST` | `/api/v1/backup/create` | `SYNOD_ADMIN` + `MANAGE_ORGANIZATION` | 20-table encrypted backup |
| `WS` | `/liveDashboardHub` | `[Authorize]` | `JoinChurchGroup`, `JoinDioceseGroup`, `JoinNationalGroup` |

### Missing / Not Implemented Endpoints
- Server-side PDF report download (`/api/v1/report/.../pdf`) is not implemented (CSV export is implemented).
- JWT refresh token endpoint (`/api/v1/auth/refresh`) is not implemented.
