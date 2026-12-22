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
            override fun getActiveAndFailedQueue(): Flow<List<SyncQueue>> = emptyFlow()
            override suspend fun getNextInQueue(): SyncQueue? = queue.firstOrNull { it.isSynced == 0 }
            override suspend fun markAsSynced(id: Long) { syncedIds.add(id) }
            override suspend fun retryFailedItem(id: Long) {}
            override suspend fun removeByEntity(entityType: String, entityId: Long) {}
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
            override fun getActiveAndFailedQueue(): Flow<List<SyncQueue>> = emptyFlow()
            override suspend fun getNextInQueue(): SyncQueue? = null
            override suspend fun markAsSynced(id: Long) {}
            override suspend fun retryFailedItem(id: Long) {}
            override suspend fun removeByEntity(entityType: String, entityId: Long) {}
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
            override fun getActiveAndFailedQueue(): Flow<List<SyncQueue>> = emptyFlow()
            override suspend fun getNextInQueue(): SyncQueue? = queue.firstOrNull()
            override suspend fun markAsSynced(id: Long) {}
            override suspend fun retryFailedItem(id: Long) {}
            override suspend fun removeByEntity(entityType: String, entityId: Long) {}
            override suspend fun removeFromQueue(item: SyncQueue) { queue.removeAll { it.id == item.id } }
            override suspend fun updateQueueItem(item: SyncQueue) {
                val idx = queue.indexOfFirst { it.id == item.id }
                if (idx >= 0) queue[idx] = item
            }
            override suspend fun clearQueue() { queue.clear() }
        }

        val inc71 = Income(id = 71L, churchId = 1L, departmentId = 701L, accountId = 1L, amount = java.math.BigDecimal("100.00"), source = "Tithe", createdBy = 4L, status = "LOCAL_DRAFT")
        val inc72 = Income(id = 72L, churchId = 1L, departmentId = 702L, accountId = 1L, amount = java.math.BigDecimal("200.00"), source = "Donation", createdBy = 4L, status = "LOCAL_DRAFT")
        val updatedStatuses = mutableMapOf<Long, String>()
        var capturedDepartmentId: Long? = null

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
                    capturedDepartmentId = body.departmentId
                    Response.success(inc71.copy(status = "SUBMITTED"))
                } else {
                    Response.error<Income>(409, "Conflict".toResponseBody("text/plain".toMediaType()))
                }
            } else Response.success(Unit)
        } as ApiService

        val manager = SyncManager(syncDao, financeDao, apiService)
        val ok = manager.processSyncItem(queue[0])
        assertTrue(ok is SyncItemOutcome.Synced)
        assertEquals(701L, capturedDepartmentId)
        assertEquals("SUBMITTED", updatedStatuses[71L])
        assertFalse(queue.any { it.id == 1L })

        val conflict = manager.processSyncItem(queue[0])
        assertTrue(conflict is SyncItemOutcome.PermanentFailure)
        assertTrue(queue.any { it.id == 2L && it.lastError?.contains("Conflict HTTP 409") == true })
    }

    @Test
    fun syncManager_permanentFailureDoesNotBlockLaterItems_andHttp401PausesUntilReauth() = runBlocking {
        val queue = mutableListOf(
            SyncQueue(id = 1L, entityType = "INCOME", entityId = 81L, action = "INSERT"),
            SyncQueue(id = 2L, entityType = "INCOME", entityId = 82L, action = "INSERT")
        )
        val syncDao = object : SyncDao {
            override suspend fun addToQueue(item: SyncQueue): Long = item.id
            override fun getQueue(): Flow<List<SyncQueue>> = emptyFlow()
            override fun getActiveAndFailedQueue(): Flow<List<SyncQueue>> = emptyFlow()
            override suspend fun getNextInQueue(): SyncQueue? = queue.firstOrNull { it.isSynced == 0 }
            override suspend fun markAsSynced(id: Long) { queue.find { it.id == id }?.let { idx -> queue[queue.indexOf(idx)] = idx.copy(isSynced = 1) } }
            override suspend fun retryFailedItem(id: Long) { queue.find { it.id == id && it.isSynced == 2 }?.let { item -> queue[queue.indexOf(item)] = item.copy(isSynced = 0) } }
            override suspend fun removeByEntity(entityType: String, entityId: Long) { queue.removeAll { it.entityType == entityType && it.entityId == entityId } }
            override suspend fun removeFromQueue(item: SyncQueue) { queue.removeAll { it.id == item.id } }
            override suspend fun updateQueueItem(item: SyncQueue) {
                val idx = queue.indexOfFirst { it.id == item.id }
                if (idx >= 0) queue[idx] = item
            }
            override suspend fun clearQueue() { queue.clear() }
        }

        val inc81 = Income(id = 81L, churchId = 1L, accountId = 1L, amount = java.math.BigDecimal("100.00"), source = "Tithe", createdBy = 4L)
        val inc82 = Income(id = 82L, churchId = 1L, accountId = 1L, amount = java.math.BigDecimal("200.00"), source = "Offering", createdBy = 4L)
        val financeDao = Proxy.newProxyInstance(
            FinanceDao::class.java.classLoader,
            arrayOf(FinanceDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getIncomeById" -> if (args?.get(0) == 81L) inc81 else inc82
                else -> null
            }
        } as FinanceDao

        var simulate401 = false
        val apiService = Proxy.newProxyInstance(
            ApiService::class.java.classLoader,
            arrayOf(ApiService::class.java)
        ) { _, method, args ->
            if (method.name == "recordIncome") {
                val body = args?.get(0) as CreateIncomeRequestDto
                when {
                    simulate401 -> Response.error<Income>(401, "Unauthorized".toResponseBody("text/plain".toMediaType()))
                    body.clientTransactionId == inc81.clientTransactionId -> Response.error<Income>(403, "Forbidden".toResponseBody("text/plain".toMediaType()))
                    else -> Response.success(inc82.copy(status = "SUBMITTED"))
                }
            } else Response.success(Unit)
        } as ApiService

        val manager = SyncManager(syncDao, financeDao, apiService)

        // 1. SYNC-01: 403 PermanentFailure on #81 must NOT block #82 behind it
        val batch1 = manager.syncPendingQueue()
        assertEquals(1, batch1.permanentFailureCount)
        assertEquals(1, batch1.syncedCount)
        assertEquals(1, queue.size)
        assertEquals(2, queue[0].isSynced) // preserved as FAILED_PERMANENT

        // 2. Manual retry makes item #81 eligible again; 401 pauses with authRequired without marking isSynced = 2
        syncDao.retryFailedItem(1L)
        assertEquals(0, queue[0].isSynced)
        simulate401 = true
        val batch401 = manager.syncPendingQueue()
        assertTrue(batch401.authRequired)
        assertEquals(0, queue[0].isSynced) // preserved for re-auth
    }

    @Test
    fun syncScreen_headlineAndSafeErrorFormatting_coverPermanentFailuresAndRedaction() {
        assertEquals(
            "2 Permanent Failure(s) — Retry Needed",
            com.example.orthodoxapp.ui.resolveSyncHeadline(false, pendingCount = 0, permanentFailedCount = 2, retryingCount = 0)
        )
        assertEquals(
            "1 Item(s) Pending Retry",
            com.example.orthodoxapp.ui.resolveSyncHeadline(false, pendingCount = 1, permanentFailedCount = 0, retryingCount = 1)
        )
        assertEquals(
            "All Records Synced",
            com.example.orthodoxapp.ui.resolveSyncHeadline(false, pendingCount = 0, permanentFailedCount = 0, retryingCount = 0)
        )

        val formattedAuth = com.example.orthodoxapp.ui.formatSafeSyncError("HTTP 401 Bearer eyJsecret.jwt.token password=123")
        assertEquals("Session expired. Sign in again and retry.", formattedAuth)
        assertFalse(formattedAuth!!.contains("eyJsecret"))
        assertFalse(formattedAuth.contains("password"))

        val formattedUnknown = com.example.orthodoxapp.ui.formatSafeSyncError("java.lang.IllegalStateException: gateway_secret=abc123")
        assertEquals("Sync error; review record and retry.", formattedUnknown)
        assertFalse(formattedUnknown!!.contains("gateway_secret"))
    }

    @Test
    fun pay01_initiateGatewayPayment_cleansOnlyPaymentEntry_andPreservesEarlierQueueItems() = runBlocking {
        val queue = mutableListOf(
            SyncQueue(id = 1L, entityType = "INCOME", entityId = 10L, action = "INSERT"),
            SyncQueue(id = 2L, entityType = "EXPENSE", entityId = 20L, action = "INSERT")
        )
        var nextQueueId = 3L
        val syncDao = object : SyncDao {
            override suspend fun addToQueue(item: SyncQueue): Long {
                val id = nextQueueId++
                queue.add(item.copy(id = id))
                return id
            }
            override fun getQueue(): Flow<List<SyncQueue>> = emptyFlow()
            override fun getActiveAndFailedQueue(): Flow<List<SyncQueue>> = emptyFlow()
            override suspend fun getNextInQueue(): SyncQueue? = queue.firstOrNull { it.isSynced == 0 }
            override suspend fun markAsSynced(id: Long) {}
            override suspend fun retryFailedItem(id: Long) {}
            override suspend fun removeByEntity(entityType: String, entityId: Long) {
                queue.removeAll { it.entityType == entityType && it.entityId == entityId }
            }
            override suspend fun removeFromQueue(item: SyncQueue) { queue.removeAll { it.id == item.id } }
            override suspend fun updateQueueItem(item: SyncQueue) {}
            override suspend fun clearQueue() { queue.clear() }
        }

        val capturedClientTxIds = mutableListOf<String?>()
        var nextPaymentId = 500L
        val financeDao = Proxy.newProxyInstance(
            FinanceDao::class.java.classLoader,
            arrayOf(FinanceDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "insertPayment" -> nextPaymentId++
                "updatePaymentSyncState" -> null
                else -> null
            }
        } as FinanceDao

        var shouldFail = true
        val apiService = Proxy.newProxyInstance(
            ApiService::class.java.classLoader,
            arrayOf(ApiService::class.java)
        ) { _, method, args ->
            if (method.name == "initiateGatewayPayment") {
                val req = args?.get(0) as com.example.orthodoxapp.data.network.GatewayPaymentInitiateRequest
                capturedClientTxIds.add(req.clientTransactionId)
                if (shouldFail) {
                    Response.error<com.example.orthodoxapp.data.network.GatewayPaymentInitiateResponse>(
                        503, "Unavailable".toResponseBody("text/plain".toMediaType())
                    )
                } else {
                    Response.success(
                        com.example.orthodoxapp.data.network.GatewayPaymentInitiateResponse(
                            paymentId = "11111111-1111-1111-1111-111111111111",
                            receiptNumber = "RCPT-PAY01",
                            status = "Pending",
                            provider = "Telebirr",
                            checkoutUrl = "https://checkout.example/pay",
                            amountEtb = java.math.BigDecimal("150.00")
                        )
                    )
                }
            } else null
        } as ApiService

        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val fakeDb = unsafeClass.getMethod("allocateInstance", Class::class.java)
            .invoke(unsafe, Class.forName("com.example.orthodoxapp.data.local.AppDatabase_Impl")) as com.example.orthodoxapp.data.local.AppDatabase
        val fxApi = Proxy.newProxyInstance(
            com.example.orthodoxapp.data.network.ExchangeRateApiService::class.java.classLoader,
            arrayOf(com.example.orthodoxapp.data.network.ExchangeRateApiService::class.java)
        ) { _, _, _ -> null } as com.example.orthodoxapp.data.network.ExchangeRateApiService

        val repo = com.example.orthodoxapp.data.repository.FinanceRepository(fakeDb, financeDao, syncDao, apiService, fxApi)
        val stableUuid = "22222222-2222-2222-2222-222222222222"
        val req = com.example.orthodoxapp.data.network.GatewayPaymentInitiateRequest(
            paymentType = "Tithe",
            originalAmount = java.math.BigDecimal("150.00"),
            currencyCode = "ETB",
            churchId = 10L,
            memberId = 4L,
            paymentMethod = "Telebirr",
            clientTransactionId = stableUuid
        )

        // 1. Failed initiation preserves PAYMENT queue entry alongside INCOME and EXPENSE
        val failed = repo.initiateGatewayPaymentWithRunner(req) { block -> block() }
        assertTrue(failed.isFailure)
        assertEquals(3, queue.size)

        // 2. Successful initiation removes ONLY the newly initiated PAYMENT (#501), keeping INCOME, EXPENSE, and earlier failed PAYMENT (#500) intact
        shouldFail = false
        val succeeded = repo.initiateGatewayPaymentWithRunner(req) { block -> block() }
        assertTrue(succeeded.isSuccess)
        assertEquals(3, queue.size)
        assertTrue(queue.any { it.entityType == "INCOME" && it.entityId == 10L })
        assertTrue(queue.any { it.entityType == "EXPENSE" && it.entityId == 20L })
        assertTrue(queue.any { it.entityType == "PAYMENT" && it.entityId == 500L })
        assertFalse(queue.any { it.entityType == "PAYMENT" && it.entityId == 501L })
        assertEquals(listOf(stableUuid, stableUuid), capturedClientTxIds)
    }
}
