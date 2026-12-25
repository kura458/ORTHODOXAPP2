package com.example.orthodoxapp.util

import android.util.Log
import com.example.orthodoxapp.data.local.dao.FinanceDao
import com.example.orthodoxapp.data.model.AuditLog
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Production Error Handler & Analytics Interceptor
 */
object ErrorHandler {

    fun toUserMessage(httpCode: Int, serverMessage: String? = null): String {
        return when (httpCode) {
            400 -> serverMessage?.takeIf { it.isNotBlank() } ?: "Please check the entered details and try again."
            401 -> "Your session has expired. Please sign in again."
            403 -> serverMessage?.takeIf { it.isNotBlank() } ?: "You do not have permission to perform this action."
            404 -> "The requested record could not be found."
            409 -> serverMessage?.takeIf { it.isNotBlank() } ?: "This record was already updated or cannot be changed in its current state."
            429 -> "Too many attempts. Please wait a minute and try again."
            in 500..599 -> "The server is temporarily unavailable. Please try again shortly."
            else -> "Unable to complete request (HTTP $httpCode)."
        }
    }

    fun toUserMessage(error: Throwable): String {
        return when (error) {
            is SocketTimeoutException -> "Connection timed out. Please check your network and try again."
            is java.net.ConnectException,
            is java.net.UnknownHostException -> "Cannot reach the API server. Changes will remain saved locally."
            is IOException -> "Cannot reach the API server. Changes will remain saved locally."
            is android.database.sqlite.SQLiteException -> "Local database constraint error. Please refresh organization data and try again."
            is SecurityException -> error.message ?: "Access denied."
            is IllegalStateException -> error.message?.takeIf { it.isNotBlank() } ?: "Unable to complete operation in the current state."
            is IllegalArgumentException -> error.message?.takeIf { it.isNotBlank() } ?: "Please check the entered details and try again."
            else -> "An unexpected error occurred. Please try again."
        }
    }
    
    private var dao: FinanceDao? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun initialize(financeDao: FinanceDao) {
        this.dao = financeDao
    }

    fun logError(userId: Long?, action: String, error: Throwable, details: String? = null) {
        val errorMessage = error.message ?: "Unknown error"
        Log.e("EcclesiasticalError", "Error during $action: $errorMessage", error)

        // Log to database for remote auditing
        scope.launch {
            try {
                dao?.insertAuditLog(AuditLog(
                    userId = userId,
                    action = "CRITICAL_ERROR",
                    details = "Action: $action | Error: $errorMessage | Context: $details",
                    timestamp = System.currentTimeMillis()
                ))
            } catch (e: Exception) {
                Log.e("ErrorHandler", "Failed to log error to DB", e)
            }
        }
    }

    fun logSecurityViolation(userId: Long?, resource: String, details: String) {
        Log.w("SecurityViolation", "User $userId attempted unauthorized access to $resource")
        scope.launch {
            dao?.insertAuditLog(AuditLog(
                userId = userId,
                action = "SECURITY_VIOLATION",
                details = "Resource: $resource | Details: $details",
                timestamp = System.currentTimeMillis()
            ))
        }
    }
}
