# Security & RBAC Policy

## 4-Tier Ecclesiastical Access Matrix

| Role | Role ID | Enum Name | Scope & Privileges |
| :--- | :---: | :--- | :--- |
| **Holy Synod Admin** | `1` | `SYNOD_ADMIN` | Supreme national authority. Full access to national analytics, all dioceses & churches, system audit logs, and global user management. |
| **Diocese Admin** | `2` | `DIOCESE_ADMIN` | Regional eparchy level. Manages subordinate churches, approves financial reports, and views regional analytics. |
| **Church / Parish Admin** | `3` | `CHURCH_ADMIN` | Local parish level. Records income & expenses, manages parish members, personnel, and mutual aid (*Chure*) groups. |
| **Member** | `6` | `MEMBER` | Parish member. Can view personal tithes, contribution certificates, and participate in *Chure* mutual aid groups. |

## Backend Security
- All controllers enforce `[Authorize]` JWT Bearer token authentication.
- Controller endpoints enforce role-based access (`[Authorize(Roles = "SYNOD_ADMIN")]`, `[Authorize(Roles = "SYNOD_ADMIN,DIOCESE_ADMIN")]`).
- Passwords verified server-side using ASP.NET Core Identity `PasswordHasher<User>`.
