# Tewahedo Connect — API Contract (`v1`)

Base URLs:
- Versioned: `/api/v1/...` (backward-compatible alias: `/api/...`)
- All endpoints require a valid `Authorization: Bearer <JWT>` header unless explicitly marked `[AllowAnonymous]`.

## Authentication (`/api/v1/auth`)

| Method | Route | Policy / Roles | Request DTO | Response |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/login` | `[AllowAnonymous]`, `[EnableRateLimiting("login")]` | `LoginDto` (`Email`, `Password`) | `200 AuthResponseDto` (`Token`, `User`) / `401` / `429` |

## Financial Ledger & Contributions (`/api/v1/financial`)

| Method | Route | Policy / Roles | Request / Query | Response / Error Codes |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/financial/income` | Authenticated (church/diocese scoped) | `status`, `category`, `page`, `pageSize` | `200 List<Income>` |
| `POST` | `/api/v1/financial/income` | `TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN` | `CreateIncomeRequest` (with optional `ClientTransactionId`) | `200 Income` / `400 INVALID_AMOUNT` / `403 CHURCH_SCOPE_FORBIDDEN` |
| `POST` | `/api/v1/financial/income/{id}/submit` | `TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN` | — | `200 Income` / `403` / `404` / `409 INVALID_TRANSACTION_STATE` |
| `POST` | `/api/v1/financial/income/{id}/approve` | `APPROVER`, `CHURCH_ADMIN`, `DIOCESE_ADMIN`, `SYNOD_ADMIN` | — | `200` / `403 SELF_APPROVAL_NOT_ALLOWED` / `409 INVALID_TRANSACTION_STATE` or `CONCURRENT_MODIFICATION` |
| `POST` | `/api/v1/financial/income/{id}/reject` | `APPROVER`, `CHURCH_ADMIN`, `DIOCESE_ADMIN`, `SYNOD_ADMIN` | `RejectRequest` (`Reason` required) | `200` / `400 REJECTION_REASON_REQUIRED` / `403` / `409` |
| `GET` | `/api/v1/financial/expenses` | Authenticated (church/diocese scoped) | `status`, `category`, `page`, `pageSize` | `200 List<Expense>` |
| `POST` | `/api/v1/financial/expenses` | `TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN` | `CreateExpenseRequest` (with optional `ClientTransactionId`) | `200 Expense` / `400` / `403` |
| `POST` | `/api/v1/financial/expenses/{id}/submit` | `TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN` | — | `200 Expense` / `403` / `409` |
| `POST` | `/api/v1/financial/expenses/{id}/approve` | `APPROVER`, `CHURCH_ADMIN`, `DIOCESE_ADMIN`, `SYNOD_ADMIN` | — | `200` / `403` / `409` |
| `POST` | `/api/v1/financial/expenses/{id}/reject` | `APPROVER`, `CHURCH_ADMIN`, `DIOCESE_ADMIN`, `SYNOD_ADMIN` | `RejectRequest` (`Reason` required) | `200` / `400` / `403` / `409` |
| `GET` | `/api/v1/financial/contributions` | Authenticated (member sees own; staff scoped by church) | `status`, `memberId`, `page`, `pageSize` | `200 List<MemberContribution>` |
| `POST` | `/api/v1/financial/contributions` | `TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN` | `CreateContributionRequest` | `200 MemberContribution` / `400 INVALID_MEMBER` / `403` |
| `POST` | `/api/v1/financial/contributions/{id}/approve` | `APPROVER`, `CHURCH_ADMIN`, `DIOCESE_ADMIN`, `SYNOD_ADMIN` | — | `200` / `403` / `409` |
| `POST` | `/api/v1/financial/contributions/{id}/reject` | `APPROVER`, `CHURCH_ADMIN`, `DIOCESE_ADMIN`, `SYNOD_ADMIN` | `RejectRequest` (`Reason` required) | `200` / `400` / `403` / `409` |
| `GET` | `/api/v1/financial/totals` | Authenticated (church/diocese scoped) | `currency` (default `ETB`) | `200 { currency, approvedIncome, approvedExpenses, approvedBalance }` |
| `GET` | `/api/v1/financial/audit-logs` | `AUDITOR`, `CHURCH_ADMIN`, `DIOCESE_ADMIN`, `SYNOD_ADMIN` | `page`, `pageSize` | `200 List<AuditLog>` / `403` |

## Reports & Payments

| Method | Route | Policy / Roles | Notes |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/report/church/{churchId}` | Authenticated + `ChurchScopeService` | Scoped to caller's church/diocese |
| `POST` | `/api/v1/report/generate` | Authenticated + `ChurchScopeService` | Scoped to caller's church/diocese |
| `POST` | `/api/v1/payment/process` | `TREASURER`, `CHURCH_ADMIN`, `SYNOD_ADMIN` | Scoped to `dto.ChurchId` |
| `GET` | `/api/v1/payment/verify/{receiptNumber}` | `[AllowAnonymous]` | HTML-encoded receipt verification |
