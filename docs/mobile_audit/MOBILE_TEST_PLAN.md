# Mobile Test Plan (`ORTHODOXAPP2`)

| Test ID | Category | Scenario | Expected Result |
|---|---|---|---|
| `TC-AUTH-01` | Auth | Staff Login (Patriarchate, Diocese, Woreda, Church, Cashier, Controller) | Routes to role + org-scoped dashboard (`ADMIN` by `organizationType`, `CASHIER` → Church, `CONTROLLER` → Approvals). |
| `TC-AUTH-02` | Auth | Member Self-Registration (`RegistrationScreen`) | Creates `MEMBER` (`RoleId=4`) in `PENDING_VERIFICATION`; login returns `403` with server message until approved. |
| `TC-AUTH-03` | Auth | Admin Member Approval & Rejection (`UsersScreen` Pending tab) | Local Church Admin approves (`IsActive=true`) or rejects with mandatory reason (`AuditLog` recorded). |
| `TC-AUTH-04` | Session | Logout & Process Restart | Logout clears `EncryptedSharedPreferences`; protected routes redirect to Login. |
| `TC-RBAC-01` | RBAC | Cross-Organization & Role Escalation | Lower-level Admin cannot view parent/sibling orgs, cannot access national reports/backups (`403`), cannot reset outside-scope passwords (`403`). |
| `TC-ORG-01` | Hierarchy | 4-Level Organization Sync | `GET v1/organization/organizations` syncs `PATRIARCHATE`, `DIOCESE`, `WOREDA`, `LOCAL_CHURCH` without `INTERMEDIATE_UNIT` or duplicates. |
| `TC-SYNC-01` | Offline | Offline Entry & Network Recovery | Income/Expense saved to Room `SyncQueue` with `ClientTransactionId`; `SyncWorker` syncs on reconnect without duplicates. |
| `TC-SYNC-02` | Offline | Network Failure Preservation | Failed sync retains local cached `organizations` and pending `SyncQueue` items. |
| `TC-SYNC-03` | Offline | Sync Status UI (`SyncScreen`) | Displays pending/failed items and supports manual retry. |
| `TC-DB-01` | Database | Room Migration `29 -> 30` | Preserves existing users/transactions; adds `organizations` and normalizes legacy roles. |
| `TC-SEC-01` | Security | Local Storage & Network | Token stored in `EncryptedSharedPreferences`; release builds block cleartext HTTP (`cleartextTrafficPermitted="false"`). |
| `TC-UI-01` | UI/UX | Smoke & Small Screen Scroll | All active screens handle loading/empty/error states, back navigation, and vertical scroll cleanly. |
