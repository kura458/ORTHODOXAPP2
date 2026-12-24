# Setup and Run Guide

## Prerequisites
- **Android Studio**: Koala | 2024.1.1 or newer
- **JDK**: Version 17
- **Android SDK**: `compileSdk` 35 / `targetSdk` 35 (`minSdk` 24)
- **Backend Environment**: .NET 8.0+ SDK (`dotnet ef` CLI) & Microsoft SQL Server

## Running the Backend API (`EOC-Finance-API`)
1. Configure a local development JWT signing key (at least 32 bytes) using `dotnet user-secrets` (never commit secrets to `appsettings.json`):
   ```powershell
   dotnet user-secrets set "Jwt:Key" "<YOUR_32_PLUS_CHAR_DEV_SECRET>" --project EOC-Finance-API/EOC-Finance-API.csproj
   ```
2. Apply EF Core migrations to SQL Server:
   ```powershell
   dotnet ef database update --project EOC-Finance-API/EOC-Finance-API.csproj
   ```
3. Run the API and tests:
   ```powershell
   dotnet test EOC-Finance-API.Tests/EOC-Finance-API.Tests.csproj
   dotnet run --project EOC-Finance-API/EOC-Finance-API.csproj --urls "http://0.0.0.0:5000"
   ```

## Running the Android App (`app/`)
1. Open the `ORTHODOXAPP2` root directory in Android Studio and sync Gradle.
2. Debug builds connect to `http://10.0.2.2:5000/api/` on the emulator. Physical phones use the PC LAN address in `local.properties` (`DEBUG_LAN_HOST`) and fall back to USB `adb reverse tcp:5000 tcp:5000` on `http://127.0.0.1:5000/api/`. Debug-only cleartext HTTP is enabled in `app/src/debug/res/xml/network_security_config.xml`.
3. Run unit tests and lint:
   ```powershell
   ./gradlew testDebugUnitTest lintDebug --no-daemon --max-workers=2
   ```
4. For signed release builds (`https://api.tewahedo-finance.org/api/`), create a gitignored `keystore.properties` in the project root and run:
   ```powershell
   ./gradlew assembleRelease --no-daemon --max-workers=2
   ```
