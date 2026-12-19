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

        val viewModel = AuthViewModel(AuthRepository(userDao, apiService))

        viewModel.login("t@church.org", "valid")
        assertTrue(viewModel.loginState.value?.isSuccess == true)
        assertEquals("eyJreal.server.jwt", com.example.orthodoxapp.security.SecurityManager.getAuthToken())

        com.example.orthodoxapp.security.SecurityManager.logout()
        viewModel.login("t@church.org", "wrong")
        assertTrue(viewModel.loginState.value?.isFailure == true)
        assertNull(com.example.orthodoxapp.security.SecurityManager.getAuthToken())
    }
}
