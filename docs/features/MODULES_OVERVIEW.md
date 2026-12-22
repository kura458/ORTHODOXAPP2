# System Modules Overview

## Implemented
1. **Authentication & 7-Role RBAC + Permissions**: Server-verified JWT tokens (`AuthService`, `AppRoles`), 13 centralized permissions (`AppPermissions`, `UserPermissions`), login IP rate limiting (`429`), and `ChurchScopeService` isolation across `SYNOD_ADMIN`, `DIOCESE_ADMIN`, `INTERMEDIATE_UNIT_ADMIN`, `CHURCH_ADMIN`, `TREASURER`, `FINANCIAL_CONTROLLER`, and `MEMBER`.
2. **5-Level Hierarchy & Department Attribution**: `Diocese` → `IntermediateUnit` → `Church` → `ChurchDepartment` models with structured `DepartmentId` foreign keys on `Income`, `Expense`, and `Budget`.
3. **Financial Ledger & Separation of Duties**: `DRAFT` → `SUBMITTED` → `APPROVED` / `REJECTED` workflow, `DRAFT`/`REJECTED`-only authorized editing, `POST /api/v1/financial/audit/{type}/{id}` blocking self-audit/approver-audit, `decimal(18,2)` backend precision, and Android `BigDecimal` storage/DTOs for synced transactions.
4. **Reports, Export & Backup/Restore**: Scoped daily/monthly/yearly/department/hierarchy summaries, CSV export (`/api/v1/report/church/{churchId}/export`), and 20-table encrypted JSON backup/restore (`BackupService`).
5. **Durable Offline Sync & Notifications**: Room v29 (`MIGRATION_25_26` through `MIGRATION_28_29`), `WorkManager` (`SyncWorker`) with UUID `ClientTransactionId` idempotency, `SYNC_FAILURE` notifications, and SignalR `/liveDashboardHub`.

## Partially Implemented
- **Android Hierarchy & Department UI**: Room/API models support `IntermediateUnit` and `ChurchDepartment`, but full Android UI forms for managing intermediate units/departments are incomplete.
- **Secondary Room Tables**: Local-only tables (`Account`, `Budget`, `Employee`, `Salary`, `ChureGroup`, `ChurchAsset`) still use `Double`.
- **SQLCipher Integration**: `DatabaseKeyManager` is present but not wired into `AppDatabase`.

## Not Implemented
- **Downloadable PDF Report Files**: CSV export is implemented; PDF generation is not implemented.

## Planned Improvements
- **Digitized *Chure* Mutual Aid & National Analytics**: Deferred pending church stakeholder validation.
- **15+ Ethiopian Languages, Biometric/2FA & Full SQLCipher Room Encryption**: Planned for post-MVP rollout.
