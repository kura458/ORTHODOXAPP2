# Mobile Implementation Roadmap (`ORTHODOXAPP2` — SRS Alignment)

Follows modular OOP architecture (shared `BaseWorkflowService` / `IApprovable`, reusable Compose UI components, clear feature-named files, non-destructive Room & EF migrations).

1. **Foundation & Navigation**
   - Fix `FinanceRepository.login()` (`permissions` + `403` error body parsing), persist session scope in `SecurityManager`, wire `SyncScreen` into `NavGraph.kt`, and clean up orphan `*Screen.kt` files.
2. **Authentication & Session Management**
   - Apply `20261225030414_AddMemberRegistrationAndVerification` to live `EOCFinanceDB` (after explicit approval), complete live device verification of `SplashScreen` → `RegistrationScreen` → `UsersScreen` (`Pending` tab), and add `Phone` field in `AddUserDialog` + token expiry handling.
3. **Role-Based Dashboard**
   - Polish 4-level dashboards (`Patriarchate`, `Diocese`, `Woreda`, `LocalChurch`) + `Cashier`, `Controller`, `Member` views with clear scope badges and role-gated actions.
4. **Member Management**
   - Add Member-only contribution history filter, rejection reason banner, and `MemberCode` display.
5. **Core Financial Modules**
   - Align Contribution, Income, Expense, and Payment screens with `Pending -> Verified -> Approved -> Paid` and server-verified Telebirr/Bank payment status.
6. **Approval Workflow (Phase 2)**
   - Implement `Controller` verification (`Pending -> Verified`), `Admin` final approval (`Verified -> Approved`), `Paid` state (`Approved -> Paid` with `PaidBy`/`PaidDate`), `ReturnedForCorrection`, and `ApprovalPolicies` / `ApprovalThresholds` UI.
7. **Offline-First Synchronization**
   - Wire SQLCipher encryption (`DatabaseKeyManager`), expose `SyncScreen`, and expand `SyncManager` to `CONTRIBUTION`, `FUND_TRANSFER`, `IN_KIND_DONATION`, and `ASSET`.
8. **Reports and Receipts**
   - Separate Provisional Offline Acknowledgment from Official Server-Approved Receipt; add Fund Transfer, In-kind Donation, Budget Utilization, and Consolidated Org reports.
9. **Advanced Modules (Phase 3+)**
   - Implement **Fund Transfer** (`FR-07`: single `Transfer ID`, sender/receiver reconciliation), **In-kind Donation** (`FR-09`: valuation, evidence, auto-asset registration, separate acknowledgment), and **Budget Management** (`FR-11`: over-budget warnings).
10. **Final Testing**
    - Execute full Backend xUnit, Android Unit, Room Migration, Security, Offline, and Physical Device UAT test suites.
