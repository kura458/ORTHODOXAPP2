# Testing and Acceptance Plan

## Automated Test Suites

| Layer | Command | Verified Coverage |
| :--- | :--- | :--- |
| **Backend Integration (`EOC-Finance-API.Tests`)** | `dotnet test EOC-Finance-API.Tests/EOC-Finance-API.Tests.csproj` | **12/12 passing** via `WebApplicationFactory<Program>`: login & inactive users, `401` fallback auth, 6-role RBAC (`AUDITOR` read-only, `TREASURER` cannot approve), `ChurchId` & `DioceseId` isolation, invalid amounts, `SUBMITTED`-only state guards (`409`), self-approval denial (`403`), mandatory rejection reason (`400`), approved-only totals, `ClientTransactionId` idempotency, `MemberContribution` validation, login rate limiting (`429`), and scoped `/api/v1/financial/audit-logs`. |
| **Android JVM Unit Tests** | `./gradlew testDebugUnitTest --no-daemon --max-workers=2` | `AuthViewModelUnitTest`, `SecurityAndSyncUnitTest`, `SyncExtendedUnitTest`, `AppDatabaseAndModelUnitTest`, `LocalizationUnitTest`, `ValidationUnitTest`, and `ExampleUnitTest` — **BUILD SUCCESSFUL**. |
| **Android Lint & Release Gate** | `./gradlew lintDebug assembleRelease --no-daemon --max-workers=2` | `lintDebug` (**0 errors**), R8 minification (`minifyReleaseWithR8`), resource shrinking, and signed `app-release.apk`. |
| **Android Instrumented Tests (`androidTest`)** | `./gradlew connectedDebugAndroidTest` / `am instrument` | `RoomInstrumentedTest` & `ExampleInstrumentedTest` (**2/2 passed** on `emulator-5554`), plus `RoomMigrationTest` (`MIGRATION_25_26` data-preservation test compiled via `compileDebugAndroidTestKotlin`). |

## Remaining Manual / Live Verification
- Run an end-to-end smoke test of the Android debug client against a live `EOC-Finance-API` + SQL Server instance.
- Run `RoomMigrationTest` on an Android 14–16 emulator/device (`Pixel_10a` Android 17 preview hits an Espresso `InputManager.getInstance()` reflection issue).
