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
|        Android Room SQLite v26 (MIGRATION_25_26, Local Drafts & Queue)      |
+-----------------------------------------------------------------------------+
```
