# Phase 10 — Class Demonstration Guide (`AUDIT/30_CLASS_DEMONSTRATION_GUIDE.md`)

**Date**: 2026-12-22  
**Project**: ORTHODOXAPP2 — EOTC Finance Management System  

---

## 1. Demo Environment & Setup
1. **Backend API (`EOC-Finance-API`)**:
   - Configure dev JWT key (only in local user-secrets):
     ```powershell
     dotnet user-secrets set "Jwt:Key" "ClassDemoLocalSigningKeyMinimum32Chars!" --project EOC-Finance-API/EOC-Finance-API.csproj
     ```
   - Apply migrations and start API:
     ```powershell
     dotnet ef database update --project EOC-Finance-API/EOC-Finance-API.csproj
     dotnet run --project EOC-Finance-API/EOC-Finance-API.csproj --urls "http://0.0.0.0:5000"
     ```
2. **Android Client (`app/`)**:
   - Run on Android Studio Emulator (`10.0.2.2:5000`) in `debug` build variant.
3. **Safe Synthetic Demo Accounts** (seeded in integration/demo environment — never reuse in production):
   - `synod@demo.local` (`SYNOD_ADMIN` — Holy Synod)
   - `diocese@demo.local` (`DIOCESE_ADMIN` — Addis Ababa Diocese)
   - `unit@demo.local` (`INTERMEDIATE_UNIT_ADMIN` — Bole Wereda Unit)
   - `church@demo.local` (`CHURCH_ADMIN` — St. Gabriel Church)
   - `treasurer@demo.local` (`TREASURER` — St. Gabriel Church)
   - `approver.fc@demo.local` (`FINANCIAL_CONTROLLER` + `APPROVE_TRANSACTIONS`)
   - `auditor.fc@demo.local` (`FINANCIAL_CONTROLLER` + `AUDIT_FINANCES`)
   - `member@demo.local` (`MEMBER`)

---

## 2. Architecture & Database Diagrams

```mermaid
flowchart LR
  A["Android App (Kotlin / Compose / Room v29)"] -->|"HTTPS REST /api/v1 + JWT"| B["ASP.NET Core 8 Web API"]
  A -.->|"WorkManager SyncWorker (UUID ClientTransactionId)"| B
  B -->|"EF Core 8"| C[("SQL Server / SQLite")]
  B <-->|"SignalR /liveDashboardHub"| A
```

```mermaid
erDiagram
  DIOCESE ||--o{ INTERMEDIATE_UNIT : contains
  DIOCESE ||--o{ CHURCH : contains
  INTERMEDIATE_UNIT ||--o{ CHURCH : groups
  CHURCH ||--o{ CHURCH_DEPARTMENT : contains
  CHURCH ||--o{ INCOME : records
  CHURCH ||--o{ EXPENSE : records
  CHURCH ||--o{ PAYMENT : processes
  CHURCH_DEPARTMENT ||--o{ INCOME : attributes
  CHURCH_DEPARTMENT ||--o{ EXPENSE : attributes
  USER ||--o{ USER_PERMISSION : holds
```

---

## 3. Repeatable 15-Step Class Demonstration Script
1. **Introduction**: Present problem statement (paper-based parish accounting, lack of hierarchy visibility, offline connectivity gaps) and 5-level EOTC hierarchy.
2. **Login**: Sign in as `treasurer@demo.local` on Android; show JWT session storage and automatic `SyncWorker` trigger.
3. **Dashboard**: Show church financial overview and role-aware navigation.
4. **Organizational Hierarchy**: Navigate Holy Synod -> Diocese -> Intermediate Unit -> Local Church -> Department.
5. **Seven Roles**: Show RBAC role list (`SYNOD_ADMIN` through `MEMBER`) and 13 database-backed permissions (`UserPermissions`).
6. **Access Restrictions**: Attempt cross-church or unpermitted action (e.g., `MEMBER` reading church ledger or `TREASURER` approving own entry) -> demonstrate HTTP `403` enforcement.
7. **Income**: Record synthetic ETB income (e.g., Tithe `500.00 ETB`) assigned to a Church Department (`DepartmentId`).
8. **Expenses**: Record synthetic expense (e.g., Maintenance `150.00 ETB`) and show `PENDING`/`SUBMITTED` state.
9. **Financial Authorization & Payments**: Sign in as `approver.fc@demo.local` to approve the treasurer's transaction; demonstrate `GlobalPaymentScreen` with exact `BigDecimal` input and UUID `ClientTransactionId` idempotency.
10. **Offline Operation**: Enable Airplane Mode on emulator; record an offline income entry and show it queued in `SyncScreen` (`Pending`).
11. **Synchronization**: Restore network; trigger/observe `SyncWorker` syncing queued item cleanly without duplicating records, and demonstrate safe non-secret error display if a record fails (`isSynced = 2`).
12. **Reports**: Open `ReportsScreen` (Daily/Monthly/Annual) and show church/department/diocese approved ETB totals.
13. **CSV Export**: Trigger `GET /api/v1/report/church/{churchId}/export` and show downloaded CSV with formula-injection protection.
14. **Security & Audit Trail**: Show `AuditLogScreen` / `GET /api/v1/financial/audit-logs` recording actor, action, timestamp, and separation of duties.
15. **Limitations & Future Work**: Explicitly state PDF binary rendering is not implemented (CSV is implemented), SQLCipher native encryption is deferred, and payment gateway callbacks use simulated/test verification.

---

## 4. Existing Screenshot & Test Evidence Inventory
- **Existing Android Screenshots (`image/`)**: 11 captured UI screenshots (`photo_2026-05-09_12-38-50.jpg` through `photo_2026-05-09_12-41-18.jpg`).
- **Automated Test Evidence**: 59/59 backend xUnit tests (`EOC-Finance-API.Tests`) + 22/22 Android JVM unit tests (`testDebugUnitTest`).
