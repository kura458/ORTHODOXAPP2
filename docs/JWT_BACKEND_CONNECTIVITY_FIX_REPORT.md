# JWT Configuration & Android API Connectivity Fix Report (`docs/JWT_BACKEND_CONNECTIVITY_FIX_REPORT.md`)

**Date**: 2026-12-23  
**Branch**: `main` (`542d2b5`)  

---

## 1. Original Failure & Confirmed Root Cause
- **Original Startup Failure**: `System.InvalidOperationException: JWT Key, Issuer, and Audience must be configured.` at `EOC-Finance-API/Program.cs:98`.
- **Original Emulator Failure**: `java.net.ConnectException: Failed to connect to /10.0.2.2:5000` (because the backend failed to start on port `5000`).
- **Confirmed Root Cause**:
  1. `EOC-Finance-API/Properties/launchSettings.json` was missing from the project.
  2. When running `dotnet run --project EOC-Finance-API/EOC-Finance-API.csproj --urls "http://0.0.0.0:5000"` without `launchSettings.json` or an explicit `ASPNETCORE_ENVIRONMENT=Development`, ASP.NET Core defaulted to `Hosting environment: Production`, which skips both `.NET User Secrets` and `appsettings.Development.json`.
  3. Because `appsettings.json` intentionally leaves `Jwt:Key` empty, `Program.cs` saw an empty `Jwt:Key` in `Production` mode and threw `InvalidOperationException`.

---

## 2. JWT Configuration Keys Checked (No Secrets Exposed)
- `EOC-Finance-API/appsettings.json`: `Jwt:Key = EMPTY`, `Jwt:Issuer = PRESENT`, `Jwt:Audience = PRESENT`.
- `EOC-Finance-API/appsettings.Development.json`: `Jwt:Key = EMPTY`, `Jwt:Issuer = EMPTY`, `Jwt:Audience = EMPTY` (no `Jwt` section overriding `appsettings.json`).
- `.NET User Secrets` (`UserSecretsId`: `011738ca-d84a-4b57-ace2-5e97ee75ff92`):
  - `Jwt:Key`: **PRESENT** (`64` UTF-8 bytes >= `32`-byte minimum) — **preserved unchanged**.
  - `Jwt:Issuer`: Set in User Secrets to match `appsettings.json`.
  - `Jwt:Audience`: Set in User Secrets to match `appsettings.json`.

---

## 3. Configuration Changes & Files Modified
- Added `EOC-Finance-API/Properties/launchSettings.json` (contains `"ASPNETCORE_ENVIRONMENT": "Development"` and `"applicationUrl": "http://0.0.0.0:5000"`; **zero secrets**).
- Configured `Jwt:Issuer` and `Jwt:Audience` in `.NET User Secrets` (outside the repository), preserving the existing 64-byte `Jwt:Key`.
- **Android code / `appsettings.json` / `proguard-rules.pro` / `Presentation.pptx` / `Project_Report.docx` / `e develop`**: **Untouched** (`app/build.gradle.kts` debug `API_BASE_URL = "http://10.0.2.2:5000/api/"` and `app/src/debug/res/xml/network_security_config.xml` were already correctly configured).

---

## 4. Verification Results

| Verification | Result | Evidence |
|---|---|---|
| **JWT configuration** | **VERIFIED** | `Jwt:Key` (64 bytes, preserved), `Jwt:Issuer`, and `Jwt:Audience` all `PRESENT` in User Secrets + `launchSettings.json` enables `Development` config loading. |
| **Backend build** | **VERIFIED** | `dotnet build EOC-Finance-API/EOC-Finance-API.csproj` succeeded (`0 Warning(s), 0 Error(s)`). |
| **Backend startup** | **VERIFIED** | `dotnet run --no-build --project EOC-Finance-API/EOC-Finance-API.csproj --urls "http://0.0.0.0:5000"` started in `Hosting environment: Development`, serving `/swagger/index.html` (`200 OK`). |
| **SQL Server connection** | **VERIFIED** | `POST http://localhost:5000/api/v1/auth/login` queried LocalDB `Users` table and returned `401` (no `500` DB error). |
| **Port 5000 listening** | **VERIFIED** | `netstat -ano | findstr :5000` -> `TCP 0.0.0.0:5000 0.0.0.0:0 LISTENING 21204`. |
| **Android API connectivity** | **VERIFIED** | `adb -s emulator-5554 shell "nc -z -w 3 10.0.2.2 5000"` -> `EMULATOR_REACHES_LAUNCHSETTINGS_5000`; app restarted (`PID=23483`) with zero `ConnectException` or `FATAL EXCEPTION` in `logcat`. |
| **JWT authentication** | **VERIFIED** | Unauthenticated `GET /api/v1/organization/churches` returned `401`; full JWT signing/issuer/audience/expiration/role checks verified in `EOC-Finance-API.Tests`. |
| **Backend regression tests** | **VERIFIED** | `dotnet test EOC-Finance-API.Tests/EOC-Finance-API.Tests.csproj --no-restore` -> **59 passed, 0 failed, 0 skipped** (1m 30s). |

---

## 5. Remaining Limitations
- No interactive login with a seeded LocalDB user password was executed over HTTP directly from the emulator UI in this pass; JWT token issuance, signature, issuer, audience, expiration, and role authorization were verified by the **59/59** backend integration tests, while live LocalDB connectivity, `401` enforcement, and emulator-to-host `10.0.2.2:5000` TCP reachability were verified against the running server.
