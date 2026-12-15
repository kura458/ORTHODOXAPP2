# Financial Management System for the Ethiopian Orthodox Church
## Comprehensive Ecclesiastical Administration & Transparency Platform (ORTHODOXAPP2)

### ✝️ About This Project
**Tewahedo Connect (ORTHODOXAPP2)** is a specialized Enterprise Resource Planning (ERP) platform designed to modernize the administrative and financial workflows of the **Ethiopian Orthodox Tewahedo Church (EOTC)**. 

As one of the world's oldest Christian institutions, the EOTC manages a vast network of dioceses, monasteries, and parishes. This project aims to bridge the gap between ancient tradition and modern efficiency by providing a secure, transparent, and audit-ready digital ecosystem.

---

## 📁 Project Documentation (`docs/`)

All project documentation has been organized into dedicated subdirectories within the [`docs/`](docs/) folder per instructor guidelines:

- 📑 **Project Management**: [`docs/project-management/`](docs/project-management/)
  - [`15_DAY_ACCELERATED_PLAN.md`](docs/project-management/15_DAY_ACCELERATED_PLAN.md)
  - [`GROUP_AGILE_WORKFLOW.md`](docs/project-management/GROUP_AGILE_WORKFLOW.md)
  - [`PROJECT_PROPOSAL.md`](docs/project-management/PROJECT_PROPOSAL.md)
- 🏗️ **Architecture**: [`docs/architecture/`](docs/architecture/)
  - [`SYSTEM_ARCHITECTURE.md`](docs/architecture/SYSTEM_ARCHITECTURE.md)
- ⚙️ **Setup & Installation**: [`docs/setup/`](docs/setup/)
  - [`SETUP_AND_RUN_GUIDE.md`](docs/setup/SETUP_AND_RUN_GUIDE.md)
- 🔐 **Technical & Security**: [`docs/technical/`](docs/technical/)
  - [`SECURITY_AND_RBAC_POLICY.md`](docs/technical/SECURITY_AND_RBAC_POLICY.md)
- ✨ **Features & Modules**: [`docs/features/`](docs/features/)
  - [`MODULES_OVERVIEW.md`](docs/features/MODULES_OVERVIEW.md)
- ✅ **Quality & Testing**: [`docs/quality/`](docs/quality/)
  - [`TESTING_AND_ACCEPTANCE_PLAN.md`](docs/quality/TESTING_AND_ACCEPTANCE_PLAN.md)
- 📸 **Media & Screenshots**: [`image/`](image/)

---

## 👥 Group 4 — Equal 3-Member Student Contribution Table

| Student Name / Username | Student ID | Work Allocation (%) | Module Responsibility | GitHub Fork Repository | Active Branch |
| :--- | :--- | :---: | :--- | :--- | :--- |
| **Member 1 (kura458)** | `ID/XXXX/15` | **33.3%** | Core System Architecture, JWT Auth, 4-Tier RBAC & Security Guards | [kura458/ORTHODOXAPP2](https://github.com/kura458/ORTHODOXAPP2) | `feature/member1-rbac-auth` |
| **Member 2 (biniyamagegnehu)** | `ID/XXXX/15` | **33.3%** | Financial Ledger (Income/Expense), Multi-Currency Rate Engine & Offline Sync Queue | [biniyamagegnehu/ORTHODOXAPP2](https://github.com/biniyamagegnehu/ORTHODOXAPP2) | `feature/member2-ledger-sync` |
| **Member 3 (Ruhama27)** | `ID/XXXX/15` | **33.3%** | Digitized *Chure* Mutual Aid, SignalR Live Hub & Multilingual Localization Engine | [Ruhama27/ORTHODOXAPP2](https://github.com/Ruhama27/ORTHODOXAPP2) | `feature/member3-chure-localization` |

---

## 🌿 Standard Git Branching & GitHub Issues Workflow

Group 4 adheres strictly to the lecturer's mandatory Git branching workflow:

```
  main (Stable Release)
   ▲
   │ (Pull Request after Testing)
  develop (Ongoing Integration Branch)
   ▲
   ├─────── feature/member1-rbac-auth (kura458 - 33.3%)
   ├─────── feature/member2-ledger-sync (biniyamagegnehu - 33.3%)
   └─────── feature/member3-chure-localization (Ruhama27 - 33.3%)
```

1. **`main`**: Contains stable release code.
2. **`develop`**: Created from `main` for ongoing integration.
3. **`feature/*`**: Branch created from `develop` for assigned member tasks.
4. **Pull Requests (PR)**: All feature branches target `develop` via PRs, requiring code review and conflict resolution before merging.
5. **GitHub Issues**: Enabled on the repository for sprint tracking, issue discussion, and progress checks.
6. **Instructor Collaborators**: `@DbuWo1919` and `@esti-tech` added as repository collaborators for guidance and progress reviews.

---

## 🔄 Agile Development & 3-4 Day Sprint Cycles

Group 4 follows an **Agile methodology** with regular code reviews every 3–4 days across all 3 team members:

```mermaid
graph LR
    Sprint1["Sprint 1 (Days 1-4)<br/>RBAC & Database Audit<br/>(kura458 Lead)"] --> Check1["Progress Check 1"]
    Check1 --> Sprint2["Sprint 2 (Days 5-8)<br/>Ledger, Approvals & Offline Sync<br/>(biniyamagegnehu Lead)"]
    Sprint2 --> Check2["Progress Check 2"]
    Check2 --> Sprint3["Sprint 3 (Days 9-12)<br/>Chure Module & Multilingual Engine<br/>(Ruhama27 Lead)"]
    Sprint3 --> Check3["Progress Check 3"]
    Check3 --> Sprint4["Sprint 4 (Days 13-15)<br/>Testing, Video Demo & Release<br/>(Equal Team Effort)"]
```

---

## 📸 Screenshots

| Splash Screen | Login Interface | National Dashboard (Synod) |
| :---: | :---: | :---: |
| ![Splash](image/photo_2026-05-09_12-38-50.jpg) | ![Login](image/photo_2026-05-09_12-39-39.jpg) | ![Dashboard](image/photo_2026-05-09_12-40-05.jpg) |

*(Additional screenshots available in the `image/` directory)*

---

## ✨ Key Features & Existing System Improvements

- **Focused Improvement of Existing Code**: Rather than rewriting from scratch, this project improves existing Room DAOs, Retrofit services, Compose screens, and .NET controllers.
- **Ecclesiastical Hierarchy**: Role-based access for Synod Admins, Diocese Bishops, Parish Priests, and Accountants.
- **Financial Transparency**: Real-time tracking of Income (Tithe, Donations) and Expenses with multi-stage approval workflows.
- **Chure Management**: Digitized traditional mutual aid groups with automated contribution tracking and payouts.
- **Offline-First Synchronization**: Two-way sync queue between Android Room SQLite and ASP.NET Core Web API.
- **Multilingual Support**: Support for 15+ Ethiopian languages (Amharic, Ge'ez, Afan Oromo, Tigrinya, etc.).

---

## 📹 Video Demonstration & Running Project Guidelines

- **Video Demo**: A full video walkthrough demonstrating the running app with equal participation from all 3 members.
- **Location**: [`demo/project_demo_video.mp4`](demo/project_demo_video.mp4) *(or linked via YouTube/Drive in submission)*.

---

## 📦 Download Latest Release APK
A pre-compiled release version of the application is available for evaluation on GitHub Releases:
- **Location:** [GitHub Releases](https://github.com/kura458/ORTHODOXAPP2/releases)

---

## 🚀 Build & Run Instructions

### Prerequisites
- **Android Studio**: Koala | 2024.1.1 or newer.
- **JDK**: Version 17.
- **Android SDK**: API Level 34 (Android 14).

### Setup & Execution
1. **Clone/Fork the Repository**:
   ```bash
   git clone https://github.com/kura458/ORTHODOXAPP2.git
   ```
2. **Open in Android Studio**:
   - File -> Open -> Select project directory.
   - Sync Gradle files.
3. **Configure Backend (.NET Web API)**:
   - Ensure `EOC-Finance-API` is running locally or set backend server URL in `NetworkClient.kt`.
4. **Run on Emulator / Physical Device**:
   - Launch app on Pixel emulator or connected Android device.

### Default Credentials (for testing)
- **Email**: `superadmin@church.com`
- **Password**: `Super@123`

---
© 2026 Group 4 — Managed with Faith, Integrity & Transparency.
