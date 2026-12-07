package com.example.orthodoxapp.util

import android.util.Patterns

object ValidationUtils {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,6}\$")
    
    fun isValidEmail(email: String): Boolean {
        if (email.isEmpty()) return false
        return try {
            if (Patterns.EMAIL_ADDRESS != null) {
                Patterns.EMAIL_ADDRESS.matcher(email).matches()
            } else {
                EMAIL_REGEX.matches(email)
            }
        } catch (_: Throwable) {
            EMAIL_REGEX.matches(email)
        }
    }

    fun isValidAmount(amount: String): Boolean {
        return amount.toDoubleOrNull()?.let { it > 0 } ?: false
    }

    fun isValidName(name: String): Boolean {
        return name.trim().length >= 3
    }
    
    fun isValidPassword(password: String): Boolean {
        return password.length >= 6
    }
}
