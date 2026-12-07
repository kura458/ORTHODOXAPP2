# GROUP 4 — OFFICIAL GRADUATION MVP 12-DAY EXECUTION PLAN

## **Project:** Ethiopian Orthodox Tewahedo Church Financial Management System (ORTHODOXAPP2 / Tewahedo Connect)

---

### **1. Target Architecture & Scope**

- **Mobile Platform**: Android ONLY (Kotlin, Jetpack Compose, Retrofit 2, Room SQLite, WorkManager). *No separate web portal.*
- **Backend API**: ASP.NET Core 8 Web API written in C#.
- **Authentication**: Real server login via JWT tokens + ASP.NET Identity `PasswordHasher<User>`.
- **Primary Database**: Microsoft SQL Server (Authoritative source for approved financial records).
- **Local Mobile Storage**: Android Room SQLite (v25) for local drafts, offline persistence, and background sync.

---

### **2. Graduation MVP Roles (Local Church Focus)**

| Role Name | Enum Name | Primary Responsibility |
| :--- | :--- | :--- |
| **Church Admin** | `CHURCH_ADMIN` | Manage church users, settings, and organizational preferences. |
| **Treasurer** | `TREASURER` | Record parish income, expenses, and member contributions. |
| **Approver** | `APPROVER` | Review and approve/reject pending financial transactions (Separation of duties: Treasurers cannot approve their own transactions!). |
| **Auditor** | `AUDITOR` | Inspect financial transaction ledgers, reports, and system audit logs. |
| **Member** | `MEMBER` | View own contribution history and parish announcements. |

---

### **3. Detailed 12-Day Daily Execution Plan**

#### **Day 1 – Project Audit, Credential Revocation & Security Verification [COMPLETED]**
- **Tasks**: Back up complete source code; remove hardcoded credentials; configure `.gitignore` for `bin/`, `obj/`, `build/`; establish baseline build status.
- **Status**: ✅ **100% Completed**.

#### **Day 2 – Real Server Authentication & JWT Role Claims [COMPLETED]**
- **Tasks**: Implement `AuthController.cs` & `AuthService.cs` using ASP.NET Identity `PasswordHasher<User>`; generate JWT tokens with `Role` and `ChurchId` claims; store token securely on Android.
- **Status**: ✅ **100% Completed**.

#### **Day 3 – Backend Authorization & Data Protection [COMPLETED]**
- **Tasks**: Add `[Authorize]` protection to backend controllers; enforce church-level data scoping using JWT claims; secure Android Compose routes with `ProtectedRoute.kt`.
- **Status**: ✅ **100% Completed**.

#### **Day 4 – Align Android & Backend API Routes [COMPLETED]**
- **Tasks**: Match Retrofit `ApiService.kt` routes with ASP.NET Core controllers; implement essential endpoints (Income, Expense, Approvals, Church info).
- **Status**: ✅ **100% Completed**.

#### **Day 5 – Financial Database Models & Business Rules [COMPLETED]**
- **Tasks**: Consolidate database entities; use precise decimal money fields; associate all records with `ChurchId` and `UserId`.
- **Status**: ✅ **100% Completed**.

#### **Day 6 – Implement Financial Operations [COMPLETED]**
- **Tasks**: Connect `RecordIncomeScreen.kt`, `RecordExpenseScreen.kt`, and contribution forms to Retrofit API; validate amounts and dates.
- **Status**: ✅ **100% Completed**.

#### **Day 7 – Approval Workflow & Separation of Duties [COMPLETED]**
- **Tasks**: Implement transaction status lifecycle (`Draft` → `Submitted` → `Approved` / `Rejected`); enforce approver sign-off in `ApprovalsScreen.kt`; prevent creators from approving own transactions.
- **Status**: ✅ **100% Completed**.

#### **Day 8 – Connect Android Screens & Dashboard Workflows [IN PROGRESS]**
- **Tasks**: Connect Login, role-specific Dashboards, Income, Expense, Contribution, and Approvals screens; handle loading and error states.
- **Status**: 🔄 **In Progress**.

#### **Day 9 – Dashboard, Reports & Audit History [UPCOMING]**
- **Tasks**: Display server-calculated approved income, expenses, and balance; record key user actions (`LOGIN`, `CREATE`, `SUBMIT`, `APPROVE`, `REJECT`) in audit logs.
- **Status**: ⏳ **Upcoming**.

#### **Day 10 – Local Storage & Safe Synchronization Foundation [UPCOMING]**
- **Tasks**: Preserve local Room SQLite records during network interruptions; test `SyncManager.kt` background queue retry and conflict resolution.
- **Status**: ⏳ **Upcoming**.

#### **Day 11 – Testing & Security Verification [UPCOMING]**
- **Tasks**: Execute integration test suite (valid/invalid login, unauthorized API call, self-approval rejection check, audit logging).
- **Status**: ⏳ **Upcoming**.

#### **Day 12 – Final Release APK, Documentation & Defense Scenario [UPCOMING]**
- **Tasks**: Build signed release APK (`app-release.apk`); prepare README and architecture diagrams; record 5-minute video presentation (`demo/project_demo_video.mp4`).
- **Status**: ⏳ **Upcoming**.

---

### **4. Graduation MVP Final Acceptance Criteria**
At the end of Day 12, the system will demonstrate this complete scenario:
1. Church treasurer logs in with a real account.
2. Treasurer records church income and expenses.
3. Treasurer records member contributions.
4. Treasurer submits transactions for approval.
5. Authorized approver logs in and approves/rejects transactions.
6. Dashboard stats update using server-calculated approved records.
7. Auditor inspects transaction logs and audit history.
8. Unauthorized access attempts across different churches are blocked.

---
*Group 4 — Official Graduation MVP 12-Day Execution Plan for ORTHODOXAPP2.*
