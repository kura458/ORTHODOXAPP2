# GROUP 4 — 3-MEMBER AGILE WORKFLOW & LECTURE COMPLIANCE GUIDE

---

## 📌 Official Lecture Directives & Compliance Strategy

This document defines Group 4's adherence to the lecturer's mandatory directives:

1. **Code Maintenance & Product Sustainability Over Bloat**:
   - Focus strictly on improving, refactoring, and maintaining the existing **ORTHODOXAPP2** codebase.
   - Avoid creating synthetic, bloated, or redundant code generation.
2. **Standard Git Branching & PR Workflow (`main` → `develop` → `feature/*`)**:
   - `main`: Production-ready, stable codebase.
   - `develop`: Integration branch for ongoing development and PR merges.
   - `feature/*`: Individual feature branches created from `develop`.
   - All merges to `develop` require Pull Request (PR) review, testing, and conflict resolution by the assigned student.
   - Tested `develop` branch is merged into `main` prior to release.
3. **GitHub Issues Enabled**:
   - GitHub Issues enabled on the repository for task coordination, bug tracking, code reviews, and lecturer communication.
4. **3-Member Work Allocation (75% / 12.5% / 12.5%)**:
   - **Member 1 (Lead — 75%)**: Core System Architecture, RBAC, Financial Ledger, Approvals, Offline Sync Queue, SignalR Live Hub.
   - **Member 2 (12.5%)**: Digitized *Chure* Mutual Aid Subsystem.
   - **Member 3 (12.5%)**: Multilingual Localization Engine (15+ Languages) & Video Demo Recording.

---

## 1. Official Git Branching & Pull Request (PR) Workflow

```mermaid
gitGraph
   commit id: "v1.0-initial"
   branch develop
   checkout develop
   commit id: "develop-init"
   branch feature/core-system-lead
   checkout feature/core-system-lead
   commit id: "feat-lead-day1"
   commit id: "feat-lead-day2"
   checkout develop
   merge feature/core-system-lead id: "PR #1 Merged"
   branch feature/chure-mutual-aid
   checkout feature/chure-mutual-aid
   commit id: "feat-chure-day6"
   checkout develop
   merge feature/chure-mutual-aid id: "PR #2 Merged"
   checkout main
   merge develop id: "v1.0-release"
```

### **Step-by-Step Git Commands for Team Members**

#### **Phase A: Initial Repository & Branch Setup**
```bash
# 1. Ensure you are on main and up to date
git checkout main
git pull origin main

# 2. Create the develop branch from main (if not already created)
git checkout -b develop
git push -u origin develop
```

#### **Phase B: Daily Feature Branching & PR Execution**
```bash
# 1. Switch to develop and get latest changes
git checkout develop
git pull origin develop

# 2. Create your assigned feature branch from develop
# Member 1 (Lead):
git checkout -b feature/core-system-lead

# Member 2:
# git checkout -b feature/chure-mutual-aid

# Member 3:
# git checkout -b feature/localization-demo

# 3. Work on existing code improvements, then commit
git add .
git commit -m "refactor(lead): improve Room sync queue error handling and logging"

# 4. Push feature branch to GitHub
git push -u origin feature/core-system-lead

# 5. Open GitHub -> Create Pull Request (PR) targeting 'develop'
# 6. Review code, resolve any merge conflicts, then merge PR into 'develop'
```

#### **Phase C: Merging 'develop' into 'main' for Release**
```bash
# Once develop has been reviewed and tested:
git checkout main
git merge develop
git push origin main
```

---

## 2. GitHub Issues & Communication Strategy

### **Enabling & Using GitHub Issues**
1. **Enable Issues**: Go to GitHub Repository -> **Settings** -> Features -> Check **[x] Issues**.
2. **Issue Categorization**:
   - `[Task]`: Track 3-4 day sprint milestones (e.g., `#1 Day 1-4 Database & RBAC Audit`).
   - `[Refactor]`: Refactoring existing codebase assets without bloat.
   - `[Bug]`: Tracking edge cases, offline sync bugs, or null pointer fixes.
   - `[Lecturer Review]`: Tagging progress checks for lecturer inspection every 3-4 days.

---

## 3. Work Breakdown Matrix (3 Members)

| Member | Work % | Assigned Modules | Target Git Commits & PRs |
| :--- | :---: | :--- | :--- |
| **Member 1 (Lead)** | **75%** | Core Architecture, 4-Tier RBAC, Financial Ledger, Approvals, Offline Room Sync (`SyncManager.kt`), SignalR Live Hub (`SignalRManager.kt`) | **15–20 Commits / 4 PRs** to `develop` |
| **Member 2** | **12.5%** | Digitized *Chure* Group Setup & Rotation Payouts (`ChureScreen.kt`) | **4–6 Commits / 2 PRs** to `develop` |
| **Member 3** | **12.5%** | Multilingual String Resolution (`Localization.kt`) & 5-Min Video Demo Recording | **4–6 Commits / 2 PRs** to `develop` |

---

## 4. 5-Minute Video Demonstration Script

- **0:00 - 0:30**: Introduction of Group 4 members (3-member team) & project mission.
- **0:30 - 1:30**: **Member 1 (Lead)** demonstrates Synod vs Parish login, 4-tier RBAC, income/expense entry, and multi-stage expense approvals.
- **1:30 - 2:30**: **Member 2** demonstrates digitized *Chure* mutual aid group, member contribution entries, and rotation payout calculations.
- **2:30 - 3:30**: **Member 1 (Lead)** demonstrates offline Room SQLite transaction entry, network re-connection, and background sync queue.
- **3:30 - 5:00**: **Member 3** demonstrates real-time SignalR live dashboard updates, 15+ Ethiopian language UI switching, and final release summary.

---
*Group 4 — Official Agile & Lecture Compliance Guide for ORTHODOXAPP2.*
