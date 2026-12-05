# GROUP 4 — 15-DAY ACCELERATED PROJECT COMPLETION PLAN

## **Project:** Improvement of the Ethiopian Orthodox Tewahedo Church Financial Management System (ORTHODOXAPP2 / Tewahedo Connect)

---

### **Overview**
This accelerated execution roadmap compresses the 12-week development lifecycle into a structured **15-Day Sprint Plan**. Since core components of **ORTHODOXAPP2** (Jetpack Compose UI screens, Room SQLite tables, Retrofit endpoints, and ASP.NET Core Web API services) are already scaffolded, the focus over these 15 days is **feature completion, offline sync verification, security hardening, testing, and final project defense preparation**.

---

## **15-Day Master Timeline Overview**

```
+-------------------------------------------------------------------------------------------------+
| Days 1 - 5: PHASE 1 — Core Database, API & Multi-Tier RBAC Hardening                            |
+-------------------------------------------------------------------------------------------------+
                                                |
                                                v
+-------------------------------------------------------------------------------------------------+
| Days 6 - 10: PHASE 2 — Financial Workflows, Offline Sync & Chure Module Integration             |
+-------------------------------------------------------------------------------------------------+
                                                |
                                                v
+-------------------------------------------------------------------------------------------------+
| Days 11 - 15: PHASE 3 — Live Dashboards, Multi-Language, Verification & Defense Preparation    |
+-------------------------------------------------------------------------------------------------+
```

---

## **Detailed Daily Action Plan**

### **Phase 1: Core Database, API & Multi-Tier RBAC Hardening (Days 1 – 5)**

#### **Day 1: Project Alignment & Database Audit**
- **Tasks**:
  1. Review Room database schemas (`Entities.kt`) and EF Core migrations (`AppDbContext.cs`).
  2. Verify all foreign keys for `dioceses`, `churches`, `users`, `income`, `expenses`, `chure_groups`, `chure_members`, `audit_logs`, and `sync_queue`.
  3. Ensure database seed script operates cleanly for sample Synod, Diocese, Parish, and Member accounts.
- **Deliverable**: Clean database schemas and validated seed dataset.

#### **Day 2: Authentication & Role-Based Access Control (RBAC)**
- **Tasks**:
  1. Test JWT token issuance & claim-based authorization on the .NET API (`AuthService.cs`).
  2. Verify strict navigation guardrails in Android Compose (`ProtectedRoute.kt` and `NavGraph.kt`).
  3. Validate role views:
     - `SYNOD_ADMIN` -> National Synod Dashboard (`SynodDashboardScreen.kt`).
     - `DIOCESE_ADMIN` -> Diocese Dashboard (`DioceseDashboardScreen.kt`).
     - `CHURCH_ADMIN` -> Local Church Dashboard (`ChurchDashboardScreen.kt`).
     - `MEMBER` -> Member View & Chure Participation (`ChureScreen.kt`).
- **Deliverable**: Verified RBAC authentication flow across all 4 user tiers.

#### **Day 3: Income Recording & Multi-Currency Engine**
- **Tasks**:
  1. Test Income entry form (`AddIncomeScreen.kt` & `RecordIncomeScreen.kt`).
  2. Verify multi-currency input (USD, EUR, GBP, CAD, AED) and conversion to baseline ETB using `ExchangeRateApiService.kt`.
  3. Validate database inserts into the `income` table and audit log entry.
- **Deliverable**: Functioning Income entry module with live exchange rate conversion.

#### **Day 4: Expense Entry & Multi-Tier Approval Workflow**
- **Tasks**:
  1. Validate Expense creation (`RecordExpenseScreen.kt`).
  2. Test multi-tier expense approval rules (`ApprovalWorkflowService.cs` & `ApprovalsScreen.kt`):
     - Standard expense (< 50,000 ETB): Single Parish Admin sign-off.
     - High-value expense (>= 50,000 ETB): Triggers PENDING state requiring Diocese/Synod approval.
  3. Verify status updates: `PENDING` -> `APPROVED` / `REJECTED`.
- **Deliverable**: Complete multi-stage expense approval workflow.

#### **Day 5: Milestone Review 1 — Core Ledger Verification**
- **Tasks**:
  1. Perform end-to-end testing of user login, income recording, expense creation, and approval flows.
  2. Resolve any UI bugs or API validation errors in `FinancialViewModel.kt` and backend controllers.
- **Deliverable**: Stable financial ledger baseline.

---

### **Phase 2: Financial Workflows, Offline Sync & Chure Module (Days 6 – 10)**

#### **Day 6: Digitized *Chure* Group Setup & Member Enrollment**
- **Tasks**:
  1. Test creation of parish rotating savings groups (`AddChureGroupScreen.kt`).
  2. Enroll members into `chure_members` table and assign contribution rules (monthly amount, start date).
  3. Test backend persistence in `ChureGroup` and `ChureMember` entities.
- **Deliverable**: Functioning *Chure* creation and member enrollment system.

#### **Day 7: *Chure* Payment Tracking & Automated Rotation Payouts**
- **Tasks**:
  1. Test contribution payment recording (`chure_payments`) and payout distribution (`chure_payouts`).
  2. Verify calculation of rotation indexes and automated winner assignment.
  3. Display active balance and contribution history on `ChureScreen.kt`.
- **Deliverable**: Operational digitized *Chure* mutual aid subsystem.

#### **Day 8: Offline Storage & Room Database Operations**
- **Tasks**:
  1. Test offline transactions (disable network connection on emulator/device).
  2. Ensure transactions are saved locally in Room SQLite with `isSynced = 0` status.
  3. Populate `sync_queue` table with pending payloads.
- **Deliverable**: Verified offline data persistence.

#### **Day 9: Background Offline Synchronization & Conflict Resolution**
- **Tasks**:
  1. Test network re-connection and automatic sync trigger (`SyncManager.kt` & `FinancialSyncService.kt`).
  2. Validate backend reconciliation using `SyncConflictService.cs` (timestamp check & duplicate prevention).
  3. Update sync UI status on `SyncScreen.kt`.
- **Deliverable**: Automated two-way background offline sync engine.

#### **Day 10: Milestone Review 2 — Offline & Chure Module Integration**
- **Tasks**:
  1. Conduct full offline-to-online sync cycle tests.
  2. Verify *Chure* contributions sync seamlessly after offline period.
- **Deliverable**: Fully synced offline and *Chure* module.

---

### **Phase 3: Live Dashboards, Multi-Language, Verification & Defense Prep (Days 11 – 15)**

#### **Day 11: Real-Time SignalR Live Dashboard Integration**
- **Tasks**:
  1. Connect `SignalRManager.kt` to backend `LiveDashboardHub.cs`.
  2. Verify real-time financial stat cards updating live on `SynodDashboardScreen` and `DioceseDashboardScreen` without full page refresh.
  3. Test websocket connection lifecycle on device.
- **Deliverable**: Working real-time SignalR live dashboard.

#### **Day 12: Multilingual Support Engine (15+ Ethiopian Languages)**
- **Tasks**:
  1. Test language switcher (`LanguageScreen.kt`).
  2. Verify text key resolution across Amharic, Ge'ez, Afan Oromo, Tigrinya, Somali, Afar, Sidamo, Wolaytta, Gurage, and English.
  3. Ensure persistent language selection in `SharedPrefsHelper.kt`.
- **Deliverable**: Verified multi-language interface.

#### **Day 13: End-to-End Testing & Bug Hardening**
- **Tasks**:
  1. Execute complete integration test suite:
     - User registration & login -> Income/Expense entry -> Approval -> Offline sync -> Chure payout -> Report export.
  2. Verify audit logs (`AuditLogScreen.kt`) capture all state changes correctly.
  3. Fix edge cases, null pointer exceptions, or styling overflow issues.
- **Deliverable**: Production-ready, bug-free APK release (`releases/app-release.apk`).

#### **Day 14: Project Documentation & Defense Slides Preparation**
- **Tasks**:
  1. Finalize [PROJECT_PROPOSAL.md](PROJECT_PROPOSAL.md) and user manual in `README.md`.
  2. Prepare project presentation slides:
     - Problem Statement & Background (EOTC Hierarchy).
     - System Architecture (Compose UI + .NET API + Room + SignalR).
     - Live Demo Script (Login, Income/Expense, Offline Sync, Chure, Real-Time Hub).
     - Key Results & Future Enhancements.
- **Deliverable**: Complete presentation deck and defense documentation.

#### **Day 15: Mock Presentation & Final Code Freeze**
- **Tasks**:
  1. Conduct dry-run project defense presentation with group members.
  2. Perform clean build and package final APK release (`app-release.apk`).
  3. Tag final Git release commit (`v1.0.0-final-release`).
- **Deliverable**: Fully completed, verified, and defendable project.

---

## **Daily Progress Tracking Checklist**

- [ ] **Day 1**: Database Audit & Schema Verification
- [ ] **Day 2**: Authentication & 4-Tier RBAC Hardening
- [ ] **Day 3**: Income Entry & Multi-Currency Engine
- [ ] **Day 4**: Expense Recording & Multi-Stage Approvals
- [ ] **Day 5**: **Milestone 1**: Core Financial Ledger Sign-Off
- [ ] **Day 6**: *Chure* Group Creation & Member Enrollment
- [ ] **Day 7**: *Chure* Payment & Rotation Payout Engine
- [ ] **Day 8**: Local Room Database Offline Persistence
- [ ] **Day 9**: Background Sync Manager & Conflict Service
- [ ] **Day 10**: **Milestone 2**: Offline & *Chure* Module Sign-Off
- [ ] **Day 11**: Real-Time SignalR Live Dashboard Hub
- [ ] **Day 12**: Multilingual Engine (15+ Languages) Verification
- [ ] **Day 13**: End-to-End System Testing & Bug Fixing
- [ ] **Day 14**: Documentation Finalization & Defense Slides
- [ ] **Day 15**: **Final Milestone**: Mock Presentation & Release APK

---
*Group 4 — 15-Day Sprint Execution Plan for ORTHODOXAPP2.*
