# Critical Remediation Baseline (`docs/CRITICAL_REMEDIATION_BASELINE.md`)

**Date**: 2026-12-23  
**Branch**: `main` (`542d2b5b0944f71847aea08e8d28d8e47837ad35`)  
**Develop**: `86f11757ca2e91be065805f9ce35b88b3d819d13`  

---

## 1. Initial Git & Environment State
- **Working tree**: `M docs/Presentation.pptx`, `M docs/Project_Report.docx`, `?? EOC-Finance-API/Properties/launchSettings.json`, `?? docs/JWT_BACKEND_CONNECTIVITY_FIX_REPORT.md`, `?? "e develop"`.
- **Stashes & Backups**: `stash@{0}`, `backup/pre-push-develop-20261223`, `backup/pre-develop-merge-a422234`, `backup/pre-integration-a422234`, `backup/pre-remediation-e94b0b1` all intact.
- **Backend**: `EOC-Finance-API` listening on `0.0.0.0:5000` (`PID 21204`, `Hosting environment: Development`).
- **Emulator**: `emulator-5554` (`Pixel_10a`) attached (`device`).

## 2. Recorded Baseline Metrics (Pre-Phase 1–7 Remediation)
- **Backend Build & Tests**: `dotnet build` succeeded (`0` errors); `dotnet test` **59/59 passed**.
- **Android Unit Tests & Debug Build**: `testDebugUnitTest` **24/24 passed**; `assembleDebug` **BUILD SUCCESSFUL** (`app-debug.apk` `47,460,799` bytes).
- **Android Instrumentation Tests (`connectedDebugAndroidTest`)**: **2 passed, 2 failed** (`RoomMigrationTest` failed on `INSERT INTO dioceses (id, name, region)` — `table dioceses has no column named region`).
- **Release APK Build (`assembleRelease`)**: **BLOCKED** (stalled >420s inside `:app:minifyReleaseWithR8` on 4-core / 6.9 GB free-RAM host).
- **Room Database**: Version `29`; exported schemas `25.json`–`29.json`; migrations `MIGRATION_25_26`, `26_27`, `27_28`, `28_29`.
