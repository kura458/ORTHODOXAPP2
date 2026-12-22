# ORTHODOXAPP2 (Tewahedo Connect) — System Architecture

## Overview
**Tewahedo Connect (ORTHODOXAPP2)** is an **Android (Kotlin / Jetpack Compose) + ASP.NET Core 8 Web API** platform backed by **SQL Server** and **Room SQLite**. The backend API and SQL Server are the authoritative source of truth for users, permissions, approved balances, and audit logs.

```
+-----------------------------------------------------------------------------+
|                            LAYER 1: MOBILE CLIENT                           |
|      Android Application (Kotlin, Jetpack Compose, MVVM + Repository)       |
|   - Role-Aware UI (SecurityManager)   - Income / Expense / Contributions    |
|   - EncryptedSharedPreferences        - WorkManager SyncWorker              |
+-----------------------------------------------------------------------------+
                                      |
                        HTTPS / REST (/api/v1) / JWT
                                      v
+-----------------------------------------------------------------------------+
|                            LAYER 2: CENTRAL BACKEND                         |
|             ASP.NET Core 8 Web API (C#, Entity Framework Core 8)            |
|   - AuthService & Rate Limiting      - ChurchScopeService (Tenant Scope)    |
|   - FinancialController (DTOs, RowVersion, ClientTransactionId Idempotency) |
|   - BackgroundLogService (Channel)   - ProblemDetails Exception Handler     |
+-----------------------------------------------------------------------------+
                                      |
                                      v
+-----------------------------------------------------------------------------+
|                          LAYER 3: CENTRAL DATA                              |
|           Microsoft SQL Server (Authoritative Relational Database)          |
|   - Users, Dioceses, Churches, Income, Expenses, MemberContributions        |
|   - Append-Oriented AuditLogs & Operational SystemLogs                      |
+-----------------------------------------------------------------------------+
                                      ^
                                      | (WorkManager Sync + Idempotency)
+-----------------------------------------------------------------------------+
|                      LAYER 4: LOCAL ANDROID STORAGE                         |
|        Android Room SQLite v29 (MIGRATION_25_26..28_29, BigDecimal, Sync)   |
+-----------------------------------------------------------------------------+
```

## Five-Level Ecclesiastical Hierarchy
1. **Holy Synod** (`SYNOD_ADMIN`)
2. **Diocese** (`Dioceses`, `DIOCESE_ADMIN`)
3. **Intermediate Administrative Unit** (`IntermediateUnits`, `INTERMEDIATE_UNIT_ADMIN`)
4. **Local Church** (`Churches`, `CHURCH_ADMIN`, `TREASURER`, `FINANCIAL_CONTROLLER`, `MEMBER`)
5. **Church Department** (`ChurchDepartments`, structured `DepartmentId` FK on `Users`, `IncomeRecords`, `Expenses`, `Budgets`)

## Implementation Status
- **Implemented**: 5-level backend & Room schema, `BigDecimal` Room/DTO representation for synced financial transactions, `WorkManager` offline sync with UUID `ClientTransactionId`, 20-table encrypted backup/restore, and SignalR `/liveDashboardHub`.
- **Partially implemented**: Secondary local-only Room tables (`Account`, `Budget`, `Employee`, `Salary`, `ChureGroup`, `ChurchAsset`) still use `Double`; `DatabaseKeyManager` is not yet wired to SQLCipher in `AppDatabase`.
- **Not implemented**: Server-side PDF report rendering (CSV export is implemented).
- **Planned improvement**: Full SQLCipher integration and two-way delta sync for multi-device conflict resolution UI.
