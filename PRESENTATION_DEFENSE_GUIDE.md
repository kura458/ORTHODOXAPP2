# GROUP 4 — COMPLETE PRESENTATION & DEFENSE MASTERY GUIDE

## **Project:** Improvement of the Ethiopian Orthodox Tewahedo Church Financial Management System (ORTHODOXAPP2 / Tewahedo Connect)

---

### **TABLE OF CONTENTS**
1. [Part 1: Project Overview & Core Mission](#part-1-project-overview--core-mission)
2. [Part 2: Complete Folder & Directory Structure Explained](#part-2-complete-folder--directory-structure-explained)
3. [Part 3: Key Code Files & Their Exact Roles](#part-3-key-code-files--their-exact-roles)
4. [Part 4: End-to-End System Data Flow (How It All Works Together)](#part-4-end-to-end-system-data-flow)
5. [Part 5: Slide-by-Slide 5-Minute Presentation Script](#part-5-slide-by-slide-5-minute-presentation-script)
6. [Part 6: Top 10 Examiner Defense Questions & Winning Answers](#part-6-top-10-examiner-defense-questions--winning-answers)

---

## PART 1: PROJECT OVERVIEW & CORE MISSION

### **What is ORTHODOXAPP2 (Tewahedo Connect)?**
**ORTHODOXAPP2** is a specialized Enterprise Resource Planning (ERP) platform designed for the **Ethiopian Orthodox Tewahedo Church (EOTC)**. 

The EOTC is one of the world's oldest Christian institutions, managing thousands of dioceses, monasteries, and local parishes globally. The system bridges ancient church traditions with modern software engineering, ensuring **100% financial transparency, auditability, offline resilience, and multi-tier governance**.

### **The 4-Tier Ecclesiastical Hierarchy**
```mermaid
graph TD
    Synod["1. Holy Synod (ቅዱስ ሲኖዶስ) — SYNOD_ADMIN<br/>Supreme national & international governing body"]
    Diocese["2. Diocese / Eparchy (ሀገረ ስብከት) — DIOCESE_ADMIN<br/>Episcopal bishop jurisdiction supervising regional branches"]
    Church["3. Local Parish (ቤተ ክርስቲያን) — CHURCH_ADMIN<br/>Community church level managing tithes, expenses & assets"]
    Member["4. Faithful Members (ምዕመናን) — MEMBER<br/>Church community contributing Tithes (Asrat) & Chure mutual aid"]

    Synod --> Diocese
    Diocese --> Church
    Church --> Member
```

---

## PART 2: COMPLETE FOLDER & DIRECTORY STRUCTURE EXPLAINED

Your project is structured into **Two Main Applications** operating together:
1. **Android Mobile Client App (`app/`)**: Written in **Kotlin** using **Jetpack Compose UI** and **Room SQLite**.
2. **Backend Web API (`EOC-Finance-API/`)**: Written in **C# (.NET 8.0)** using **Entity Framework Core 8** and **SQL Server**.

```
C:/Users/kura8/source/repos/ORTHODOXAPP2/
├── app/                                    <-- ANDROID MOBILE APP MODULE
│   ├── build.gradle.kts                    <-- Android build dependencies (Compose, Room, Retrofit)
│   └── src/main/java/com/example/orthodoxapp/
│       ├── data/                           <-- DATA LAYER (Models, Local DB, Repositories, API)
│       │   ├── local/                      <-- Room SQLite Database & DAOs
│       │   │   ├── AppDatabase.kt          <-- Local SQLite Database configuration (v25)
│       │   │   └── dao/                    <-- Data Access Objects (FinanceDao, SyncDao, UserDao)
│       │   ├── model/                      <-- Data Models & Entities (Entities.kt, UserRole)
│       │   ├── network/                    <-- Retrofit HTTP Clients (ApiService, ExchangeRateApiService)
│       │   └── repository/                 <-- Data Repository & Sync Manager (SyncManager.kt)
│       ├── security/                       <-- SECURITY & WEBSOCKETS LAYER
│       │   ├── SecurityManager.kt          <-- Permission engine & role-based access control
│       │   └── SignalRManager.kt           <-- Real-time SignalR WebSockets client manager
│       ├── service/                        <-- BACKGROUND SERVICES
│       │   └── FinancialSyncService.kt     <-- Offline background sync service worker
│       ├── ui/                             <-- PRESENTATION LAYER (Jetpack Compose UI)
│       │   ├── NavGraph.kt                 <-- Main navigation graph & route definitions
│       │   ├── RecordIncomeScreen.kt       <-- Income entry form with USD -> ETB live conversion
│       │   ├── RecordExpenseScreen.kt      <-- Expense entry form with approval warnings
│       │   ├── ApprovalsScreen.kt          <-- Approve / Reject transactions interface
│       │   ├── ChureScreen.kt              <-- Digitized rotating mutual aid group UI
│       │   ├── LanguageScreen.kt           <-- Multilingual language selector UI (15+ languages)
│       │   └── AdminDashboardScreen.kt     <-- National Synod live analytics dashboard UI
│       ├── ui/components/                  <-- REUSABLE UI COMPONENTS
│       │   └── ProtectedRoute.kt           <-- Security route guard checking JWT tokens & roles
│       └── util/                           <-- UTILITIES & LOCALIZATION
│           ├── Localization.kt             <-- Multilingual string resolution dictionary
│           ├── ErrorHandler.kt             <-- System-wide error logging & user alerts
│           └── ReportExportUtility.kt      <-- PDF receipt & report generator utility
│
├── EOC-Finance-API/                        <-- .NET 8 WEB API BACKEND SERVER MODULE
│   ├── Controllers/                        <-- REST API Controllers (AuthController, ReportController, etc.)
│   ├── Data/                               <-- Entity Framework Core DB Context (AppDbContext.cs)
│   ├── DTOs/                               <-- Data Transfer Objects (AuthDtos, FinanceDtos)
│   ├── Models/                             <-- C# Entity Models (User, Church, Income, Expense)
│   ├── Services/                           <-- 17 Ecclesiastical Business Services (Auth, Sync, Backup)
│   ├── Hubs/                               <-- SignalR Live WebSockets Hub (LiveDashboardHub.cs)
│   ├── Program.cs                          <-- API Startup entry point & JWT service registration
│   └── appsettings.json                    <-- Database connection string & JWT key configs
│
├── releases/                               <-- COMPILED RELEASE MODULE
│   └── app-release.apk                     <-- Pre-compiled Android application package file
│
├── image/                                  <-- SCREENSHOTS & ASSETS
├── PROJECT_PROPOSAL.md                     <-- Official Group 4 Project Proposal
├── GROUP_AGILE_WORKFLOW.md                 <-- Equal 3-Member Agile & Lecture Compliance Guide
├── 15_DAY_ACCELERATED_PLAN.md              <-- Master 15-Day Sprint Roadmap
└── README.md                               <-- Main Repository Documentation & Student Index Table
```

---

## PART 3: KEY CODE FILES & THEIR EXACT ROLES

### **1. Core Android App Files (`app/src/main/...`)**

| File Name | Exact Purpose & Role in System |
| :--- | :--- |
| `Entities.kt` | Defines all Room SQLite database tables (`users`, `churches`, `income`, `expenses`, `chure_groups`, `audit_logs`) and the `UserRole` enum. |
| `AppDatabase.kt` | Configures the local Android Room SQLite database (version 25 schema) containing 30+ tables. |
| `NavGraph.kt` | The main navigation map connecting all screens in the app. Routes are wrapped with `ProtectedRoute` for security. |
| `ProtectedRoute.kt` | Security wrapper component that verifies if a user has a valid JWT token and holds the required `UserRole` before displaying any screen. |
| `SecurityManager.kt` | Permission engine defining what actions (`CREATE`, `READ`, `APPROVE`) each role can perform on specific resources. |
| `RecordIncomeScreen.kt` | UI screen for recording parish tithes, donations, and vows. Features real-time USD/EUR → ETB rate conversion. |
| `RecordExpenseScreen.kt` | UI screen for recording parish expenses. Requests multi-stage approval for high-value expenditures. |
| `ApprovalsScreen.kt` | Administrative tabbed UI screen for approving or rejecting pending income and expense records. |
| `ChureScreen.kt` | Subsystem UI for digitized parish rotating mutual aid groups (*Equb/Chure*), tracking contribution ledgers and payout rotations. |
| `SyncManager.kt` | Production-grade offline-first sync worker that polls `sync_queue` in Room and pushes offline transactions to the .NET Web API over HTTPS. |
| `FinancialSyncService.kt` | Android Foreground Service that keeps the sync worker running reliably in the background. |
| `SignalRManager.kt` | SignalR WebSockets client that listens to live real-time server events (`OnIncomeAdded`, `OnExpenseApproved`) and updates UI cards instantly. |
| `Localization.kt` | Multilingual engine providing native string dictionaries across 15 Ethiopian languages (Amharic, Ge'ez, Afan Oromo, Tigrinya, etc.). |

---

### **2. Core .NET Backend Files (`EOC-Finance-API/...`)**

| File Name | Exact Purpose & Role in System |
| :--- | :--- |
| `Program.cs` | Web API startup file registering services, EF Core SQL Server DB context, JWT authentication parameters, middleware, and SignalR hubs. |
| `AppDbContext.cs` | Entity Framework Core database context mapping C# models to Microsoft SQL Server relational tables. |
| `AuthService.cs` | Handles user authentication, password hashing (`PasswordHasher<User>`), and JWT bearer token generation. |
| `LiveDashboardHub.cs` | ASP.NET Core SignalR WebSockets hub broadcasting live financial stats to Synod and Diocese administrators. |
| `SyncConflictService.cs` | Reconciles data conflicts when offline client transactions arrive at the server (timestamp checking & duplicate prevention). |

---

## PART 4: END-TO-END SYSTEM DATA FLOW

When a user interacts with the app, data moves through **6 distinct layers**:

```
[1. Compose UI Screen] (e.g. Record $100 USD Donation in RecordIncomeScreen.kt)
       │
       ▼
[2. ViewModel Layer] (FinancialViewModel.addIncome() calculates ETB equivalent)
       │
       ▼
[3. Repository Layer] (FinanceRepository.addIncome() executes local Room write)
       │
       ▼
[4. Local Persistence] (Saved in Room SQLite database as PENDING; enqueued in sync_queue table)
       │
       ▼ (Background Worker checks internet connection)
[5. Sync Manager Queue] (SyncManager.kt / FinancialSyncService.kt pushes payload via Retrofit HTTPS)
       │
       ▼
[6. .NET Web API Backend] (Controllers -> EF Core 8 -> Microsoft SQL Server DB -> SignalR Live Hub)
```

---

## PART 5: SLIDE-BY-SLIDE 5-MINUTE PRESENTATION SCRIPT

Use this exact script for your 5-minute project defense!

---

### **Slide 1: Title & Team Introduction (30 Seconds)**
> **Speaker (`kura458`)**:  
> *"Good morning respected instructor and evaluators. We are Group 4, presenting our project: **Improvement of the Ethiopian Orthodox Tewahedo Church Financial Management System (ORTHODOXAPP2 / Tewahedo Connect)**.*  
> *Our group consists of 3 members with an **equal 33.3% contribution**: `kura458` leading Architecture & Security, `biniyamagegnehu` leading Financial Ledger & Sync, and `Ruhama27` leading Chure Subsystem & Multilingual UI."*

---

### **Slide 2: Problem Statement & Mission (45 Seconds)**
> **Speaker (`kura458`)**:  
> *"The Ethiopian Orthodox Tewahedo Church oversees thousands of dioceses and parishes globally. Legacy operations faced 4 major challenges:*  
> 1. *Paper ledgers prone to missing records and math errors.*  
> 2. *Lack of real-time financial visibility for Dioceses and the Holy Synod.*  
> 3. *Informal paper tracking for parish rotating savings groups (Chure).*  
> 4. *App failures in rural parishes due to lack of internet.*  
> *Our mission was to build an enterprise-grade, offline-first digital system ensuring 100% financial integrity."*

---

### **Slide 3: Architecture & Security (1 Minute)**
> **Speaker (`kura458`)**:  
> *"Our system follows an **Offline-First Hybrid Architecture**:  
> - **Client**: Android app built 100% with Jetpack Compose (Material 3), MVVM, and Room SQLite v25 database.  
> - **Backend**: ASP.NET Core 8 Web API, Entity Framework Core, SQL Server, and SignalR WebSockets.  
> - **Security**: We implemented a **4-Tier Ecclesiastical RBAC** (`SYNOD_ADMIN`, `DIOCESE_ADMIN`, `CHURCH_ADMIN`, `MEMBER`) protected by JWT bearer tokens and `ProtectedRoute.kt` guards."*

---

### **Slide 4: Financial Ledger, Approvals & Offline Sync (1.5 Minutes)**
> **Speaker (`biniyamagegnehu`)**:  
> *"I will demonstrate our core financial features:  
> 1. **Multi-Currency Conversion**: When diaspora members donate in USD or EUR, our app automatically converts the amount to baseline ETB using live exchange rate APIs.  
> 2. **Multi-Stage Approvals**: High-value expenses enter a `PENDING` state and require formal sign-off in `ApprovalsScreen.kt`, supporting both Approve and Reject workflows.  
> 3. **Offline Sync Queue**: In rural churches without Wi-Fi, transactions save locally in Room SQLite. When reconnected, our background `SyncManager` automatically pushes queued items to the server."*

---

### **Slide 5: Digitized Chure, Real-Time Hub & Multilingual UI (1 Minute)**
> **Speaker (`Ruhama27`)**:  
> *"I will demonstrate our community features:  
> 1. **Digitized Chure**: We digitized traditional parish rotating savings groups, automating member contribution ledgers and payout rotation calculations.  
> 2. **SignalR Live WebSockets**: Synod dashboards receive live real-time financial updates without requiring page refreshes.  
> 3. **15+ Native Languages**: Our app supports 15 Ethiopian languages (Amharic, Ge'ez, Afan Oromo, Tigrinya, etc.) for local accessibility."*

---

## PART 6: TOP 10 EXAMINER DEFENSE QUESTIONS & WINNING ANSWERS

#### **Q1: Why did you choose Jetpack Compose instead of traditional XML layouts?**
- **Winning Answer**: *"Jetpack Compose is Google's modern declarative UI toolkit for Android. It eliminates XML parsing overhead, reduces boilerplate code by over 40%, speeds up UI rendering, and seamlessly integrates with Kotlin StateFlow for reactive UI updates."*

#### **Q2: How does your application handle offline transactions in rural Ethiopian parishes?**
- **Winning Answer**: *"We implemented an **Offline-First Architecture**. Transactions are written instantly to the local Android Room SQLite database with an `isSynced = 0` flag and queued in the `sync_queue` table. A background `FinancialSyncService` polls the queue and pushes payloads to the .NET Web API whenever network connectivity is restored."*

#### **Q3: What happens if there is a sync conflict between offline mobile data and server data?**
- **Winning Answer**: *"Our backend includes a dedicated `SyncConflictService.cs`. It checks transaction timestamps, reference numbers, and user IDs. If a duplicate entry or conflict is detected, the server applies a timestamp-reconciliation rule to ensure data integrity without overwriting records."*

#### **Q4: How is Role-Based Access Control (RBAC) enforced across the 4 ecclesiastical levels?**
- **Winning Answer**: *"We created `ProtectedRoute.kt` composable wrappers in Compose and `SecurityManager.kt`. When a user navigates to a screen, the system checks their stored JWT claims and role ID (`SYNOD_ADMIN`, `DIOCESE_ADMIN`, `CHURCH_ADMIN`, `MEMBER`). Unauthorized access attempts are intercepted and redirected."*

#### **Q5: How does the foreign currency exchange rate conversion work?**
- **Winning Answer**: *"In `RecordIncomeScreen.kt`, we fetch live currency rates via `ExchangeRateApiService.kt`. When a user selects a currency like USD or EUR and enters an amount, the app calculates and displays the baseline ETB equivalent in real time, storing both the original currency amount and converted ETB amount in the database."*

#### **Q6: What is the Chure subsystem and why is it important?**
- **Winning Answer**: *"Chure (or Equb) is a traditional rotating savings and credit group operating within church communities. Previously managed on informal paper logs, our digitized Chure module automates member enrollments, contribution ledgers, rotation index calculations, and payout distribution scheduling."*

#### **Q7: Why do you use BOTH Room SQLite and Microsoft SQL Server?**
- **Winning Answer**: *"Room SQLite provides local mobile persistence for offline availability and zero-latency UI rendering. Microsoft SQL Server provides centralized, enterprise-grade storage on the cloud for Holy Synod multi-diocesan reporting, data analytics, and national audits."*

#### **Q8: How do real-time dashboard updates work without requiring manual page refreshes?**
- **Winning Answer**: *"We integrated **ASP.NET Core SignalR WebSockets**. The backend `LiveDashboardHub.cs` broadcasts events like `OnIncomeAdded` or `OnExpenseApproved`. The Android `SignalRManager.kt` client listens to these events and emits StateFlow updates that dynamically refresh dashboard stat cards instantly."*

#### **Q9: How does the application handle 15+ native Ethiopian languages?**
- **Winning Answer**: *"We built a dynamic `Localization.kt` engine using Jetpack Compose `CompositionLocal`. UI strings are stored in structured string dictionaries for Amharic, Ge'ez, Afan Oromo, Tigrinya, Somali, etc. When a user selects a language, the entire app UI re-renders instantly without needing a restart."*

#### **Q10: How did your group divide the work to ensure fair and equal contributions?**
- **Winning Answer**: *"Our group followed a strict **Equal 33.3% Work Distribution Model** adhering to lecturer directives. `kura458` developed Core Architecture, Auth & RBAC Security; `biniyamagegnehu` developed Financial Ledgers, Approvals & Offline Sync Queue; and `Ruhama27` developed the Chure Subsystem, SignalR Live Hub & Multilingual Engine. Each member maintained 7–10 commits on their dedicated feature branch targeting `develop`."*

---
*Group 4 — Complete Presentation & Defense Mastery Guide for ORTHODOXAPP2.*
