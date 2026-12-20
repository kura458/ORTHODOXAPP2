# Proposal 12-Scenario Test Execution & Verification Matrix

This matrix maps each of the 12 proposal test scenarios to its automated test implementation and verified execution scope.

| No. | Proposal Test | Verification Target | Automated Test / Evidence |
| --- | --- | --- | --- |
| 1 | Offline income recording | Room `income` + `sync_queue` insert without internet | `SecurityAndSyncUnitTest.kt`, `SyncExtendedUnitTest.kt` |
| 2 | Offline expense recording | Room `expenses` + `sync_queue` insert without internet | `SecurityAndSyncUnitTest.kt`, `SyncExtendedUnitTest.kt` |
| 3 | Network recovery synchronization | `SyncManager.syncPendingQueue` uploads & clears queue | `SyncExtendedUnitTest.kt` (`syncIncome_reconcilesLocalStatusWithServerResponse_andRetains409Conflicts`) |
| 4 | Duplicate prevention | Same `ClientTransactionId` returns existing record without duplicates | `FinancialApiIntegrationTests.cs` (`AT26_Idempotency_DuplicateIncomeClientTransactionIdReturnsSameRecord`, `InitiatePayment_WithSameClientTransactionId_IsIdempotent`), `RelationalDbIntegrationTests.cs` |
| 5 | Synchronization failure | Transient / 409 failures retain queue items for retry | `SyncExtendedUnitTest.kt` |
| 6 | Invalid financial amount | Zero, negative, and >2-decimal-place amounts rejected with 400 | `FinancialApiIntegrationTests.cs` (`FluentValidation_RejectsInvalidFinancialAndAuthPayloads`, `DecimalPrecisionAndValidation_RejectsExcessPrecisionAndNegativeAmounts`) |
| 7 | Organizational access control | Cross-church, cross-diocese, cross-unit, and cross-department access rejected with 403 | `FinancialApiIntegrationTests.cs` (`FiveLevelHierarchy_EnforcesIntermediateUnitAndDepartmentScope`, `HierarchyReports_EnforceScopeAndApprovedOnlyMath`) |
| 8 | Role permission | Auditors cannot create/approve/modify financial records | `FinancialApiIntegrationTests.cs` (`AT05_Auditor_CannotCreateOrModifyFinancialRecords`) |
| 9 | Approval workflow | Separation of duties + Draft -> Submitted -> Approved/Rejected transitions | `FinancialApiIntegrationTests.cs` (`ConcurrentApprovals_AllowOnlyOneApprovalAndRejectSecondWith409`) |
| 10 | Financial report accuracy | ETB 1,000 approved income − ETB 500 approved expenses = ETB 500 (excludes pending/rejected) | `FinancialApiIntegrationTests.cs` (`AT12_ApprovedTotals_ExcludePendingAndRejected`, `HierarchyReports_EnforceScopeAndApprovedOnlyMath`) |
| 11 | Database migration | Existing rows survive Room schema upgrades (`25 -> 26 -> 27`) | `app/src/androidTest/java/com/example/orthodoxapp/RoomMigrationTest.kt` (`migrate25To26_preservesIncomeRows`, `migrate25To27_preservesIncomeExpensesPaymentsAndSyncQueue`) |
| 12 | Local network synchronization | LAN URL normalization + `SyncWorker.enqueueLocalSync` routing | `SyncExtendedUnitTest.kt` (`networkClient_normalizesLocalServerUrls`) |
