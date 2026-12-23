# GROUP 4 PROJECT PROPOSAL

## **Improvement of the Ethiopian Orthodox Tewahedo Church Financial Management System (ORTHODOXAPP2)**

---

### **Executive Summary**
This project proposal presents a comprehensive modernization plan for the **Ethiopian Orthodox Tewahedo Church Financial Management System (ORTHODOXAPP2)**. The Ethiopian Orthodox Tewahedo Church (EOTC) is one of the oldest Christian institutions in the world, managing an extensive network of Holy Synods, Dioceses, Monasteries, Parishes, and Millions of Faithful Members globally. 

The **ORTHODOXAPP2** platform (also known as *Tewahedo Connect*) bridges ancient ecclesiastical governance with modern software engineering. It delivers a secure, multi-tier, offline-first enterprise solution consisting of a single **Android application built with Jetpack Compose** serving all organizational levels and regular members dynamically, supported by a robust **.NET 8 Web API backend and Microsoft SQL Server**.

---

## **1. Introduction and Background**

### **1.1 Institutional Context**
The Ethiopian Orthodox Tewahedo Church (EOTC) operates under a deeply structured, historical hierarchy:
1. **Holy Synod (ቅዱስ ሲኖዶስ)**: The supreme administrative and spiritual body overseeing all domestic and international dioceses.
2. **Diocese / Eparchy (ሀገረ ስብከት)**: Episcopal jurisdictions led by Archbishops/Bishops overseeing local church districts.
3. **Parish / Local Church (ቤተ ክርስቲያን)**: The community level, managed by parish administrators, priests, and treasurers.
4. **Faithful Members (ምዕመናን)**: The church community contributing Tithes (*Asrat*), offerings, special pledges, and participating in traditional mutual aid groups (*Chure*).

### **1.2 Financial Complexity**
The financial ecosystem of the EOTC is complex and multi-faceted:
- **Diverse Revenue Streams**: Regular Tithe contributions (*10% Asrat*), general donations, vows (*Silet*), sanctuary project funds, and international diaspora remittances.
- **Traditional Financial Practices**: Local parish traditional mutual aid and rotating credit groups known as **Chure** (or *Equb*).
- **Hierarchical Remittances**: Parishes must forward specified administrative percentages to Dioceses, which in turn remit central funds to the Holy Synod for national and international development, education, and social programs.
- **Multi-Currency Operations**: Contributions originate in Ethiopian Birr (ETB) as well as USD, EUR, GBP, CAD, and AED from overseas dioceses.

### **1.3 Project Mission & Scope**
The mission of **Group 4**'s project is to enhance and expand **ORTHODOXAPP2** into a transparent, secure, audit-ready digital backbone that preserves church traditions while eliminating financial opacity, manual errors, and delayed reporting across all levels of the EOTC hierarchy.

---

## **2. Existing System Analysis: Identified Problems and Limitations**

Through rigorous analysis of legacy church operations and initial baseline software iterations, Group 4 identified critical operational vulnerabilities and system bottlenecks:

### **2.1 Manual & Paper-Based Accounting Bottlenecks**
- **Error-Prone Ledger Systems**: Most local parishes rely on physical receipt books and paper ledgers. This leads to missing records, calculation mistakes, and physical damage or loss of financial documents.
- **Delayed Financial Consolidation**: Compiling monthly or quarterly reports across hundreds of local churches up to the Diocese and Synod requires months of manual collation.

### **2.2 Lack of Centralized Visibility for Higher Authorities**
- **Opacity at Diocese & Synod Levels**: Higher administrative bodies (Bishops and Synod Treasurers) lack real-time visibility into parish-level income and expense activities.
- **Inability to Verify Remittances**: Automated calculation and tracking of required central quota remittances (from Parish to Diocese to Synod) are absent in legacy systems.

### **2.3 Vulnerabilities in Traditional Mutual Aid (*Chure* System)**
- **Manual Rotation & Trackability Gaps**: The *Chure* (church-based savings and credit group) relies on informal paper tracking for monthly contributions, payout rotations, and member defaults.
- **Lack of Verification**: Payout calculations and member payment histories are vulnerable to dispute or mismanagement without automated digital ledgers.

### **2.4 Fraud Risks & Absence of Multi-Tier Approval Workflows**
- **Single-Signoff Vulnerability**: Unilateral expenditure approvals at the local level create audit risks.
- **Lack of Enforced Budgets**: Expenses are frequently disbursed without checking pre-allocated budget thresholds or requiring multi-step signoffs (e.g., Parish Priest + Treasurer + Diocese Auditor for large amounts).

### **2.5 Intermittent Network Connectivity Barriers**
- **Rural Offline Bottlenecks**: Many churches operate in areas with weak or absent internet connectivity. Traditional cloud-only mobile apps fail entirely in these conditions.
- **Data Conflict Risks**: When offline data is accumulated, naive synchronization leads to duplicate entries or data overwrites without structured conflict resolution mechanisms.

### **2.6 Multi-Currency & Cross-Border Donation Processing Challenges**
- **Manual Conversion Friction**: Diaspora contributions in foreign currencies require manual exchange rate calculations, leading to accounting discrepancies and conversion loss tracking issues.

### **2.7 Language and Accessibility Barriers**
- **Monolingual UI Limitations**: Ethiopia’s rich linguistic diversity demands localization beyond a single language. Administrative staff across different regions require native language interfaces (Amharic, Afan Oromo, Tigrinya, Ge'ez, etc.).

---

## **3. Project Objectives**

### **3.1 Primary Objective**
To design, implement, and deploy an upgraded, enterprise-grade, offline-first Financial Management System (**ORTHODOXAPP2**) tailored to the Ethiopian Orthodox Tewahedo Church hierarchy that ensures full financial transparency, automated auditing, multi-tier approvals, and seamless multi-currency & multilingual operation.

### **3.2 Specific Technical Objectives**
1. **Hierarchical Role-Based Access Control (RBAC)**: Enforce strict data domain boundaries across `SYNOD_ADMIN`, `DIOCESE_ADMIN`, `CHURCH_ADMIN`, and `MEMBER`.
2. **Offline-First Room & Sync Queue Engine**: Implement local SQLite caching with an automated background WorkManager synchronization and conflict resolution service.
3. **Multi-Tier Approval Engine**: Enforce automated multi-stage approval flows for expenses exceeding defined thresholds.
4. **Digitized *Chure* Management Subsystem**: Automate contribution tracking, rotation indices, payout scheduling, and default alerts for parish mutual aid groups.
5. **Real-Time Analytics & Live Dashboards**: Provide real-time SignalR hubs and interactive Jetpack Compose dashboards for Synod and Diocese leadership.
6. **Immutable Audit & Security System**: Log all state changes (old vs. new values), user IP/device vectors, and enforce JWT Bearer security with claim-based role authorization.
7. **Multi-Language Engine**: Provide dynamic runtime switching across 15+ Ethiopian languages (Amharic, Ge'ez, Afan Oromo, Tigrinya, etc.).

---

## **4. Proposed System Improvements & Technical Architecture**

### **4.1 High-Level Architecture**

```
+-------------------------------------------------------------------------+
|                         PRESENTATION LAYER                              |
|   Android App (Jetpack Compose, Material 3, ViewModel, StateFlow)       |
|   Supports Synod, Diocese, Parish Admin & Member interfaces dynamically |
+-------------------------------------------------------------------------+
                                    |
                                    v
+-------------------------------------------------------------------------+
|                         DATA & SYNC LAYER                               |
|   Room SQLite Local DB <---> Sync Manager Queue <---> Network Client    |
+-------------------------------------------------------------------------+
                                    |  (HTTPS / REST / WebSockets SignalR)
                                    v
+-------------------------------------------------------------------------+
|                         BACKEND SERVICE LAYER                           |
|   ASP.NET Core 8 Web API (17 Ecclesiastical Services + Controllers)     |
+-------------------------------------------------------------------------+
                                    |
                                    v
+-------------------------------------------------------------------------+
|                         PERSISTENCE LAYER                               |
|   Microsoft SQL Server (Entity Framework Core 8, Relational Model)      |
+-------------------------------------------------------------------------+
```

### **4.2 Key Architectural Components**

1. **Android Client (`com.example.orthodoxapp`)**:
   - **UI**: 100% Jetpack Compose with Material Design 3 guidelines.
   - **Architecture**: MVVM (Model-View-ViewModel) + Repository Pattern.
   - **Local Database**: Android Room with custom DAOs (`FinanceDao`, `SyncDao`, `UserDao`).
   - **Network**: Retrofit 2, OkHttp 4, and Live SignalR Client connection.

2. **Backend API (`EOC-Finance-API`)**:
   - **Framework**: .NET 8 Web API written in C#.
   - **Data Access**: Entity Framework Core with Code-First Migrations.
   - **Authentication**: JWT Bearer Tokens with Claim-Based Role Authorization (`Role`, `ChurchId`, `DioceseId`).
   - **Real-Time Communication**: ASP.NET Core SignalR (`LiveDashboardHub`).
   - **Background Processing**: `DailyBackupWorker` for automated data protection.

---

## **5. Key Modules & System Capabilities**

| Module | Purpose & Functionality |
| :--- | :--- |
| **Ecclesiastical RBAC** | Strict hierarchical access segmentation (`SYNOD_ADMIN`, `DIOCESE_ADMIN`, `CHURCH_ADMIN`, `MEMBER`). Synod admins view national aggregations; Diocese admins view regional branches; Church admins manage local transactions. |
| **Income & Expense Tracking** | Digital entry of Tithes, General Donations, and Vows with payment methods (Cash, Telebirr, CBE Birr, Bank Transfer, Foreign Currency). Multi-stage approval triggers for high-value items. |
| **Digitized *Chure* Group System** | Full digital management of church mutual aid funds, tracking member contributions, rotation schedules, payout disbursements, and payment status indicators. |
| **Offline Sync & Conflict Engine** | Local persistence via Room database with background queueing (`SyncQueue`). Sync Engine handles timestamps and server-wins / client-wins reconciliation. |
| **Multi-Currency & Live Rates** | Real-time exchange rate conversion fetching rates for USD, EUR, GBP, CAD, AED into ETB baseline, recording both original and converted values. |
| **Audit Logging & Security** | Granular audit trail capturing `userId`, `action`, `tableName`, `oldValue`, `newValue`, `timestamp`, and system-wide login histories. |
| **Multilingual Localization** | Native text string switching supporting 15 Ethiopian languages (Amharic, Ge'ez, Afan Oromo, Tigrinya, Somali, Afar, Sidamo, Wolaytta, Gurage, Hadiyisa, Gamo, Kafa, Agew, Berta, Anyuak). |

---

## **6. Technical Stack & Tools**

- **Mobile Client**: Kotlin, Jetpack Compose, Coroutines, StateFlow, Navigation Compose, Room SQLite, Retrofit 2, Coil.
- **Backend Services**: C#, .NET 8.0 Web API, Entity Framework Core 8, ASP.NET Core SignalR, Identity PasswordHasher.
- **Database Engine**: Microsoft SQL Server (Production) / Room SQLite (Mobile Edge).
- **Security Protocols**: JWT Bearer Tokens, ASP.NET Identity Password Hashing, HTTPS, Prepared SQL Statements.

---

## **7. Team Composition & Responsibilities**

In compliance with course requirements for balanced and proportional student contributions, Group 4 consists of **Kura**, **Biniyam**, and **Ruhama**:

| Team Member | Scope of Module Responsibility |
| :--- | :--- |
| **Kura (`kura458`)** | Core System Architecture, Room/EF Core Schemas, JWT Auth, 6-Role RBAC & Navigation Security Guards (`ProtectedRoute.kt`, `NavGraph.kt`, `ChurchScopeService.cs`). |
| **Biniyam (`biniyamagegnehu`)** | Financial Ledger (Income/Expense/Contributions), Multi-Stage Approvals, Idempotency & Offline Room/WorkManager Sync (`RecordIncomeScreen.kt`, `ApprovalsScreen.kt`, `SyncManager.kt`). |
| **Ruhama (`Ruhama27`)** | Automated API & Android Testing (`EOC-Finance-API.Tests`, `RoomMigrationTest.kt`), QA Cleanup & Multilingual Localization Engine (`LanguageScreen.kt`, `Localization.kt`, `values-am`). |

---

## **8. Implementation Plan & Roadmap**

```
+-----------------------------------------------------------------------------+
| Phase 1: Requirements & Security Architecture (Days 1 - 2)                  |
| - JWT Authorization, Role Claims, Endpoint Guards & API Contract Alignment |
+-----------------------------------------------------------------------------+
                                      |
                                      v
+-----------------------------------------------------------------------------+
| Phase 2: Core Financial Ledger & Safe Database Migrations (Days 3 - 5)     |
| - Double-Entry Ledger, Budget Threshold Alerts & Room Migration Rules       |
+-----------------------------------------------------------------------------+
                                      |
                                      v
+-----------------------------------------------------------------------------+
| Phase 3: Multi-Stage Approvals & Official QR Receipts (Days 6 - 8)          |
| - Hierarchical Approval Enforcement & QR Receipt Verification Pages        |
+-----------------------------------------------------------------------------+
                                      |
                                      v
+-----------------------------------------------------------------------------+
| Phase 4: Chure Subsystem, Offline Sync & Audit Logging (Days 9 - 11)       |
| - Digitized Chure Engine, Background WorkManager Sync & Audit Trail        |
+-----------------------------------------------------------------------------+
                                      |
                                      v
+-----------------------------------------------------------------------------+
| Phase 5: SignalR Live Dashboards, Localization & Release (Days 12 - 15)     |
| - Live SignalR Updates, 15+ Ethiopian Languages, QA Testing & Release APK  |
+-----------------------------------------------------------------------------+
```

---

## **9. Expected Impact and Strategic Value**

1. **Complete Financial Integrity**: Eliminates unrecorded donations, receipt tampering, and unauthorized disbursements across all parishes.
2. **Empowered Synod & Diocese Leadership**: Gives Archbishops and Synod Treasurers real-time data to make informed decisions and allocate funds for mission work, education, and heritage preservation.
3. **Preservation of Sacred Tradition**: Modernizes traditional mutual aid (*Chure*) without altering its communal spiritual essence.
4. **Resilience in Low-Connectivity Regions**: Offline-first capability ensures no rural parish is left behind due to network infrastructure limitations.

---

## **10. Current Implementation Status & Limitations (Preserving Original Objectives)**

- **Implemented**: 7-role RBAC + 13 centralized permissions (`AppRoles`, `AppPermissions`, `PermissionService`), 5-level ecclesiastical hierarchy with structured `DepartmentId` FKs, creator/approver/auditor separation of duties, backend `decimal(18,2)` + Android `BigDecimal` synced transaction storage (`MoneyTypeConverters`), UUID `ClientTransactionId` payment/sync idempotency, 20-table encrypted backup/restore, CSV report export, SignalR `/liveDashboardHub` auth/scope, and **52** backend + **17** Android unit tests passing.
- **Partially Implemented**: Secondary local-only Room tables (`Account`, `Budget`, `Employee`, `Salary`, `ChureGroup`, `ChurchAsset`) still use `Double`; Android UI forms for Intermediate Units/Departments are minimal; `DatabaseKeyManager` is not yet wired to SQLCipher in `AppDatabase`.
- **Not Implemented**: Server-side PDF report generation (CSV export is implemented), JWT refresh endpoint, and live emulator execution of `connectedDebugAndroidTest` in the current environment.
- **Planned Improvements**: Full SQLCipher Room encryption, 15+ Ethiopian languages (English + Amharic `values-am` implemented), and stakeholder-validated *Chure* mutual aid rollout.

---

*Submitted by **Group 4** — Modernizing Ecclesiastical Management with Faith, Integrity, and Technology.*
