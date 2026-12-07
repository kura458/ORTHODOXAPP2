# GROUP 4 — EQUAL 3-MEMBER AGILE WORKFLOW & LECTURE COMPLIANCE GUIDE

---

## 📌 Official Lecture Directives & Equal Contribution Compliance

This document defines **Group 4's Equal 33.3% Contribution Model**, strictly adhering to the lecturer's directive for fair, balanced, and proportional team contributions:

1. **Equal 33.3% Work Distribution Across All 3 Members**:
   - **Member 1 (33.3% Allocation)**: Core System Architecture, JWT Auth, 4-Tier RBAC Navigation Guards & Security Manager.
   - **Member 2 (33.3% Allocation)**: Financial Ledger (Income/Expense), Multi-Currency Rate Engine, Multi-Stage Approvals & Offline Room Sync Queue.
   - **Member 3 (33.3% Allocation)**: Digitized *Chure* Mutual Aid Subsystem, SignalR Live Hub & Multilingual Localization Engine (15+ Languages).

2. **Code Maintenance & Sustainability Over Bloat**:
   - Focus strictly on improving, refactoring, and maintaining existing codebase assets in **ORTHODOXAPP2**.
   - Avoid creating synthetic, bloated, or redundant code generation.

3. **Standard Git Branching & PR Workflow (`main` → `develop` → `feature/*`)**:
   - `main`: Production-ready, stable codebase.
   - `develop`: Integration branch for ongoing development and PR merges.
   - `feature/*`: Individual feature branches created from `develop`.
   - All merges to `develop` require Pull Request (PR) review, testing, and conflict resolution by the assigned student.

4. **GitHub Issues Enabled**:
   - GitHub Issues enabled on the repository for task coordination, bug tracking, code reviews, and lecturer communication.

---

## 1. Equal 3-Member Work Allocation & GitHub Contribution Matrix

```mermaid
pie title Group 4 Equal Work Allocation (33.3% Each)
    "Member 1 (Architecture, Auth, 4-Tier RBAC Security)" : 33.3
    "Member 2 (Financial Ledger, Approvals, Offline Sync)" : 33.3
    "Member 3 (Digitized Chure, SignalR Hub, Localization)" : 33.3
```

| Member | Work % | Assigned Modules & Code Artifacts | Target Git Commits & PRs |
| :--- | :---: | :--- | :--- |
| **Member 1** | **33.3%** | - System Architecture & Room/EF Core Schemas (`Entities.kt`, `AppDbContext.cs`)<br/>- 4-Tier RBAC & Security Guards (`ProtectedRoute.kt`, `NavGraph.kt`, `SecurityManager.kt`) | **7–10 Commits / 2 PRs** to `develop` |
| **Member 2** | **33.3%** | - Income & Expense Ledger (`RecordIncomeScreen.kt`, `RecordExpenseScreen.kt`)<br/>- Multi-Currency Conversion Engine (`ExchangeRateApiService.kt`)<br/>- Multi-Stage Financial Approvals (`ApprovalsScreen.kt`)<br/>- Offline Room Sync Queue & Background Service (`SyncManager.kt`, `FinancialSyncService.kt`) | **7–10 Commits / 2 PRs** to `develop` |
| **Member 3** | **33.3%** | - Digitized *Chure* Group Setup & Rotation Payout Engine (`AddChureGroupScreen.kt`, `ChureScreen.kt`)<br/>- SignalR Live Dashboard Hub Connection (`SignalRManager.kt`, `LiveDashboardHub.cs`)<br/>- Multilingual Engine for 15+ Ethiopian Languages (`LanguageScreen.kt`, `Localization.kt`) | **7–10 Commits / 2 PRs** to `develop` |

---

## 2. Equal Agile Sprint Schedule (Days 1 – 15)

| Sprint Cycle | Focus & Member Ownership | Deliverables & Progress Check Points |
| :--- | :--- | :--- |
| **Sprint 1 (Days 1–4)** | **Architecture, RBAC & Security**<br/>*(Member 1 Lead)* | - Audit Room & EF DB Schemas (`Entities.kt`).<br/>- Test 4-tier RBAC login routing for Synod, Diocese, Parish, Member.<br/>- **Progress Check 1**: Code review on RBAC & DB seeds. |
| **Sprint 2 (Days 5–8)** | **Ledger, Approvals & Offline Sync**<br/>*(Member 2 Lead)* | - Income & Expense entry with multi-currency conversion.<br/>- Approve and Reject actions in `ApprovalsScreen.kt`.<br/>- Offline Room SQLite caching & sync queue test.<br/>- **Progress Check 2**: Code review on financial workflows & sync. |
| **Sprint 3 (Days 9–12)** | **Chure, SignalR Hub & Localization**<br/>*(Member 3 Lead)* | - Digitized *Chure* group creation, payments, and rotation payouts.<br/>- SignalR WebSockets live hub integration.<br/>- 15+ Ethiopian native languages string resolution.<br/>- **Progress Check 3**: Code review on *Chure* & multilingual UI. |
| **Sprint 4 (Days 13–15)** | **Integration, Video Demo & Release**<br/>*(Equal Team Effort)* | - Complete system testing and performance optimization.<br/>- Equal 3-member recording of 5-minute video demonstration.<br/>- Finalize release APK (`app-release.apk`) & presentation deck.<br/>- **Final Defense**: Presentation & live project demo. |

---

## 3. GitHub Repository Branching Strategy

1. **`main` Branch**: Stable production release.
2. **`develop` Branch**: Shared integration branch for 3–4 day progress check code reviews.
3. **3 Equal Feature Branches**:
   - `feature/member1-rbac-auth` (Member 1)
   - `feature/member2-ledger-sync` (Member 2)
   - `feature/member3-chure-localization` (Member 3)

---

## 4. Equal 5-Minute Video Demonstration Script (1.5 Mins Per Member)

- **0:00 - 0:30 (Team Introduction)**:
  - Joint introduction of Group 4 members (3-member team with **equal 33.3% contribution**) and project mission.
- **0:30 - 1:50 (Member 1 — Architecture & RBAC)**:
  - Demonstrates Synod vs Diocese vs Parish vs Member logins, 4-tier RBAC navigation guards, and security permission checks.
- **1:50 - 3:10 (Member 2 — Financial Ledger & Offline Sync)**:
  - Demonstrates foreign currency income entry (USD → ETB), multi-tier expense approvals, offline Room transaction entry, and automatic background sync.
- **3:10 - 4:30 (Member 3 — Chure Mutual Aid & Live Hub)**:
  - Demonstrates digitized *Chure* group setup, member contribution tracking, rotation payout calculations, SignalR live hub updates, and 15+ Ethiopian language UI switching.
- **4:30 - 5:00 (Conclusion)**:
  - Joint conclusion, final release summary, and Q&A readiness.

---
*Group 4 — Equal 3-Member Agile & Lecture Compliance Guide for ORTHODOXAPP2.*
