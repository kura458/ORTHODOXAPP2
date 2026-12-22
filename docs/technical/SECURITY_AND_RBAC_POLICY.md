# Security & RBAC Policy

## Canonical 7-Role Ecclesiastical Access Matrix (`AppRoles` & `AppPermissions`)

| Role | Role ID | Enum / Claim | Scope & Privileges |
| :--- | :---: | :--- | :--- |
| **Holy Synod Admin** | `1` | `SYNOD_ADMIN` | National-level organization, user, department, budget, and reporting management under explicit policy (`SynodCrossScopePolicy`). |
| **Diocese Admin** | `2` | `DIOCESE_ADMIN` | Regional eparchy level. Server resolves church/unit -> `DioceseId` ownership via `IChurchScopeService`. |
| **Intermediate Unit Admin** | `8` | `INTERMEDIATE_UNIT_ADMIN` | Intermediate administrative unit level (Woreda / Sub-diocese). Scoped to assigned `IntermediateUnitId`. |
| **Church / Parish Admin** | `3` | `CHURCH_ADMIN` | Local parish level. Scoped to assigned `ChurchId` (and optional `DepartmentId`). |
| **Treasurer** | `4` | `TREASURER` | Local parish level. Records income, expenses, and budgets within assigned `ChurchId` / `DepartmentId`; cannot approve own transactions. |
| **Financial Controller** | `5` | `FINANCIAL_CONTROLLER` | Separately authorized financial oversight (approval or audit permissions granted independently via `UserPermissions`, never both by default). |
| **Member** | `7` | `MEMBER` | Self-service role. Can read only own `MemberContribution` history (`MemberId == UserId`). |

Unknown role IDs fail closed (`null`) and never silently become `MEMBER`. Permission grants and revocations are stored in `UserPermissions` and evaluated per request so revocations take effect immediately.

## Migration from Legacy 9-Role Model to 7-Role Model
- **Preserved**: `SYNOD_ADMIN` (`1`), `DIOCESE_ADMIN` (`2`), `CHURCH_ADMIN` (`3`), `TREASURER` (`4`), `MEMBER` (`7`), `INTERMEDIATE_UNIT_ADMIN` (`8`).
- **Migrated (`20261222073621_AddUserPermissionsAndSevenCoreRoles` & Room `MIGRATION_27_28`)**:
  - Legacy `APPROVER` (`5`) → `FINANCIAL_CONTROLLER` (`5`) + `APPROVE_TRANSACTIONS`, `REJECT_TRANSACTIONS`.
  - Legacy `AUDITOR` (`6`) → `FINANCIAL_CONTROLLER` (`5`) + `AUDIT_FINANCES`, `VIEW_AUDIT_LOGS`.
  - Legacy `DEPARTMENT_MANAGER` (`9`) → `CHURCH_ADMIN` (`3`) + `MANAGE_DEPARTMENTS` (preserving `DepartmentId` scope).

## Implementation Status
- **Implemented**: 7 core roles, 13 centralized permissions (`AppPermissions`), DB-checked permission revocation (`PermissionService`), fail-closed unknown role IDs, creator/approver/auditor separation of duties, and SignalR hub group authorization.
- **Partially implemented**: Android `SecurityManager` stores session permissions on login, while mid-session permission revocation is enforced authoritatively by the backend on the next API request.
- **Not implemented**: Automated token refresh endpoint.
- **Planned improvement**: Short-lived refresh token rotation and per-controller authorization filters replacing remaining role-attribute checks.

## Backend Security Controls (`EOC-Finance-API`)
- **Default Authentication**: `FallbackPolicy` requires authenticated JWT Bearer tokens on all endpoints unless explicitly marked `[AllowAnonymous]`.
- **Resource Ownership (`ChurchScopeService`)**: Every financial read, write, approval, rejection, report, payment, and audit-log query verifies `ChurchId` / `DioceseId` server-side from JWT claims and database relationships (never client-supplied scope IDs).
- **Workflow & Separation of Duties**: Only `SUBMITTED` records can be approved or rejected (`409 Conflict` otherwise); rejections require a non-empty reason (`400 BadRequest`); no creator (including `SYNOD_ADMIN`) can approve their own records (`403 SELF_APPROVAL_NOT_ALLOWED`); auditors cannot audit transactions they created or approved (`403 SELF_AUDIT_NOT_ALLOWED`); permission grant/revoke operations enforce target-user organizational scope, role hierarchy, and anti-escalation (`MANAGE_ORGANIZATION` restricted to `SYNOD_ADMIN`).
- **Rate Limiting & Passwords**: `/api/v1/auth/login` enforces fixed-window IP rate limiting (`429 TooManyRequests`); passwords use ASP.NET Core Identity `PasswordHasher<User>` with automatic rehash upgrades.
- **Error Handling & Secrets**: Unhandled exceptions return RFC 7807 `ProblemDetails` with `traceId`; secrets are stored in `dotnet user-secrets` (dev) or environment variables / Key Vault (prod), never in `appsettings*.json`.

## Android Client Security
- **Token Storage**: `SharedPrefsHelper` stores `AUTH_TOKEN`, `USER_ID`, and `ROLE_ID` in Keystore-backed `EncryptedSharedPreferences`.
- **Transport**: `network_security_config.xml` disables cleartext in release builds (HTTPS only); localhost/emulator cleartext exceptions are isolated to `src/debug/`.
- **Release Hardening**: R8 minification (`isMinifyEnabled = true`), `lint.abortOnError = true`, and external `keystore.properties` (never `debug.keystore`).
