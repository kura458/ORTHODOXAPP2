# Testing and Acceptance Plan

## Executed & Verified Test Suites

### Latest Verified Run (2026-12-23)

| Layer | Command | Actual Executed Results |
| :--- | :--- | :--- |
| **Backend Integration (`EOC-Finance-API.Tests`)** | `dotnet test EOC-Finance-API.Tests/EOC-Finance-API.Tests.csproj -p:RestoreFallbackFolders=""` | **59/59 passing** (0 failed, 0 skipped) via `WebApplicationFactory<Program>` and SQLite: 7-role RBAC, unknown role ID rejection (`401`), scoped/anti-escalation permission grant & revocation (`403`), independent `FINANCIAL_CONTROLLER` approval vs. audit permissions, immediate permission revocation (`403`), creator/approver/auditor separation of duties (including `SYNOD_ADMIN`), 5-level hierarchy & structured `DepartmentId` isolation (totals, edits, queries, reports), `DRAFT`/`REJECTED`-only editing (`409`), legacy 9→7 role migration on DB copy, 20-table backup & separate-DB restore, multi-device sync UUID idempotency, payment process UUID idempotency & webhook exception safety, CSV formula-injection protection, and SignalR `/liveDashboardHub` auth/scope. |
| **Android JVM Unit Tests** | `.\gradlew.bat testDebugUnitTest --no-daemon --max-workers=2` | **24/24 passing** (0 failed, 0 errors, 0 skipped: `AppDatabaseAndModelUnitTest` 2, `AuthViewModelUnitTest` 2, `SecurityAndSyncUnitTest` 7, `SyncExtendedUnitTest` 7, `ValidationUnitTest` 4, `LocalizationUnitTest` 1, `ExampleUnitTest` 1) — **BUILD SUCCESSFUL**. |
| **Android Kotlin Compilation** | `.\gradlew.bat compileDebugKotlin --no-daemon --max-workers=2` | **BUILD SUCCESSFUL** with `BigDecimal` Room `TypeConverter` (`MIGRATION_28_29`), `MoneyUtils`, `SignalRManager`, `FinanceRepository` payment queueing, 7-role `NavGraph` routing, and permission-gated `ApprovalsScreen`. |
| **Android Release Build (`assembleRelease`)** | `.\gradlew.bat assembleRelease --no-daemon --max-workers=2 "-Dorg.gradle.jvmargs=-Xmx3072m -XX:MaxMetaspaceSize=768m"` | **Blocked**: Executed; `:app:compileReleaseKotlin` and `:app:compileReleaseJavaWithJavac` succeeded, but the build stalled (>3m40s) during `:app:minifyReleaseWithR8` / `:app:lintVitalAnalyzeRelease` (R8, shrinking, and lint remain enabled). |

### Historical Baseline (Phase 2–3)
- Earlier Phase 2–3 verification recorded **55/55** backend tests passing and **17/17** Android JVM unit tests passing prior to Phase 4, Phase 5/5.1, Batch 2 CSV, and Batch 3 UI/route-guard additions.

## Unexecuted Suites & Limitations (Requires Live Environment)
- **Android Instrumented Tests (`connectedDebugAndroidTest`)**: **Not executed** because no Android emulator or physical device (`adb`) was available in this environment. Run `.\gradlew.bat connectedDebugAndroidTest --no-daemon --max-workers=2` with an emulator attached to execute `RoomInstrumentedTest`, `RoomMigrationTest`, and `ExampleInstrumentedTest`.
- **Live Payment Gateway & Server Smoke Test**: Live external payment gateway sandbox callbacks and live emulator + SQL Server end-to-end smoke testing were not performed.
