# GROUP 4 — EQUAL 3-MEMBER AGILE WORKFLOW & LECTURE COMPLIANCE GUIDE

---

## 📌 Official Lecture Directives & Equal Contribution Compliance

This document defines **Group 4's Equal 33.3% Contribution Model**, strictly adhering to the lecturer's directive for fair, balanced, and proportional team contributions:

1. **Equal 33.3% Work Distribution Across All 3 Members**:
   - **Member 1 (`kura458` — 33.3% Allocation)**: Core System Architecture, JWT Auth, 4-Tier RBAC Navigation Guards & Security Manager.
   - **Member 2 (`biniyamagegnehu` — 33.3% Allocation)**: Financial Ledger (Income/Expense), Multi-Currency Rate Engine, Multi-Stage Approvals & Offline Room Sync Queue.
   - **Member 3 (`Ruhama27` — 33.3% Allocation)**: Digitized *Chure* Mutual Aid Subsystem, SignalR Live Hub & Multilingual Localization Engine (15+ Languages).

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

## 1. Equal 3-Member Work Allocation & GitHub Contribution Matrix

```mermaid
pie title Group 4 Equal Work Allocation (33.3% Each)
    "kura458 (Architecture, Auth, 4-Tier RBAC Security)" : 33.3
    "biniyamagegnehu (Financial Ledger, Approvals, Offline Sync)" : 33.3
    "Ruhama27 (Digitized Chure, SignalR Hub, Localization)" : 33.3
```

| Member Username | Work % | Assigned Modules & Code Artifacts | Target Git Commits & PRs |
| :--- | :---: | :--- | :--- |
| **`kura458`** | **33.3%** | - System Architecture & Room/EF Core Schemas (`Entities.kt`, `AppDbContext.cs`)<br/>- 4-Tier RBAC & Security Guards (`ProtectedRoute.kt`, `NavGraph.kt`, `SecurityManager.kt`) | **7–10 Commits / 2 PRs** to `develop` |
| **`biniyamagegnehu`** | **33.3%** | - Income & Expense Ledger (`RecordIncomeScreen.kt`, `RecordExpenseScreen.kt`)<br/>- Multi-Currency Conversion Engine (`ExchangeRateApiService.kt`)<br/>- Multi-Stage Financial Approvals (`ApprovalsScreen.kt`)<br/>- Offline Room Sync Queue & Background Service (`SyncManager.kt`, `FinancialSyncService.kt`) | **7–10 Commits / 2 PRs** to `develop` |
| **`Ruhama27`** | **33.3%** | - Digitized *Chure* Group Setup & Rotation Payout Engine (`AddChureGroupScreen.kt`, `ChureScreen.kt`)<br/>- SignalR Live Dashboard Hub Connection (`SignalRManager.kt`, `LiveDashboardHub.cs`)<br/>- Multilingual Engine for 15+ Ethiopian Languages (`LanguageScreen.kt`, `Localization.kt`) | **7–10 Commits / 2 PRs** to `develop` |

---

## 2. Equal 5-Minute Video Demonstration Script (1.5 Mins Per Member)

- **0:00 - 0:30 (Team Introduction)**:
  - Joint introduction of Group 4 members (`kura458`, `biniyamagegnehu`, `Ruhama27` with **equal 33.3% contribution**) and project mission.
- **0:30 - 1:50 (`kura458` — Architecture & RBAC)**:
  - Demonstrates Synod vs Diocese vs Parish vs Member logins, 4-tier RBAC navigation guards, and security permission checks.
- **1:50 - 3:10 (`biniyamagegnehu` — Financial Ledger & Offline Sync)**:
  - Demonstrates foreign currency income entry (USD → ETB), multi-tier expense approvals, offline Room transaction entry, and automatic background sync.
- **3:10 - 4:30 (`Ruhama27` — Chure Mutual Aid & Live Hub)**:
  - Demonstrates digitized *Chure* group setup, member contribution tracking, rotation payout calculations, SignalR live hub updates, and 15+ Ethiopian language UI switching.
- **4:30 - 5:00 (Conclusion)**:
  - Joint conclusion, final release summary, and Q&A readiness.

---
*Group 4 — Equal 3-Member Agile & Lecture Compliance Guide for ORTHODOXAPP2.*
