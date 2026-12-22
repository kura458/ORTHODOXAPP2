package com.example.orthodoxapp

import com.example.orthodoxapp.data.local.dao.FinanceDao
import com.example.orthodoxapp.data.local.dao.SyncDao
import com.example.orthodoxapp.data.model.Expense
import com.example.orthodoxapp.data.model.Income
import com.example.orthodoxapp.data.model.SyncQueue
import com.example.orthodoxapp.data.model.User
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.data.network.ApiService
import com.example.orthodoxapp.data.repository.SyncItemOutcome
import com.example.orthodoxapp.data.repository.SyncManager
import com.example.orthodoxapp.security.SecurityManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Response
import java.lang.reflect.Proxy

class SecurityAndSyncUnitTest {

    @Test
    fun roleMapping_coversAllSevenBackendRoles_andFailsClosedForUnknown() {
        assertEquals(UserRole.SYNOD_ADMIN, SecurityManager.getRoleFromId(1L))
        assertEquals(UserRole.DIOCESE_ADMIN, SecurityManager.getRoleFromId(2L))
        assertEquals(UserRole.INTERMEDIATE_UNIT_ADMIN, SecurityManager.getRoleFromId(8L))
        assertEquals(UserRole.CHURCH_ADMIN, SecurityManager.getRoleFromId(3L))
        assertEquals(UserRole.TREASURER, SecurityManager.getRoleFromId(4L))
        assertEquals(UserRole.FINANCIAL_CONTROLLER, SecurityManager.getRoleFromId(5L))
        assertEquals(UserRole.MEMBER, SecurityManager.getRoleFromId(7L))
        assertNull(SecurityManager.getRoleFromId(6L))
        assertNull(SecurityManager.getRoleFromId(9L))
        assertNull(SecurityManager.getRoleFromId(999L))
    }

    @Test
    fun rolePermissions_financialControllerRequiresExplicitPermissions_treasurerCannotApprove() {
        assertTrue(SecurityManager.canPerform(UserRole.FINANCIAL_CONTROLLER, SecurityManager.Action.READ, SecurityManager.Resource.FINANCIALS))
        assertFalse(SecurityManager.canPerform(UserRole.FINANCIAL_CONTROLLER, SecurityManager.Action.CREATE, SecurityManager.Resource.FINANCIALS))
        assertFalse(SecurityManager.canPerform(UserRole.FINANCIAL_CONTROLLER, SecurityManager.Action.APPROVE, SecurityManager.Resource.FINANCIALS))
        assertFalse(SecurityManager.canPerform(UserRole.FINANCIAL_CONTROLLER, SecurityManager.Action.AUDIT, SecurityManager.Resource.FINANCIALS))

        assertTrue(SecurityManager.canPerform(UserRole.TREASURER, SecurityManager.Action.CREATE, SecurityManager.Resource.FINANCIALS))
        assertFalse(SecurityManager.canPerform(UserRole.TREASURER, SecurityManager.Action.APPROVE, SecurityManager.Resource.FINANCIALS))
    }

    @Test
    fun syncManager_handlesExpense_andNeverMarksUnknownTypeSynced() = runBlocking {
        val updatedItems = mutableListOf<SyncQueue>()
        val syncedIds = mutableListOf<Long>()

        val syncDao = object : SyncDao {
            override suspend fun addToQueue(item: SyncQueue): Long = 1L
            override fun getQueue(): Flow<List<SyncQueue>> = emptyFlow()
            override suspend fun getNextInQueue(): SyncQueue? = null
            override suspend fun markAsSynced(id: Long) { syncedIds.add(id) }
            override suspend fun removeFromQueue(item: SyncQueue) {}
            override suspend fun updateQueueItem(item: SyncQueue) { updatedItems.add(item) }
            override suspend fun clearQueue() {}
        }

        val sampleExpense = Expense(id = 42L, churchId = 10L, accountId = 1L, amount = java.math.BigDecimal("250.00"), category = "Maintenance", requestedBy = 4L, recipient = "Vendor")
        val financeDao = Proxy.newProxyInstance(
            FinanceDao::class.java.classLoader,
            arrayOf(FinanceDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getExpenseById" -> if (args?.get(0) == 42L) sampleExpense else null
                else -> null
            }
        } as FinanceDao

        val apiService = Proxy.newProxyInstance(
            ApiService::class.java.classLoader,
            arrayOf(ApiService::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "recordExpense" -> Response.success(sampleExpense)
                else -> Response.success(Unit)
            }
        } as ApiService

        val manager = SyncManager(syncDao, financeDao, apiService)

        val expenseOutcome = manager.processSyncItem(
            SyncQueue(id = 1L, entityType = "EXPENSE", entityId = 42L, action = "CREATE")
        )
        assertTrue(expenseOutcome is SyncItemOutcome.Synced)
        assertTrue(syncedIds.contains(1L))

        val unknownOutcome = manager.processSyncItem(
            SyncQueue(id = 2L, entityType = "UNKNOWN_ENTITY", entityId = 99L, action = "CREATE")
        )
        assertTrue(unknownOutcome is SyncItemOutcome.PermanentFailure)
        assertFalse(syncedIds.contains(2L))
        assertEquals(1, updatedItems.size)
        assertTrue(updatedItems[0].lastError?.contains("Unsupported") == true)
    }

    @Test
    fun isValidCoordinates_validatesLatitudeAndLongitudeBounds() {
        assertTrue(com.example.orthodoxapp.ui.FinancialViewModel.isValidCoordinates(9.0356, 38.7525))
        assertTrue(com.example.orthodoxapp.ui.FinancialViewModel.isValidCoordinates(-90.0, 180.0))
        assertFalse(com.example.orthodoxapp.ui.FinancialViewModel.isValidCoordinates(91.0, 38.75))
        assertFalse(com.example.orthodoxapp.ui.FinancialViewModel.isValidCoordinates(9.03, -181.0))
        assertFalse(com.example.orthodoxapp.ui.FinancialViewModel.isValidCoordinates(Double.NaN, 38.75))
    }

    @Test
    fun logout_clearsAuthenticatedUserAndToken() {
        val user = com.example.orthodoxapp.data.model.User(
            id = 4L,
            name = "Treasurer",
            email = "treasurer@church.org",
            passwordHash = "",
            roleId = 4L,
            churchId = 1L,
            role = "TREASURER"
        )
        com.example.orthodoxapp.security.SecurityManager.authenticate(user, "eyJtest.jwt.token")
        assertTrue(com.example.orthodoxapp.security.SecurityManager.isTokenValid())

        com.example.orthodoxapp.security.SecurityManager.logout()
        assertFalse(com.example.orthodoxapp.security.SecurityManager.isTokenValid())
        assertNull(com.example.orthodoxapp.security.SecurityManager.getAuthenticatedUser())
        assertNull(com.example.orthodoxapp.security.SecurityManager.getAuthToken())
    }
}
