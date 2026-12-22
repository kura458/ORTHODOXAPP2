package com.example.orthodoxapp

import com.example.orthodoxapp.util.ValidationUtils
import org.junit.Test
import org.junit.Assert.*

/**
 * Professional Software Engineering Unit Tests for Tewahedo Connect.
 */
class ValidationUnitTest {

    @Test
    fun email_isCorrect() {
        assertTrue(ValidationUtils.isValidEmail("test@church.com"))
        assertFalse(ValidationUtils.isValidEmail("invalid-email"))
    }

    @Test
    fun amount_isCorrect() {
        assertTrue(ValidationUtils.isValidAmount("100.50"))
        assertFalse(ValidationUtils.isValidAmount("-10"))
        assertFalse(ValidationUtils.isValidAmount("abc"))
    }

    @Test
    fun name_isCorrect() {
        assertTrue(ValidationUtils.isValidName("Abba Gebre"))
        assertFalse(ValidationUtils.isValidName("Ab"))
    }

    @Test
    fun moneyUtils_parseExactOrNull_handlesPrecisionAndInvalidInputs() {
        assertEquals(java.math.BigDecimal("1250.75"), com.example.orthodoxapp.util.MoneyUtils.parseExactOrNull("1250.75"))
        assertEquals(java.math.BigDecimal("999999999.99"), com.example.orthodoxapp.util.MoneyUtils.parseExactOrNull("999,999,999.99"))
        assertNull(com.example.orthodoxapp.util.MoneyUtils.parseExactOrNull("10.123"))
        assertNull(com.example.orthodoxapp.util.MoneyUtils.parseExactOrNull(""))
        assertNull(com.example.orthodoxapp.util.MoneyUtils.parseExactOrNull("abc"))
    }
}
