package com.example.orthodoxapp.data.repository

import android.util.Log
import com.example.orthodoxapp.data.local.dao.FinanceDao
import com.example.orthodoxapp.data.local.dao.SyncDao
import com.example.orthodoxapp.data.model.SyncQueue
import com.example.orthodoxapp.data.network.ApiService
import com.example.orthodoxapp.data.network.CreateExpenseRequestDto
import com.example.orthodoxapp.data.network.CreateIncomeRequestDto
import com.example.orthodoxapp.data.network.GatewayPaymentInitiateRequest
import com.example.orthodoxapp.security.SecurityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

sealed class SyncItemOutcome {
    object Synced : SyncItemOutcome()
    data class TransientFailure(val reason: String) : SyncItemOutcome()
    data class PermanentFailure(val reason: String) : SyncItemOutcome()
    data class AuthRequired(val reason: String) : SyncItemOutcome()
}

data class SyncBatchResult(
    val syncedCount: Int,
    val transientFailureCount: Int,
    val permanentFailureCount: Int,
    val authRequired: Boolean = false
) {
    val hasFailures: Boolean
        get() = transientFailureCount > 0 || permanentFailureCount > 0 || authRequired

    fun summaryMessage(): String = when {
        authRequired -> "Session expired. Please sign in to resume synchronization."
        syncedCount == 0 && !hasFailures -> "All local records are up to date."
        !hasFailures -> "Synced $syncedCount record(s) to server."
        else -> "Synced $syncedCount; $transientFailureCount pending retry, $permanentFailureCount failed."
    }
}

/**
 * Durable Offline-First Sync Manager.
 *
 * Processes pending Room SyncQueue items against the ASP.NET Core Backend.
 * - Explicitly handles INCOME, EXPENSE, and PAYMENT.
 * - Fails visibly on unknown entity types (never silently marks synced).
 * - Retains failed items in the queue for retry or manual recovery.
 */
class SyncManager(
    private val syncDao: SyncDao,
    private val financeDao: FinanceDao,
    private val api: ApiService
) {

    suspend fun syncPendingQueue(): SyncBatchResult = withContext(Dispatchers.IO) {
        var synced = 0
        var transientFailures = 0
        var permanentFailures = 0
        var authRequired = false
        val attemptedIds = mutableSetOf<Long>()

        while (true) {
            val next = syncDao.getNextInQueue() ?: break
            if (!attemptedIds.add(next.id)) {
                // Avoid spinning on the same head item within a single pass
                break
            }

            when (val outcome = processSyncItem(next)) {
                is SyncItemOutcome.Synced -> synced++
                is SyncItemOutcome.TransientFailure -> {
                    transientFailures++
                    // Stop batch on transient connectivity/server outage; WorkManager will retry with backoff
                    break
                }
                is SyncItemOutcome.AuthRequired -> {
                    authRequired = true
                    // Pause sync without marking permanent failure until the user re-authenticates
                    break
                }
                is SyncItemOutcome.PermanentFailure -> permanentFailures++
            }
        }

        SyncBatchResult(
            syncedCount = synced,
            transientFailureCount = transientFailures,
            permanentFailureCount = permanentFailures,
            authRequired = authRequired
        )
    }

    internal suspend fun processSyncItem(item: SyncQueue): SyncItemOutcome {
        return try {
            val outcome = when (item.entityType.uppercase()) {
                "INCOME" -> syncIncome(item.entityId)
                "EXPENSE" -> syncExpense(item.entityId)
                "PAYMENT" -> syncPayment(item.entityId)
                else -> SyncItemOutcome.PermanentFailure("Unsupported sync entityType: ${item.entityType}")
            }

            when (outcome) {
                is SyncItemOutcome.Synced -> {
                    syncDao.markAsSynced(item.id)
                    syncDao.removeFromQueue(item)
                }
                is SyncItemOutcome.TransientFailure -> recordFailure(item, outcome.reason, isPermanent = false)
                is SyncItemOutcome.AuthRequired -> recordFailure(item, outcome.reason, isPermanent = false)
                is SyncItemOutcome.PermanentFailure -> recordFailure(item, outcome.reason, isPermanent = true)
            }

            outcome
        } catch (e: IOException) {
            val prefix = if (SecurityManager.isUseLocalServer()) {
                "Local server (${SecurityManager.getLocalServerUrl()}) unreachable"
            } else {
                "Network I/O error"
            }
            val reason = "$prefix: ${e.message ?: "connection failed"}"
            recordFailure(item, reason)
            SyncItemOutcome.TransientFailure(reason)
        } catch (e: Exception) {
            val reason = e.message ?: "Unexpected sync error"
            recordFailure(item, reason)
            SyncItemOutcome.PermanentFailure(reason)
        }
    }

    private suspend fun syncIncome(id: Long): SyncItemOutcome {
        val income = financeDao.getIncomeById(id)
            ?: return SyncItemOutcome.PermanentFailure("Local income record #$id not found")

        val stableClientTxId = income.clientTransactionId?.takeIf { it.isNotBlank() }
            ?: "INC-${income.churchId}-${income.id}-${income.date}"

        val currentUser = SecurityManager.getAuthenticatedUser()
        val isMemberActor = SecurityManager.getCurrentRole() == com.example.orthodoxapp.data.model.UserRole.MEMBER

        if (isMemberActor && currentUser != null) {
            val contribRequest = com.example.orthodoxapp.data.network.CreateContributionRequestDto(
                churchId = income.churchId,
                memberId = currentUser.id,
                amount = income.amount,
                currency = income.originalCurrency ?: "ETB",
                category = income.category ?: "Tithe",
                referenceNumber = income.referenceNumber,
                notes = income.description,
                clientTransactionId = stableClientTxId,
                status = "SUBMITTED"
            )
            val response = api.recordContribution(contribRequest)
            if (response.isSuccessful) {
                val serverStatus = response.body()?.status?.takeIf { it.isNotBlank() } ?: "SUBMITTED"
                financeDao.updateIncomeStatus(id, serverStatus)
            }
            return classifyHttpResponse(response.isSuccessful, response.code(), response.message())
        }

        val request = CreateIncomeRequestDto(
            churchId = income.churchId,
            departmentId = income.departmentId,
            amount = income.amount,
            currency = income.originalCurrency ?: "ETB",
            originalAmount = income.originalAmount,
            originalCurrency = income.originalCurrency,
            source = income.source,
            category = income.category ?: "Tithe",
            status = income.status,
            description = income.description,
            paymentMethod = income.paymentMethod,
            referenceNumber = income.referenceNumber,
            clientTransactionId = stableClientTxId
        )

        val response = api.recordIncome(request)
        if (response.isSuccessful) {
            val serverStatus = response.body()?.status?.takeIf { it.isNotBlank() } ?: "SUBMITTED"
            financeDao.updateIncomeStatus(id, serverStatus)
        }
        return classifyHttpResponse(response.isSuccessful, response.code(), response.message())
    }

    private suspend fun syncExpense(id: Long): SyncItemOutcome {
        val expense = financeDao.getExpenseById(id)
            ?: return SyncItemOutcome.PermanentFailure("Local expense record #$id not found")

        val stableClientTxId = expense.clientTransactionId?.takeIf { it.isNotBlank() }
            ?: "EXP-${expense.churchId}-${expense.id}-${expense.date}"

        val request = CreateExpenseRequestDto(
            churchId = expense.churchId,
            departmentId = expense.departmentId,
            amount = expense.amount,
            currency = "ETB",
            recipient = expense.recipient?.takeIf { it.isNotBlank() } ?: "Parish Expense",
            category = expense.category ?: "Maintenance",
            status = expense.status,
            description = expense.description,
            paymentMethod = expense.paymentMethod,
            referenceNumber = expense.referenceNumber,
            clientTransactionId = stableClientTxId
        )

        val response = api.recordExpense(request)
        if (response.isSuccessful) {
            val serverStatus = response.body()?.status?.takeIf { it.isNotBlank() } ?: "SUBMITTED"
            financeDao.patchExpenseStatus(id, serverStatus)
        }
        return classifyHttpResponse(response.isSuccessful, response.code(), response.message())
    }

    private suspend fun syncPayment(id: Long): SyncItemOutcome {
        val payment = financeDao.getPaymentById(id)
            ?: return SyncItemOutcome.PermanentFailure("Local payment record #$id not found")

        val currentUser = SecurityManager.getAuthenticatedUser()
        val memberId = payment.memberId ?: currentUser?.id
            ?: return SyncItemOutcome.PermanentFailure("Authenticated user profile required to sync payment #$id")

        val request = GatewayPaymentInitiateRequest(
            paymentType = payment.paymentType.ifBlank { "Tithe" },
            originalAmount = payment.originalAmount,
            currencyCode = payment.currencyCode.ifBlank { "ETB" },
            churchId = payment.churchId,
            memberId = memberId,
            paymentMethod = payment.paymentMethod.ifBlank { "Offline" },
            referenceNumber = payment.referenceNumber,
            clientTransactionId = payment.clientTransactionId?.takeIf { it.isNotBlank() }
                ?: "PAY-${payment.churchId}-${payment.id}-${payment.receiptNumber}"
        )

        val response = api.initiateGatewayPayment(request)
        if (response.isSuccessful) {
            val body = response.body()
            val serverStatus = body?.status?.takeIf { it.isNotBlank() } ?: "Pending"
            val serverReceipt = body?.receiptNumber?.takeIf { it.isNotBlank() } ?: payment.receiptNumber
            financeDao.updatePaymentSyncState(id, serverStatus, serverReceipt, isSynced = true)
        }
        return classifyHttpResponse(response.isSuccessful, response.code(), response.message())
    }

    private fun classifyHttpResponse(isSuccessful: Boolean, code: Int, message: String): SyncItemOutcome {
        if (isSuccessful) return SyncItemOutcome.Synced
        return when {
            code == 401 -> SyncItemOutcome.AuthRequired("Session expired (HTTP 401). Sign in to resume sync.")
            code == 403 -> SyncItemOutcome.PermanentFailure("Forbidden HTTP 403: $message")
            code == 409 -> SyncItemOutcome.PermanentFailure("Conflict HTTP 409: $message")
            code in 500..599 || code == 408 || code == 429 ->
                SyncItemOutcome.TransientFailure("Server error HTTP $code: $message")
            else -> SyncItemOutcome.PermanentFailure("Rejected HTTP $code: $message")
        }
    }

    private suspend fun recordFailure(item: SyncQueue, error: String, isPermanent: Boolean = false) {
        val updated = item.copy(
            retryCount = item.retryCount + 1,
            lastError = error,
            isSynced = if (isPermanent) 2 else 0
        )
        syncDao.updateQueueItem(updated)
        if (isPermanent) {
            val currentUserId = SecurityManager.getStoredUserId()
            if (currentUserId > 0) {
                val label = item.entityType.lowercase().replaceFirstChar { it.uppercase() }
                runCatching {
                    financeDao.insertNotification(
                        com.example.orthodoxapp.data.model.Notification(
                            userId = currentUserId,
                            title = "Sync Attention Needed",
                            message = "$label #${item.entityId} could not be synced to the server. Please refresh and try again.",
                            type = "SYNC_FAILURE",
                            entityId = item.entityId
                        )
                    )
                }
            }
        }
        runCatching {
            Log.w("SyncManager", "Sync failed for ${item.entityType}#${item.entityId} (attempt ${updated.retryCount}): $error")
        }
    }
}
