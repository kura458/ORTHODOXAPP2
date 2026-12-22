# Testing and Acceptance Plan

## Executed & Verified Test Suites

| Layer | Command | Actual Executed Results |
| :--- | :--- | :--- |
| **Backend Integration (`EOC-Finance-API.Tests`)** | `dotnet test EOC-Finance-API.Tests/EOC-Finance-API.Tests.csproj --no-restore` | **52/52 passing** via `WebApplicationFactory<Program>` and SQLite: 7-role RBAC, unknown role ID rejection (`401`), independent `FINANCIAL_CONTROLLER` approval vs. audit permissions, immediate permission revocation (`403`), creator/approver/auditor separation of duties (`403 SELF_AUDIT_NOT_ALLOWED`), 5-level hierarchy & structured `DepartmentId` isolation, `DRAFT`/`REJECTED`-only editing (`409`), legacy 9→7 role migration on DB copy, 20-table backup & separate-DB restore, multi-device sync UUID idempotency, payment ownership, CSV report export, and SignalR `/liveDashboardHub` auth/scope. |
| **Android JVM Unit Tests** | `.\gradlew.bat testDebugUnitTest --no-daemon --max-workers=2` | **17/17 passing** (`AuthViewModelUnitTest`, `SecurityAndSyncUnitTest`, `SyncExtendedUnitTest`, `AppDatabaseAndModelUnitTest`, `LocalizationUnitTest`, `ValidationUnitTest`, `ExampleUnitTest`) — **BUILD SUCCESSFUL**. |
| **Android Kotlin Compilation** | `.\gradlew.bat compileDebugKotlin` | **BUILD SUCCESSFUL** with `BigDecimal` Room `TypeConverter` (`MIGRATION_28_29`), `MoneyUtils`, `SignalRManager`, and `FinanceRepository` payment queueing. |

## Unexecuted Suites & Limitations (Requires Live Environment)
- **Android Instrumented Tests (`connectedDebugAndroidTest`)**: **Not executed in the current environment** (no `adb` / Android emulator running). Run `.\gradlew.bat connectedDebugAndroidTest --no-daemon --max-workers=2` with an emulator attached to execute `RoomInstrumentedTest`, `RoomMigrationTest`, and `ExampleInstrumentedTest`.
- **Android Release Build (`assembleRelease`)**: Not executed in the final pass; run before production APK distribution.
- **Live Server Smoke Test**: Verify Android debug client end-to-end against a live `EOC-Finance-API` + SQL Server instance.
