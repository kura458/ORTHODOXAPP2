# System Modules Overview

1. **Authentication & RBAC**: JWT bearer tokens, 4-tier navigation guards (`SYNOD_ADMIN`, `DIOCESE_ADMIN`, `CHURCH_ADMIN`, `MEMBER`).
2. **Organization Management**: Hierarchical management of Holy Synod, Dioceses, and Parishes.
3. **Financial Ledger**: Digital recording of Tithes (*Asrat*), Donations, and Expenses with multi-stage approval workflows.
4. **Digitized Chure**: Rotating credit & mutual aid groups with contribution schedules, rotation payout indexes, and default tracking.
5. **Offline Synchronization**: Room SQLite offline cache with background WorkManager queue & conflict resolution.
6. **Real-Time SignalR Hub**: Live financial updates and high-value alert broadcasting.
7. **Multilingual Engine**: Native UI text resolution across 15+ Ethiopian languages.
