package com.example.orthodoxapp

import com.example.orthodoxapp.data.local.dao.FinanceDao
import com.example.orthodoxapp.data.local.dao.SyncDao
import com.example.orthodoxapp.data.model.Income
import com.example.orthodoxapp.data.model.Payment
import com.example.orthodoxapp.data.model.SyncQueue
import com.example.orthodoxapp.data.model.User
import com.example.orthodoxapp.data.network.ApiService
import com.example.orthodoxapp.data.network.CreateIncomeRequestDto
import com.example.orthodoxapp.data.network.GatewayPaymentInitiateRequest
import com.example.orthodoxapp.data.network.GatewayPaymentInitiateResponse
import com.example.orthodoxapp.data.network.NetworkClient
import com.example.orthodoxapp.data.repository.SyncItemOutcome
import com.example.orthodoxapp.data.repository.SyncManager
import com.example.orthodoxapp.security.SecurityManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Response
import java.lang.reflect.Proxy

class SyncExtendedUnitTest {

    @After
    fun cleanup() {
        SecurityManager.logout()
    }

    @Test
    fun syncBatch_handlesIncomeAndTransient503StopsWithRetryCount() = runBlocking {
        val queue = mutableListOf(
            SyncQueue(id = 1L, entityType = "INCOME", entityId = 10L, action = "CREATE"),
            SyncQueue(id = 2L, entityType = "INCOME", entityId = 11L, action = "CREATE")
        )
        val syncedIds = mutableListOf<Long>()

        val syncDao = object : SyncDao {
            override suspend fun addToQueue(item: SyncQueue): Long = item.id
            override fun getQueue(): Flow<List<SyncQueue>> = emptyFlow()
            override suspend fun getNextInQueue(): SyncQueue? = queue.firstOrNull { it.isSynced == 0 }
            override suspend fun markAsSynced(id: Long) { syncedIds.add(id) }
            override suspend fun removeFromQueue(item: SyncQueue) { queue.removeIf { it.id == item.id } }
            override suspend fun updateQueueItem(item: SyncQueue) {
                val idx = queue.indexOfFirst { it.id == item.id }
                if (idx >= 0) queue[idx] = item
            }
            override suspend fun clearQueue() { queue.clear() }
        }

        val inc10 = Income(id = 10L, churchId = 1L, accountId = 1L, amount = java.math.BigDecimal("100.00"), source = "Tithe", createdBy = 4L)
        val inc11 = Income(id = 11L, churchId = 1L, accountId = 1L, amount = java.math.BigDecimal("200.00"), source = "Tithe", createdBy = 4L)
        val financeDao = Proxy.newProxyInstance(
            FinanceDao::class.java.classLoader,
            arrayOf(FinanceDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getIncomeById" -> if (args?.get(0) == 10L) inc10 else inc11
                else -> null
            }
        } as FinanceDao

        val apiService = Proxy.newProxyInstance(
            ApiService::class.java.classLoader,
            arrayOf(ApiService::class.java)
        ) { _, method, args ->
            when (method.name) {
                "recordIncome" -> {
                    val body = args?.get(0) as CreateIncomeRequestDto
                    if (body.clientTransactionId == inc10.clientTransactionId) Response.success(inc10)
                    else Response.error<Income>(503, "Service Unavailable".toResponseBody("text/plain".toMediaType()))
                }
                else -> Response.success(Unit)
            }
        } as ApiService

        val result = SyncManager(syncDao, financeDao, apiService).syncPendingQueue()
        assertEquals(1, result.syncedCount)
        assertEquals(1, result.transientFailureCount)
        assertEquals(listOf(1L), syncedIds)
        assertEquals(1, queue.size)
        assertEquals(1, queue[0].retryCount)
        assertTrue(queue[0].lastError?.contains("503") == true)
    }

    @Test
    fun syncPayment_requiresAuthenticatedUser_andUsesRealProfile() = runBlocking {
        val syncDao = object : SyncDao {
            override suspend fun addToQueue(item: SyncQueue): Long = 1L
            override fun getQueue(): Flow<List<SyncQueue>> = emptyFlow()
            override suspend fun getNextInQueue(): SyncQueue? = null
            override suspend fun markAsSynced(id: Long) {}
            override suspend fun removeFromQueue(item: SyncQueue) {}
            override suspend fun updateQueueItem(item: SyncQueue) {}
            override suspend fun clearQueue() {}
        }

        val paymentRecord = Payment(
            id = 55L,
            paymentType = "Tithe",
            amount = java.math.BigDecimal("500.00"),
            originalAmount = java.math.BigDecimal("500.00"),
            currencyCode = "ETB",
            churchId = 1L,
            memberId = null,
            paymentMethod = "Telebirr",
            clientTransactionId = "PAY-LOCAL-55"
        )
        var syncedReceiptNumber: String? = null
        val financeDao = Proxy.newProxyInstance(
            FinanceDao::class.java.classLoader,
            arrayOf(FinanceDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getPaymentById" -> paymentRecord
                "updatePaymentSyncState" -> {
                    syncedReceiptNumber = args?.get(2) as? String
                    Unit
                }
                else -> null
            }
        } as FinanceDao

        var capturedMemberId: Long? = null
        var capturedClientTxId: String? = null
        val apiService = Proxy.newProxyInstance(
            ApiService::class.java.classLoader,
            arrayOf(ApiService::class.java)
        ) { _, method, args ->
            if (method.name == "initiateGatewayPayment") {
                val req = args?.get(0) as GatewayPaymentInitiateRequest
                capturedMemberId = req.memberId
                capturedClientTxId = req.clientTransactionId
                Response.success(
                    GatewayPaymentInitiateResponse(
                        paymentId = "pay-55",
                        receiptNumber = "RCPT-55",
                        status = "Pending",
                        provider = req.paymentMethod,
                        checkoutUrl = "https://checkout.local",
                        amountEtb = req.originalAmount
                    )
                )
            } else Response.success(Unit)
        } as ApiService

        val manager = SyncManager(syncDao, financeDao, apiService)

        // Unauthenticated -> fails visibly
        SecurityManager.logout()
        val unauth = manager.processSyncItem(SyncQueue(id = 9L, entityType = "PAYMENT", entityId = 55L, action = "CREATE"))
        assertTrue(unauth is SyncItemOutcome.PermanentFailure)

        // Authenticated -> uses real Payment record, clientTransactionId, and updates receiptNumber
        SecurityManager.authenticate(
            User(id = 4L, name = "Abba Tesfaye", email = "tesfaye@church.org", passwordHash = "", roleId = 4L, churchId = 1L),
            "jwt-token"
        )
        val auth = manager.processSyncItem(SyncQueue(id = 10L, entityType = "PAYMENT", entityId = 55L, action = "CREATE"))
        assertTrue(auth is SyncItemOutcome.Synced)
        assertEquals(4L, capturedMemberId)
        assertEquals("PAY-LOCAL-55", capturedClientTxId)
        assertEquals("RCPT-55", syncedReceiptNumber)
    }

    @Test
    fun networkClient_normalizesLocalServerUrls() {
        assertEquals("http://192.168.1.50:5000/api/", NetworkClient.normalizeApiBaseUrl("192.168.1.50:5000"))
        assertEquals("http://192.168.1.50:5000/api/", NetworkClient.normalizeApiBaseUrl("http://192.168.1.50:5000/api"))
        assertEquals("https://church-lan.local/api/", NetworkClient.normalizeApiBaseUrl("https://church-lan.local/api/"))
        assertEquals(null, NetworkClient.normalizeApiBaseUrl("   "))
    }

    @Test
    fun syncIncome_reconcilesLocalStatusWithServerResponse_andRetains409Conflicts() = runBlocking {
        val queue = mutableListOf(
            SyncQueue(id = 1L, entityType = "INCOME", entityId = 71L, action = "INSERT"),
            SyncQueue(id = 2L, entityType = "INCOME", entityId = 72L, action = "INSERT")
        )
        val syncDao = object : SyncDao {
            override suspend fun addToQueue(item: SyncQueue): Long = item.id
            override fun getQueue(): Flow<List<SyncQueue>> = emptyFlow()
            override suspend fun getNextInQueue(): SyncQueue? = queue.firstOrNull()
            override suspend fun markAsSynced(id: Long) {}
            override suspend fun removeFromQueue(item: SyncQueue) { queue.removeAll { it.id == item.id } }
            override suspend fun updateQueueItem(item: SyncQueue) {
                val idx = queue.indexOfFirst { it.id == item.id }
                if (idx >= 0) queue[idx] = item
            }
            override suspend fun clearQueue() { queue.clear() }
        }

        val inc71 = Income(id = 71L, churchId = 1L, accountId = 1L, amount = java.math.BigDecimal("100.00"), source = "Tithe", createdBy = 4L, status = "LOCAL_DRAFT")
        val inc72 = Income(id = 72L, churchId = 1L, accountId = 1L, amount = java.math.BigDecimal("200.00"), source = "Donation", createdBy = 4L, status = "LOCAL_DRAFT")
        val updatedStatuses = mutableMapOf<Long, String>()

        val financeDao = Proxy.newProxyInstance(
            FinanceDao::class.java.classLoader,
            arrayOf(FinanceDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getIncomeById" -> when (args?.get(0)) {
                    71L -> inc71
                    72L -> inc72
                    else -> null
                }
                "updateIncomeStatus" -> {
                    updatedStatuses[args?.get(0) as Long] = args[1] as String
                    Unit
                }
                else -> null
            }
        } as FinanceDao

        val apiService = Proxy.newProxyInstance(
            ApiService::class.java.classLoader,
            arrayOf(ApiService::class.java)
        ) { _, method, args ->
            if (method.name == "recordIncome") {
                val body = args?.get(0) as CreateIncomeRequestDto
                if (body.clientTransactionId == inc71.clientTransactionId) {
                    Response.success(inc71.copy(status = "SUBMITTED"))
                } else {
                    Response.error<Income>(409, "Conflict".toResponseBody("text/plain".toMediaType()))
                }
            } else Response.success(Unit)
        } as ApiService

        val manager = SyncManager(syncDao, financeDao, apiService)
        val ok = manager.processSyncItem(queue[0])
        assertTrue(ok is SyncItemOutcome.Synced)
        assertEquals("SUBMITTED", updatedStatuses[71L])
        assertFalse(queue.any { it.id == 1L })

        val conflict = manager.processSyncItem(queue[0])
        assertTrue(conflict is SyncItemOutcome.PermanentFailure)
        assertTrue(queue.any { it.id == 2L && it.lastError?.contains("Conflict HTTP 409") == true })
    }
}
