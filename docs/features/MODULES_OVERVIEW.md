# System Modules Overview

## Implemented & Verified (Graduation MVP)
1. **Authentication & 6-Role RBAC**: Server-verified JWT tokens (`AuthService`, `AppRoles`), login IP rate limiting (`429`), login audit events, and `ChurchScopeService` tenant isolation across `SYNOD_ADMIN`, `DIOCESE_ADMIN`, `CHURCH_ADMIN`, `TREASURER`, `APPROVER`, `AUDITOR`, and `MEMBER`.
2. **Financial Ledger & Member Contributions**: Typed request DTOs (`CreateIncomeRequest`, `CreateExpenseRequest`, `CreateContributionRequest`), `decimal(18,2)` precision, `RowVersion` optimistic concurrency, and `ClientTransactionId` idempotency.
3. **Approval Workflow & Separation of Duties**: `DRAFT` → `SUBMITTED` → `APPROVED` / `REJECTED` state machine with mandatory rejection reasons and creator/approver separation.
4. **Approved Totals & Audit History**: Server-calculated approved totals (`GET /api/v1/financial/totals`) excluding pending/rejected items, plus church-scoped `GET /api/v1/financial/audit-logs`.
5. **Durable Offline Sync & Room Migrations**: Room v26 with explicit non-destructive `MIGRATION_25_26`, `WorkManager` (`SyncWorker`) with `CONNECTED` constraints and exponential backoff, and explicit `INCOME` / `EXPENSE` / `PAYMENT` handlers in `SyncManager`.
6. **Client Security & Localization Foundation**: Keystore-backed `EncryptedSharedPreferences`, HTTPS-only release transport, R8 release builds, user-friendly `ErrorHandler` mapping, and English + Amharic (`values-am`) string resources.

## Planned / Future Production Scope
- **Digitized *Chure* Mutual Aid**: Deferred pending church stakeholder validation.
- **National Synod Analytics & SignalR Live Expansion**: Post-MVP production rollout.
- **15+ Ethiopian Languages, Biometric/2FA & Full Two-Way Multi-Device Sync**: Future phases after real-device MVP validation.
