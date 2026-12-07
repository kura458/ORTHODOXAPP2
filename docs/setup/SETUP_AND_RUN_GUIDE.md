# Setup and Run Guide

## Prerequisites
- **Android Studio**: Ladybug / Koala (2024.1+)
- **JDK**: JDK 17
- **Android SDK**: API Level 34 (Android 14)
- **Backend Environment**: .NET 8.0 SDK & Microsoft SQL Server

## Running the Android App
1. Open Android Studio -> Select `File -> Open` -> Select the `ORTHODOXAPP2` project directory.
2. Sync Gradle dependencies.
3. Select an Android Emulator (API 34) or connected device.
4. Click **Run (Play ▶️)**.

## Running the Backend API
1. Navigate to the `EOC-Finance-API` directory:
   ```bash
   cd EOC-Finance-API
   ```
2. Restore dependencies and run the API:
   ```bash
   dotnet restore
   dotnet run
   ```
