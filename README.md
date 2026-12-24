# Financial Management System for the Ethiopian Orthodox Church
## Comprehensive Ecclesiastical Administration & Transparency Platform (ORTHODOXAPP2)

### ✝️ About This Project
**Tewahedo Connect (ORTHODOXAPP2)** is a specialized financial management platform designed to modernize the administrative and financial workflows of the **Ethiopian Orthodox Tewahedo Church (EOTC)**.

This graduation MVP improves the existing **ORTHODOXAPP2** Android application and **ASP.NET Core Web API (.NET 8)** backend with server-side role authorization, local-church tenant isolation, approval workflows with separation of duties, audit logging, and durable offline synchronization.

---

## 📁 Project Documentation (`docs/`)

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
  - [`API_CONTRACT.md`](docs/technical/API_CONTRACT.md)
  - [`PRODUCTION_READINESS_AND_RUNBOOK.md`](docs/technical/PRODUCTION_READINESS_AND_RUNBOOK.md)
- ✨ **Features & Modules**: [`docs/features/`](docs/features/)
  - [`MODULES_OVERVIEW.md`](docs/features/MODULES_OVERVIEW.md)
- ✅ **Quality & Testing**: [`docs/quality/`](docs/quality/)
  - [`TESTING_AND_ACCEPTANCE_PLAN.md`](docs/quality/TESTING_AND_ACCEPTANCE_PLAN.md)
- 📸 **Media & Screenshots**: [`image/`](image/)

---

## 👥 Group 4 — Team Contribution Table

| Team Member | GitHub Username | Assigned Module & Verified Responsibilities | GitHub Fork Repository | Active Branch |
| :--- | :--- | :--- | :--- | :--- |
| **Kura** | `kura458` | **Security, Auth, RBAC & Release Hardening**: Initial 6-role (later expanded to 7-role) ecclesiastical RBAC (`AppRoles`), server-side `ChurchScopeService` isolation, JWT auth & login rate limiting (`429`), login audit logging, `/api/v1/` versioning, non-blocking `BackgroundLogService`, `ProblemDetails` exception handling, Android `EncryptedSharedPreferences`, HTTPS-only release config, R8 & signing config, API contract & runbook docs | [kura458/ORTHODOXAPP2](https://github.com/kura458/ORTHODOXAPP2) | `feature/member1-rbac-auth` |
| **Biniyam** | `biniyamagegnehu` | **Financial Ledger, Workflows & Offline Sync**: Income, Expense & `MemberContribution` APIs, request DTOs (`Create*Request`), `decimal(18,2)` precision, `RowVersion` optimistic concurrency, `SUBMITTED`-only approval/rejection with separation of duties, `ClientTransactionId` idempotency, church-scoped `audit-logs`, EF Core migrations, Room `MIGRATION_25_26`, and durable `WorkManager` offline sync (`SyncManager`, `SyncWorker`, `FinancialSyncService`) | [biniyamagegnehu/ORTHODOXAPP2](https://github.com/biniyamagegnehu/ORTHODOXAPP2) | `feature/member2-ledger-sync` |
| **Ruhama** | `Ruhama27` | **Automated Testing, QA & Localization/Cleanup**: `EOC-Finance-API.Tests` xUnit integration suite (12 tests covering auth, 6 roles, church/diocese isolation, state guards, separation of duties, idempotency, contributions, rate limiting & audit logs), Android unit/ViewModel/sync tests (`AuthViewModelUnitTest`, `SyncExtendedUnitTest`, `SecurityAndSyncUnitTest`, `AppDatabaseAndModelUnitTest`), Room instrumented & migration tests (`RoomInstrumentedTest`, `RoomMigrationTest`), duplicate package/repo cleanup, and Amharic localization resources (`values-am`) | [Ruhama27/ORTHODOXAPP2](https://github.com/Ruhama27/ORTHODOXAPP2) | `feature/member3-chure-localization` |

---

## 🌿 Standard Git Branching & GitHub Issues Workflow

Group 4 adheres strictly to the mandatory Git branching workflow:

```
  main (Stable Release)
   ▲
   │ (Pull Request after Testing)
  develop (Ongoing Integration Branch)
   ▲
   ├─────── feature/member1-rbac-auth (Kura - kura458)
   ├─────── feature/member2-ledger-sync (Biniyam - biniyamagegnehu)
   └─────── feature/member3-chure-localization (Ruhama - Ruhama27)
```

1. **`main`**: Contains stable, tested release code.
2. **`develop`**: Created from `main` for ongoing integration.
3. **`feature/*`**: Branched from `develop` for each member's assigned tasks.
4. **Pull Requests (PR)**: All feature branches target `develop` via PRs with code review, build/test verification, and conflict resolution before merging.
5. **GitHub Issues**: Enabled on the repository for sprint tracking, issue discussion, and weekly progress checks.
6. **Instructor Collaborators**: `@DbuWo1919` and `@esti-tech` added as repository collaborators for guidance and progress reviews.

---

## 🔄 Agile Development & Weekly Sprint Cycles

Group 4 follows an **Agile methodology** with weekly progress reviews and proportional contributions across all 3 members:

```mermaid
graph LR
    Sprint1["Sprint 1<br/>Auth, 6-Role RBAC & Tenant Scoping<br/>(Kura Lead)"] --> Check1["Progress Check 1"]
    Check1 --> Sprint2["Sprint 2<br/>Ledger, Idempotency & WorkManager Sync<br/>(Biniyam Lead)"]
    Check1 --> Sprint3["Sprint 3<br/>API/Android Tests, Cleanup & Localization<br/>(Ruhama Lead)"]
    Sprint2 --> Check2["Progress Check 2"]
    Sprint3 --> Check2
    Check2 --> Sprint4["Sprint 4<br/>End-to-End Device Testing, Video Demo & Release<br/>(Equal Team Effort)"]
```

---

## 📸 Screenshots

| Splash Screen | Login Interface | National Dashboard (Synod) |
| :---: | :---: | :---: |
| ![Splash](image/photo_2026-05-09_12-38-50.jpg) | ![Login](image/photo_2026-05-09_12-39-39.jpg) | ![Dashboard](image/photo_2026-05-09_12-40-05.jpg) |

*(Additional screenshots available in the `image/` directory)*

---

## ✨ Key Features & Scope Status

### Implemented (Verified in Current Codebase)
- **7-Role RBAC & Centralized Permissions**: Server-enforced `SYNOD_ADMIN`, `DIOCESE_ADMIN`, `INTERMEDIATE_UNIT_ADMIN`, `CHURCH_ADMIN`, `TREASURER`, `FINANCIAL_CONTROLLER`, and `MEMBER` roles (`AppRoles.cs`) with 13 centralized permissions (`AppPermissions.cs`), DB-backed `UserPermissions` grant/revocation evaluated per request, and fail-closed unknown role ID handling.
- **5-Level Organizational Hierarchy**: `Holy Synod` → `Diocese` → `IntermediateUnit` → `Church` → `ChurchDepartment` modeled in EF Core (`Hierarchy.cs`) and Android Room v29 (`Entities.kt`), with structured `DepartmentId` foreign keys on `Income`, `Expense`, and `Budget`.
- **Financial Ledger, Exact Decimal & Separation of Duties**: Backend `decimal(18,2)` and Android `BigDecimal` Room/DTO representation for `Income`, `Expense`, and `Payment` (`MoneyTypeConverters`, `MoneyUtils`), `DRAFT` → `SUBMITTED` → `APPROVED` / `REJECTED` workflow, creator/approver/auditor separation of duties, and `DRAFT`/`REJECTED`-only editing.
- **Payment Idempotency & Durable Offline Sync**: Persisted UUID `ClientTransactionId` queuing in `FinanceRepository` + `SyncManager` + `SyncWorker` (`WorkManager`), with server-side `(ChurchId, ClientTransactionId)` uniqueness.
- **Backup, Reporting & SignalR**: Encrypted 20-table JSON backup/restore (`BackupService.cs`), scoped daily/monthly/yearly/department/hierarchy reports + CSV export (`/api/v1/report/church/{churchId}/export`), and scope-checked SignalR `/liveDashboardHub`.
- **Automated Verification**: **59/59** xUnit backend integration tests (`EOC-Finance-API.Tests`) and **24/24** Android JVM unit tests (`testDebugUnitTest`).

### Partially Implemented
- **Android Monetary Representation**: Core synced tables (`Income`, `Expense`, `Payment`) and API DTOs use `BigDecimal`, while secondary local-only Room tables (`Account`, `Budget`, `Employee`, `Salary`, `ChureGroup`, `ChurchAsset`) still use `Double`.
- **Android Hierarchy UI**: Room entities, DAOs, and API models support `IntermediateUnit` and `ChurchDepartment`, while dedicated UI management/dropdowns for Intermediate Units and Departments remain minimal.
- **Android Database Encryption**: `DatabaseKeyManager` exists, while `AppDatabase` currently uses standard SQLite without active SQLCipher linkage.

### Not Implemented / Blocked / Untested in Current Environment
- **Downloadable PDF Report Files**: `/api/v1/report/church/{churchId}/export` outputs CSV; server-side PDF file generation is not implemented.
- **Emulator Instrumentation & Live Gateway Testing**: `connectedDebugAndroidTest` was not performed because no Android emulator or physical device (`adb`) was available in this environment, and live external payment gateway sandbox callbacks were not executed.
- **Android Release APK (`assembleRelease`)**: Executed (`compileReleaseKotlin` and `compileReleaseJavaWithJavac` passed), but stalled during `:app:minifyReleaseWithR8` / `:app:lintVitalAnalyzeRelease` (R8, shrinking, and lint remain enabled).

### Planned Improvements
- **Traditional *Chure* Mutual Aid & National Analytics**: Deferred pending church stakeholder policy validation.
- **Full SQLCipher Integration, Multi-Device Conflict UI & 15+ Language Expansion**: Planned for post-MVP production phases (English + Amharic `values-am` included).

---

## 📹 Video Demonstrations

- **Baseline App Video (Original `upstream/ortho` on Physical Device)**: *(Add YouTube/Drive link or `demo/baseline_video.mp4` here)*
- **Final Group 4 MVP Demo Video (All 3 Members)**: *(Add YouTube/Drive link or `demo/project_demo_video.mp4` here)*

---

## 📦 Download Latest Release APK
Signed release APKs are distributed via **GitHub Releases** (never committed to source control):
- **Location:** [GitHub Releases](https://github.com/kura458/ORTHODOXAPP2/releases)

---

## 🚀 Build & Run Instructions

### Prerequisites
- **Android Studio**: Koala | 2024.1.1 or newer
- **JDK**: Version 17
- **Android SDK**: `compileSdk` 35 / `targetSdk` 35 (`minSdk` 24)
- **.NET SDK**: .NET 8.0+ (`dotnet ef` for database migrations)
- **Database**: SQL Server (local or Azure SQL)

### Setup & Execution
1. **Clone the Repository**:
   ```bash
   git clone https://github.com/kura458/ORTHODOXAPP2.git
   ```
2. **Configure & Run Backend (`EOC-Finance-API`)**:
   ```powershell
   dotnet user-secrets set "Jwt:Key" "<YOUR_32_PLUS_CHAR_DEV_SECRET>" --project EOC-Finance-API/EOC-Finance-API.csproj
   dotnet ef database update --project EOC-Finance-API/EOC-Finance-API.csproj
   dotnet run --project EOC-Finance-API/EOC-Finance-API.csproj
   ```
3. **Verify Automated Tests**:
   ```powershell
   dotnet test EOC-Finance-API.Tests/EOC-Finance-API.Tests.csproj
   ./gradlew testDebugUnitTest lintDebug --no-daemon --max-workers=2
   ```
4. **Run Android App**:
   - Open the project in Android Studio, sync Gradle, and run on an emulator (`http://10.0.2.2:5000/api/` in debug builds) or a physical device (LAN/`adb reverse` in debug builds). Start the API first with `ASPNETCORE_ENVIRONMENT=Development` on port `5000`.
   - For signed release builds, configure a gitignored `keystore.properties` in the project root and run `./gradlew assembleRelease`.

---
© 2026 Group 4 — Managed with Faith, Integrity & Transparency.
