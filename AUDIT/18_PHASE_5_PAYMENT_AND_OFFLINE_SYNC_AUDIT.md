# Phase 5 — Payment and Offline Synchronization Audit (`AUDIT/18_PHASE_5_PAYMENT_AND_OFFLINE_SYNC_AUDIT.md`)

**Audit Date**: 2026-12-22  
**Branch**: `feature/ruhama-qa-rbac-migration-and-docs` (`e94b0b1` + Phase 2–4 remediation)  
**Mode**: Read-only audit  

---

## 1. Confirmed Defects

### Finding SYNC-01 (HIGH) — Head-of-Line Blocking in `SyncDao.getNextInQueue()` & `SyncManager.syncPendingQueue()`
- **File & Method**: `app/.../data/local/dao/SyncDao.kt:14` (`getNextInQueue`) and `app/.../data/repository/SyncManager.kt:48-71` (`syncPendingQueue`).
- **Description**: `getNextInQueue()` returns `SELECT * FROM sync_queue WHERE isSynced = 0 ORDER BY timestamp ASC LIMIT 1`. When the head item fails with `PermanentFailure` (HTTP 400/403/409), `recordFailure` increments `retryCount` and leaves `isSynced = 0`. On the next loop iteration, `getNextInQueue()` returns the **same** head item, hitting `if (!attemptedIds.add(next.id)) break`, aborting the entire batch.
- **Reproduction Scenario**: User creates Income #1 offline (e.g., permission later revoked -> HTTP 403 `PermanentFailure`), then creates Income #2 offline (valid). Every sync run attempts Income #1, hits `attemptedIds`, and breaks before ever reaching Income #2.
- **Financial/Security Impact**: One permanently rejected item blocks all subsequent valid offline financial transactions on that device indefinitely.
- **Recommended Correction**: Add a `status` (e.g., `PENDING`, `FAILED_PERMANENT`) or `isPermanentFailure` column on `SyncQueue` (or filter `getPendingQueue()` ordered by `timestamp ASC` and iterate all pending items, skipping permanent failures into a separate `FAILED_PERMANENT` state).
- **Required Regression Tests**: Android unit test with a `PermanentFailure` item at index 0 followed by a valid `INCOME` item at index 1, verifying index 1 still syncs.

### Finding SYNC-02 (HIGH) — `SyncManager.classifyHttpResponse` Treats HTTP `401 Unauthorized` (Expired JWT) as `PermanentFailure`
- **File & Method**: `app/.../data/repository/SyncManager.kt:205-213` (`classifyHttpResponse`).
- **Description**: Only `500..599`, `408`, and `429` are classified as `TransientFailure`; HTTP `401` (expired 1-hour JWT after working offline) falls into `else -> PermanentFailure`.
- **Reproduction Scenario**: Treasurer works offline for >1 hour, queues 5 income records, reconnects, and `SyncWorker` runs with an expired JWT -> `401` is recorded as `PermanentFailure` and `SyncWorker` returns `Result.failure()` instead of retrying after re-login.
- **Financial/Security Impact**: Valid offline transactions stop auto-retrying after token expiry.
- **Recommended Correction**: Classify `401` as `TransientFailure("Session expired; sign in to resume sync")` and emit an auth-required notification.
- **Required Regression Tests**: Unit test verifying HTTP `401` returns `SyncItemOutcome.TransientFailure` and preserves the queue item.

### Finding PAY-01 (HIGH) — `FinanceRepository.initiateGatewayPayment` Only Removes Queue Item If It Is at Queue Head
- **File & Method**: `app/.../data/repository/FinanceRepository.kt:132-137`.
- **Description**: After online `api.initiateGatewayPayment` succeeds, it calls `syncDao.getNextInQueue()?.let { if (it.entityType == "PAYMENT" && it.entityId == localPaymentId) ... }`. If an earlier offline `INCOME`/`EXPENSE` is ahead in `sync_queue`, the already-synced `PAYMENT` item stays in `sync_queue` as unsynced.
- **Reproduction Scenario**: Queue offline `INCOME` #1, then complete an online `PAYMENT` #2. `getNextInQueue()` returns `INCOME` #1, leaving `PAYMENT` #2 in `sync_queue`.
- **Financial/Security Impact**: Stale pending queue count in `SyncScreen` and redundant retry call on next sync (mitigated on server by `(ChurchId, ClientTransactionId)` idempotency).
- **Recommended Correction**: Add `SyncDao.removeByEntity(entityType, entityId)` (or return the inserted `SyncQueue` row ID and delete it directly).
- **Required Regression Tests**: Test queueing `INCOME` first, completing online `PAYMENT`, and verifying `PAYMENT` is removed from `sync_queue`.

### Finding PAY-02 (MEDIUM) — `PaymentService.HandleProviderWebhookAsync` Swallows All `DbUpdateException`s as Duplicate Success
- **File & Method**: `EOC-Finance-API/Services/PaymentService.cs:469-473`.
- **Description**: `catch (DbUpdateException)` catches **all** `DbUpdateException`s (not only unique constraint violations) and returns `PaymentWebhookResult(true, 200, null, null, true)`.
- **Reproduction Scenario**: A transient/constraint DB error (unrelated to duplicate `EventId`) occurs when inserting the settled `Income` record; the endpoint returns `200 OK` (`duplicate = true`), causing the payment gateway to never retry.
- **Financial/Security Impact**: Confirmed gateway payment remains `Pending` without a settled `Income` record.
- **Recommended Correction**: Filter with `catch (DbUpdateException ex) when (IdempotencyHelper.IsUniqueConstraintViolation(ex))` and rethrow or return `500` for unrelated `DbUpdateException`s.
- **Required Regression Tests**: Unit/integration test verifying non-unique `DbUpdateException` is not reported as `200` duplicate success.

### Finding PAY-03 (MEDIUM) — `PaymentService.ProcessPaymentAsync` (`POST /api/v1/payment/process`) Lacks `ClientTransactionId` Idempotency
- **File & Method**: `EOC-Finance-API/Services/PaymentService.cs:81-120` & `Controllers/PaymentController.cs:133-163`.
- **Description**: Unlike `InitiatePaymentAsync`, `ProcessPaymentAsync` (`PaymentCreateDto`) has no `ClientTransactionId` check or `IdempotencyHelper` wrapper.
- **Reproduction Scenario**: Client sends `POST /api/v1/payment/process`, server commits, response times out, client retries -> creates a second `Pending` `Payment` row.
- **Financial/Security Impact**: Duplicate pending payment records and receipt numbers.
- **Recommended Correction**: Add `ClientTransactionId` to `PaymentCreateDto` and wrap `ProcessPaymentAsync` with `IdempotencyHelper.CreateAtomicWithIdempotencyAsync`.
- **Required Regression Tests**: Duplicate `POST /api/v1/payment/process` with same `ClientTransactionId` returns the existing receipt.

### Finding SYNC-04 (LOW) — `SyncScreen.kt` Does Not Display Per-Item `lastError` or Distinguish Permanent Failures
- **File & Method**: `app/.../ui/SyncScreen.kt:101-165`.
- **Description**: Shows only aggregate counts (`pendingCount`, `failedCount` where `retryCount > 0`) without listing `SyncQueue.lastError` or distinguishing permanent failures from transient retries.
- **Recommended Correction**: Display failed queue items with `entityType`, `entityId`, `retryCount`, and `lastError` for administrative review.

---

## 2. Potential Risks & Unverified Assumptions

1. **Gateway Signature & Live Provider Callbacks (Potential Risk / Unverified in Live Environment)**: `PaymentController.ProviderWebhook` validates `X-Gateway-Signature` via `IGatewaySignatureService` and `HttpPaymentGatewayRouter`, which were tested with mocked/test fixtures (`EOC-Finance-API.Tests`), not live Telebirr/Chapa/Stripe sandboxes.
2. **WorkManager Survival Across OS Force-Stop / Reboot (Unverified on Physical Device)**: `SyncWorker` uses `ExistingWorkPolicy.KEEP` and exponential backoff (`30s`), but `connectedDebugAndroidTest` / physical device reboot recovery was not executed in this environment.
3. **Gateway Settled `Income` Department Attribution (`PAY-04`, Informational)**: `Payment` does not carry `DepartmentId`, so webhook-settled `Income` rows have `DepartmentId = null` (church-level attribution).

---

## 3. Verified Non-Issues (Confirmed Working)
- **Exact Money & UUID Persistence**: `Payment` and `Income`/`Expense` use `BigDecimal` in Room/DTOs and `decimal(18,2)` on backend; `Income`, `Expense`, and `FinanceRepository.initiateGatewayPayment` generate persisted UUID `ClientTransactionId`s reused on retries.
- **Client Cannot Forge Status or Amount**: `PaymentService.ProcessPaymentAsync` and `InitiatePaymentAsync` ignore client status (always start `"Pending"`), validate `Amount > 0` and server-authorized exchange rates, and `HandleProviderWebhookAsync` verifies `dto.Amount == payment.OriginalAmount` and `dto.CurrencyCode == payment.CurrencyCode`.
- **Payment Ownership & Scope**: `PaymentController` enforces `CanAccessChurchAsync`, restricts `MEMBER` to `MemberId == scope.UserId` on initiate/status/download, and `VerifyReceipt` is HTML-encoded and hides sensitive amounts/donor details.
