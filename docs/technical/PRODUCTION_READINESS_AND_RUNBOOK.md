# Production Readiness, Stakeholder Policy & Operations Runbook

This document captures the **P3 Production Hardening** and **SRS Section 12.1** governance requirements before deploying **Tewahedo Connect** with real church data.

---

## 1. Stakeholder Policy Confirmation Checklist (`SRS 12.1`)

Before production rollout, obtain written confirmation from authorized church leadership and the supervising instructor for:

- [ ] **Official Categories**: Approved list of local-church Income (e.g., *Tithe*, *Offering*, *Donation*, *Asset Sale*), Expense (*Maintenance*, *Salary*, *Charity*, *Projects*), and Contribution categories.
- [ ] **Role & Multi-Role Rules**: Confirm which officers hold `CHURCH_ADMIN`, `TREASURER`, `APPROVER`, and `AUDITOR`, and whether one person may hold multiple roles.
- [ ] **Single-Officer Church Policy**: Documented alternative approval procedure if a parish has only one financial officer (never silently disable creator/approver separation in code).
- [ ] **Currency & Accounting Periods**: Operating currency (`ETB`), multi-currency conversion rules, and fiscal year/month close dates.
- [ ] **Receipt & Reversal Policy**: Receipt numbering rules, required supporting attachments, and reversal/adjustment workflow for approved records.
- [ ] **Ethiopian Calendar**: Confirm whether Ethiopian calendar display/conversion is required alongside UTC storage.
- [ ] **Data Retention & Privacy**: Retention duration for financial records and audit logs, plus user account deactivation policy.

---

## 2. Secret Rotation & Environment Configuration (`B.5`)

1. **Rotate Any Previously Committed Credentials**:
   - Generate a new cryptographically random 64-character `Jwt:Key`.
   - Reset any SQL Server / admin passwords that appeared in earlier commits or local dev configs.
2. **Local Development (`dotnet user-secrets`)**:
   ```powershell
   dotnet user-secrets set "Jwt:Key" "<NEW_LOCAL_DEV_KEY>" --project EOC-Finance-API/EOC-Finance-API.csproj
   ```
3. **Production Environment Variables / Key Vault** *(never commit to `appsettings.Production.json`)*:
   ```powershell
   $env:Jwt__Key = "<PRODUCTION_64_CHAR_SECRET>"
   $env:ConnectionStrings__DefaultConnection = "Server=tcp:<server>,1433;Initial Catalog=EOCFinanceProd;User ID=<user>;Password=<password>;Encrypt=True;TrustServerCertificate=False;"
   ```
4. **Android Release Signing**:
   - Keep `tewahedo-release.keystore` and `keystore.properties` outside Git (`.gitignore`d) and distribute signed APKs via **GitHub Releases**.

---

## 3. Database Migration, Backup & Recovery (`NFR-014`)

- **Apply EF Core Migrations**:
  ```powershell
  dotnet ef database update --project EOC-Finance-API/EOC-Finance-API.csproj
  ```
- **Automated Daily Backups**:
  - Enable encrypted SQL Server / Azure SQL automated backups with point-in-time restore (PITR).
  - Run a monthly **restoration drill** into a staging database and verify row counts and audit log integrity before signing off.

---

## 4. Device Loss & Session Revocation

- If a treasurer/approver device is lost or stolen:
  1. Immediately set `User.IsActive = false` in SQL Server (blocks new logins and records `LOGIN_INACTIVE` in `AuditLogs`).
  2. Rotate the user's password and review `GET /api/v1/financial/audit-logs` for any suspicious activity.
  3. On the Android device, `Logout` clears `EncryptedSharedPreferences` (`OrthodoxAppSecurePrefs`) and local session state.
