# Financial Management System for the Ethiopian Orthodox Church
## Comprehensive Ecclesiastical Administration & Transparency Platform (ORTHODOXAPP2)

### ✝️ About This Project
**Tewahedo Connect (ORTHODOXAPP2)** is a specialized Enterprise Resource Planning (ERP) platform designed to modernize the administrative and financial workflows of the **Ethiopian Orthodox Tewahedo Church (EOTC)**. 

As one of the world's oldest Christian institutions, the EOTC manages a vast network of dioceses, monasteries, and parishes. This project aims to bridge the gap between ancient tradition and modern efficiency by providing a secure, transparent, and audit-ready digital ecosystem.

---

## 👥 Group 4 — 3-Member Student Index & Work Allocation Table

| Student Name | Student ID | Work Allocation (%) | Module Responsibility | GitHub Fork Repository | Active Branch |
| :--- | :--- | :---: | :--- | :--- | :--- |
| **Member 1 (Lead)** | `ID/XXXX/15` | **75%** | Core Architecture, RBAC, Financial Ledger, Approvals, Offline Sync & SignalR Hub | [Member1/ORTHODOXAPP2](https://github.com/malfiya1212/ORTHODOXAPP2) | `feature/core-system-lead` |
| **Member 2** | `ID/XXXX/15` | **12.5%** | Digitized *Chure* Mutual Aid & Payout Management | [Member2/ORTHODOXAPP2](https://github.com/malfiya1212/ORTHODOXAPP2) | `feature/chure-mutual-aid` |
| **Member 3** | `ID/XXXX/15` | **12.5%** | Multilingual Localization (15+ Languages) & Video Demo | [Member3/ORTHODOXAPP2](https://github.com/malfiya1212/ORTHODOXAPP2) | `feature/localization-demo` |

---

## 🌿 Standard Git Branching & GitHub Issues Workflow

Group 4 adheres strictly to the lecturer's mandatory Git branching workflow:

```
  main (Stable Release)
   ▲
   │ (Pull Request after Testing)
  develop (Ongoing Integration Branch)
   ▲
   ├─────── feature/core-system-lead (Member 1 - 75% Lead)
   ├─────── feature/chure-mutual-aid (Member 2 - 12.5%)
   └─────── feature/localization-demo (Member 3 - 12.5%)
```

1. **`main`**: Contains stable release code.
2. **`develop`**: Created from `main` for ongoing integration.
3. **`feature/*`**: Branch created from `develop` for assigned member tasks.
4. **Pull Requests (PR)**: All feature branches target `develop` via PRs, requiring code review and conflict resolution before merging.
5. **GitHub Issues**: Enabled on the repository for sprint tracking, issue discussion, and progress checks.

---

## 🔄 Agile Development & 3-4 Day Sprint Cycles

Group 4 follows an **Agile methodology** with regular code reviews every 3–4 days across the 3 team members:

```mermaid
graph LR
    Sprint1["Sprint 1 (Days 1-4)<br/>RBAC & Database Audit<br/>(Member 1 Lead)"] --> Check1["Progress Check 1"]
    Check1 --> Sprint2["Sprint 2 (Days 5-8)<br/>Ledger, Approvals & Chure<br/>(Members 1 & 2)"]
    Sprint2 --> Check2["Progress Check 2"]
    Check2 --> Sprint3["Sprint 3 (Days 9-12)<br/>Offline Sync & Localization<br/>(Members 1 & 3)"]
    Sprint3 --> Check3["Progress Check 3"]
    Check3 --> Sprint4["Sprint 4 (Days 13-15)<br/>Testing, Video Demo & Release<br/>(All 3 Members)"]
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

- **Video Demo**: A full video walkthrough demonstrating the running app, user logins across all 4 roles, offline transactions, and real-time dashboard updates.
- **Location**: [`demo/project_demo_video.mp4`](demo/project_demo_video.mp4) *(or linked via YouTube/Drive in submission)*.

---

## 📦 Download Latest Release APK
A pre-compiled release version of the application is available for evaluation:
- **Location:** [`releases/app-release.apk`](releases/app-release.apk)

---

## 🚀 Build & Run Instructions

### Prerequisites
- **Android Studio**: Koala | 2024.1.1 or newer.
- **JDK**: Version 17.
- **Android SDK**: API Level 34 (Android 14).

### Setup & Execution
1. **Clone/Fork the Repository**:
   ```bash
   git clone https://github.com/malfiya1212/ORTHODOXAPP2.git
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
