package com.example.orthodoxapp

import com.example.orthodoxapp.data.local.dao.UserDao
import com.example.orthodoxapp.data.network.ApiService
import com.example.orthodoxapp.data.network.AuthResponse
import com.example.orthodoxapp.data.network.UserDto
import com.example.orthodoxapp.repository.AuthRepository
import com.example.orthodoxapp.viewmodel.AuthViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelUnitTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun login_updatesLoginState_onSuccessAndFailure() = runTest {
        val userDao = Proxy.newProxyInstance(
            UserDao::class.java.classLoader,
            arrayOf(UserDao::class.java)
        ) { _, _, _ -> null } as UserDao

        val fakeUserDto = UserDto(id = 4L, name = "Treasurer", email = "t@church.org", roleId = 4L, roleName = "TREASURER", churchId = 1L)
        val apiService = Proxy.newProxyInstance(
            ApiService::class.java.classLoader,
            arrayOf(ApiService::class.java)
        ) { _, method, args ->
            if (method.name == "login") {
                val req = args?.get(0) as com.example.orthodoxapp.data.network.LoginRequest
                if (req.password == "valid") {
                    Response.success(AuthResponse("eyJreal.server.jwt", fakeUserDto))
                } else {
                    Response.error<AuthResponse>(401, "Unauthorized".toResponseBody("application/json".toMediaType()))
                }
            } else null
        } as ApiService

        var authResumedCount = 0
        val viewModel = AuthViewModel(AuthRepository(userDao, apiService) { authResumedCount++ })

        viewModel.login("t@church.org", "valid")
        assertTrue(viewModel.loginState.value?.isSuccess == true)
        assertEquals("eyJreal.server.jwt", com.example.orthodoxapp.security.SecurityManager.getAuthToken())
        assertEquals(1, authResumedCount)

        com.example.orthodoxapp.security.SecurityManager.logout()
        viewModel.login("t@church.org", "wrong")
        assertTrue(viewModel.loginState.value?.isFailure == true)
        assertNull(com.example.orthodoxapp.security.SecurityManager.getAuthToken())
        assertEquals(1, authResumedCount)
    }

    @Test
    fun financialViewModel_restoreSession_resumesSyncOnlyWhenTokenPresent() = runTest {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val fakeDb = unsafeClass.getMethod("allocateInstance", Class::class.java)
            .invoke(unsafe, Class.forName("com.example.orthodoxapp.data.local.AppDatabase_Impl")) as com.example.orthodoxapp.data.local.AppDatabase
        val financeDao = Proxy.newProxyInstance(
            com.example.orthodoxapp.data.local.dao.FinanceDao::class.java.classLoader,
            arrayOf(com.example.orthodoxapp.data.local.dao.FinanceDao::class.java)
        ) { _, method, _ ->
            if (method.returnType == kotlinx.coroutines.flow.Flow::class.java) kotlinx.coroutines.flow.emptyFlow<Any>() else null
        } as com.example.orthodoxapp.data.local.dao.FinanceDao
        val syncDao = Proxy.newProxyInstance(
            com.example.orthodoxapp.data.local.dao.SyncDao::class.java.classLoader,
            arrayOf(com.example.orthodoxapp.data.local.dao.SyncDao::class.java)
        ) { _, _, _ -> null } as com.example.orthodoxapp.data.local.dao.SyncDao
        val api = Proxy.newProxyInstance(
            ApiService::class.java.classLoader,
            arrayOf(ApiService::class.java)
        ) { _, _, _ -> null } as ApiService
        val fxApi = Proxy.newProxyInstance(
            com.example.orthodoxapp.data.network.ExchangeRateApiService::class.java.classLoader,
            arrayOf(com.example.orthodoxapp.data.network.ExchangeRateApiService::class.java)
        ) { _, _, _ -> null } as com.example.orthodoxapp.data.network.ExchangeRateApiService
        val repo = com.example.orthodoxapp.data.repository.FinanceRepository(fakeDb, financeDao, syncDao, api, fxApi)

        com.example.orthodoxapp.security.SecurityManager.logout()
        var resumeCalls = 0
        com.example.orthodoxapp.ui.FinancialViewModel(repo) { resumeCalls++ }
        assertEquals(0, resumeCalls)

        val user = com.example.orthodoxapp.data.model.User(
            id = 4L, name = "Treasurer", email = "t@church.org", passwordHash = "h", roleId = 4L, role = "TREASURER", churchId = 10L
        )
        com.example.orthodoxapp.security.SecurityManager.authenticate(user, "eyJrestored.jwt.token")
        com.example.orthodoxapp.ui.FinancialViewModel(repo) { resumeCalls++ }
        assertEquals(1, resumeCalls)
        com.example.orthodoxapp.security.SecurityManager.logout()
    }
}
