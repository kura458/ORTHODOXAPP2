# GROUP 4 — TEAM AGILE WORKFLOW & LECTURE COMPLIANCE GUIDE

---

## 📌 Official Lecture Directives & Equal Contribution Compliance

This document defines **Group 4's Equal Contribution Model**, strictly adhering to the lecturer's directive for fair, balanced, and proportional team contributions:

1. **Team Work Distribution (Kura, Biniyam & Ruhama)**:
   - **Kura (`kura458`)**: Core System Architecture, JWT Auth, 6-Role RBAC, Church/Diocese Scoping & Release Security.
   - **Biniyam (`biniyamagegnehu`)**: Financial Ledger (Income/Expense/Contributions), Multi-Stage Approvals, Concurrency & Offline WorkManager Sync.
   - **Ruhama (`Ruhama27`)**: Automated API/Android Testing, QA, Repository Cleanup & Multilingual Localization (`values-am`).

2. **Instructor Collaborators**:
   - Repository collaborators added: `@DbuWo1919` and `@esti-tech`.
   - GitHub Issues enabled for task tracking, progress reviews, and tagging instructors for assistance.

3. **Code Maintenance & Sustainability Over Bloat**:
   - Focus strictly on improving, refactoring, and maintaining existing codebase assets in **ORTHODOXAPP2**.

4. **Standard Git Branching & PR Workflow (`main` → `develop` → `feature/*`)**:
   - `main`: Production-ready, stable codebase.
   - `develop`: Integration branch for ongoing development and PR merges.
   - `feature/*`: Individual feature branches created from `develop`.

---

## 1. Team Work & GitHub Contribution Matrix

| Team Member | Assigned Modules & Code Artifacts | Target Git Commits & PRs |
| :--- | :--- | :--- |
| **Kura (`kura458`)** | - System Architecture & Room/EF Core Schemas (`Entities.kt`, `AppDbContext.cs`)<br/>- 6-Role RBAC & Security Guards (`ProtectedRoute.kt`, `NavGraph.kt`, `SecurityManager.kt`, `ChurchScopeService.cs`) | **Commits & PRs** to `develop` / `main` |
| **Biniyam (`biniyamagegnehu`)** | - Income & Expense Ledger (`RecordIncomeScreen.kt`, `RecordExpenseScreen.kt`, `FinancialController.cs`)<br/>- Multi-Currency Conversion Engine (`ExchangeRateApiService.kt`)<br/>- Multi-Stage Financial Approvals (`ApprovalsScreen.kt`)<br/>- Offline Room Sync Queue & WorkManager (`SyncManager.kt`, `SyncWorker.kt`, `FinancialSyncService.kt`) | **Commits & PRs** to `develop` / `main` |
| **Ruhama (`Ruhama27`)** | - Automated API & Android Tests (`EOC-Finance-API.Tests`, `AuthViewModelUnitTest.kt`, `RoomMigrationTest.kt`)<br/>- SignalR Live Dashboard Hub Connection (`SignalRManager.kt`, `LiveDashboardHub.cs`)<br/>- Multilingual Engine & Localization (`LanguageScreen.kt`, `Localization.kt`, `values-am/strings.xml`) | **Commits & PRs** to `develop` / `main` |

---

## 2. Equal 5-Minute Video Demonstration Script (1.5 Mins Per Member)

- **0:00 - 0:30 (Team Introduction)**:
  - Joint introduction of Group 4 members (Kura, Biniyam, Ruhama) and project mission.
- **0:30 - 1:50 (Kura — Architecture & RBAC)**:
  - Demonstrates Synod vs Diocese vs Parish vs Member logins, role-based navigation guards, and security permission checks.
- **1:50 - 3:10 (Biniyam — Financial Ledger & Offline Sync)**:
  - Demonstrates foreign currency income entry (USD → ETB), multi-tier expense approvals, offline Room transaction entry, and automatic background sync.
- **3:10 - 4:30 (Ruhama — Testing, QA & Localization)**:
  - Demonstrates automated test verification, live dashboard updates, and English/Amharic UI switching.
- **4:30 - 5:00 (Conclusion)**:
  - Joint conclusion, final release summary, and Q&A readiness.

---
*Group 4 — Equal 3-Member Agile & Lecture Compliance Guide for ORTHODOXAPP2.*
