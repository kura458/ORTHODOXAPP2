# Security & RBAC Policy

## Canonical Ecclesiastical Access Matrix (`AppRoles` & `SecurityManager`)

| Role | Role ID | Enum / Claim | Scope & Privileges |
| :--- | :---: | :--- | :--- |
| **Holy Synod Admin** | `1` | `SYNOD_ADMIN` | National-level oversight under explicit policy (`SynodCrossScopePolicy`); cross-scope actions are audited. |
| **Diocese Admin** | `2` | `DIOCESE_ADMIN` | Regional eparchy level. Server resolves church → `DioceseId` ownership via `IChurchScopeService`; approves/rejects within assigned diocese. |
| **Church / Parish Admin** | `3` | `CHURCH_ADMIN` | Local parish level. Scoped to assigned `ChurchId`; manages local users and permitted financial operations. |
| **Treasurer** | `4` | `TREASURER` | Local parish level. Creates and submits income, expense, and member contribution records within assigned `ChurchId`; cannot approve own transactions. |
| **Approver** | `5` | `APPROVER` | Local/diocese review. Approves or rejects `SUBMITTED` records within assigned scope; cannot self-approve. |
| **Auditor** | `6` | `AUDITOR` | Read-only inspection of financial records, approved totals, reports, and `AuditLogs` within assigned scope; cannot create, submit, approve, or reject. |
| **Member** | `7` | `MEMBER` | Optional self-service role. Can read only own `MemberContribution` history (`MemberId == UserId`). |

## Backend Security Controls (`EOC-Finance-API`)
- **Default Authentication**: `FallbackPolicy` requires authenticated JWT Bearer tokens on all endpoints unless explicitly marked `[AllowAnonymous]`.
- **Resource Ownership (`ChurchScopeService`)**: Every financial read, write, approval, rejection, report, payment, and audit-log query verifies `ChurchId` / `DioceseId` server-side from JWT claims and database relationships (never client-supplied scope IDs).
- **Workflow & Separation of Duties**: Only `SUBMITTED` records can be approved or rejected (`409 Conflict` otherwise); rejections require a non-empty reason (`400 BadRequest`); creators cannot approve their own records (`403 SELF_APPROVAL_NOT_ALLOWED`).
- **Rate Limiting & Passwords**: `/api/v1/auth/login` enforces fixed-window IP rate limiting (`429 TooManyRequests`); passwords use ASP.NET Core Identity `PasswordHasher<User>` with automatic rehash upgrades.
- **Error Handling & Secrets**: Unhandled exceptions return RFC 7807 `ProblemDetails` with `traceId`; secrets are stored in `dotnet user-secrets` (dev) or environment variables / Key Vault (prod), never in `appsettings*.json`.

## Android Client Security
- **Token Storage**: `SharedPrefsHelper` stores `AUTH_TOKEN`, `USER_ID`, and `ROLE_ID` in Keystore-backed `EncryptedSharedPreferences`.
- **Transport**: `network_security_config.xml` disables cleartext in release builds (HTTPS only); localhost/emulator cleartext exceptions are isolated to `src/debug/`.
- **Release Hardening**: R8 minification (`isMinifyEnabled = true`), `lint.abortOnError = true`, and external `keystore.properties` (never `debug.keystore`).
