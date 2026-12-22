# Phase 1 — Class Project Baseline & Git Audit (`AUDIT/21_CLASS_PROJECT_BASELINE_AND_GIT_AUDIT.md`)

**Date**: 2026-12-22  
**Current Branch**: `feature/ruhama-qa-rbac-migration-and-docs`  
**HEAD Commit**: `e94b0b14293697ddcb169e5fa45c2b03b3e86e3c` (`docs(alignment): align all 7 documentation files with verified implementation status and limitations`)  
**Recovery Branch**: `backup/pre-remediation-e94b0b1` (`e94b0b1`)  

---

## 1. Branch, Remote, and Stash State
- **Protected / Baseline Branches**:
  - `main`: `6b0b8c8` (`fix(lead): remove external SQLCipher import to resolve AppDatabase compilation error`) — untouched.
  - `develop`: `a422234` (`Merge pull request #83 from kura458/feat/validation-reporting-and-12-tests`) — untouched.
  - `backup/pre-remediation-e94b0b1`: `e94b0b1` — local recovery point preserved.
- **Remotes**: `origin` (`origin/main`, `origin/develop`, `origin/feature/ruhama-qa-rbac-migration-and-docs`, etc.) and `upstream` (`upstream/ortho`).
- **Stashes**: `stash@{0}` (`On develop: Save local AppDbContext and migration snapshot changes before develop update`) — preserved untouched.

---

## 2. Team Contribution History (`git shortlog -sn --all`)
| Contributor | Commits | Preserved Role / Slice |
|---|---:|---|
| Kura Lemma | 79 | Lead / RBAC 7-role foundation, hierarchy, core architecture |
| Ruhama27 | 55 | QA test coverage, migration verification, localization, docs alignment |
| kura458 | 47 | Integration merges, CI, security & architecture fixes |
| biniyamagegnehu | 30 | Financial ledger `decimal`/`BigDecimal`, separation of duties, sync |
| malefiya abebawu | 7 | Early feature/repo contributions |

All commit authorship and branch history remain intact; no rebase, reset, clean, or force-push has been performed.

---

## 3. Recent Commits & Uncommitted Remediation State
- **Committed on `feature/ruhama-qa-rbac-migration-and-docs`**:
  - `0bff399`: 7 core roles (`AppRoles`), 13 centralized permissions (`AppPermissions`), 5-level scope.
  - `e8db832`: Audit separation of duties, exact money helpers, removal of `1L` fallbacks.
  - `1946d64`: 7-role, separation of duties, revocation, and migration tests + docs/localization.
  - `cb03682`: `BigDecimal` Room/DTO representation (`MoneyTypeConverters`) and structured `DepartmentId` FKs.
  - `4e165aa`: Payment UUID queue, Room/seed hardening, Report/Backup permissions, SignalR alignment.
  - `0d703be`: 5-level hierarchy & permissions in backup/restore, CSV export, multi-device sync tests.
  - `b54729c`: Notifications and 7-role `BigDecimal` Android unit tests.
  - `e94b0b1`: Documentation alignment across 7 docs files.
- **Uncommitted Working Tree (`33 files changed, 1260 insertions(+), 133 deletions(-)` + `AUDIT/`)**:
  - Contains verified Phase 2–3 RBAC/scope remediation (`RBAC-01`..`RBAC-06`, `SCOPE-01`..`SCOPE-06`), Phase 4 financial accuracy remediation (`FIN-01`..`FIN-05`), Phase 5 & 5.1 payment/offline sync hardening (`SYNC-01`, `SYNC-02`, `SYNC-04`, `PAY-01`..`PAY-03`), and `AUDIT/01`..`20`.
- **No merge conflicts** exist in the working tree.

---

## 4. Implementation Readiness Baseline
- **Implemented & Verified**: 7-role RBAC + 13 permissions, 5-level hierarchy (`Holy Synod -> Diocese -> Intermediate Unit -> Local Church -> Department`), `decimal(18,2)` / `BigDecimal` transaction amounts, creator/approver/auditor separation of duties, UUID `ClientTransactionId` idempotency, Room v29 (`MIGRATION_28_29`), EF Core migrations (`20261222082437_AddDepartmentIdForeignKeys`), CSV report export, 20-table backup/restore, SignalR `/liveDashboardHub`.
- **Intentionally Excluded (Class-Project Scope)**: SQLCipher native encryption, downloadable PDF generation (documented as NOT IMPLEMENTED), live payment gateway sandbox certification, production cloud deployment.
