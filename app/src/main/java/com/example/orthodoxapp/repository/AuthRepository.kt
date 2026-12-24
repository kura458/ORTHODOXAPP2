package com.example.orthodoxapp.repository

import com.example.orthodoxapp.data.local.dao.UserDao
import com.example.orthodoxapp.data.network.ApiService
import com.example.orthodoxapp.data.network.AuthResponse
import com.example.orthodoxapp.data.network.LoginRequest
import com.example.orthodoxapp.security.SecurityManager
import com.example.orthodoxapp.util.ErrorHandler

class AuthRepository(
    private val userDao: UserDao,
    private val api: ApiService,
    private val onAuthenticated: () -> Unit = {}
) {
    suspend fun login(email: String, passwordRaw: String): Result<AuthResponse> {
        return try {
            val response = api.login(LoginRequest(email.trim().lowercase(), passwordRaw))
            if (response.isSuccessful) {
                val body = response.body()
                if (body == null || body.token.isBlank()) {
                    Result.failure(Exception("Authentication response was missing a valid token."))
                } else {
                    val userEntity = body.user.toUserEntity()
                    SecurityManager.authenticate(userEntity, body.token, body.user.permissions)
                    runCatching { userDao.insertUser(userEntity) }
                    onAuthenticated()
                    Result.success(body)
                }
            } else {
                val message = if (response.code() == 401) {
                    "Invalid email or password."
                } else {
                    ErrorHandler.toUserMessage(response.code())
                }
                Result.failure(Exception(message))
            }
        } catch (e: Exception) {
            runCatching { ErrorHandler.logError(null, "LOGIN_ATTEMPT", e, email) }
            Result.failure(Exception(ErrorHandler.toUserMessage(e)))
        }
    }
}
