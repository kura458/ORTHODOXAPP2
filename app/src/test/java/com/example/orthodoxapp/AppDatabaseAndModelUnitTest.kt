package com.example.orthodoxapp

import com.example.orthodoxapp.data.local.AppDatabase
import com.example.orthodoxapp.data.model.Expense
import com.example.orthodoxapp.data.model.Income
import org.junit.Assert.*
import org.junit.Test

import java.math.BigDecimal

class AppDatabaseAndModelUnitTest {

    @Test
    fun roomMigration25To26_isExplicitlyDefined() {
        val migration = AppDatabase.MIGRATION_25_26
        assertEquals(25, migration.startVersion)
        assertEquals(26, migration.endVersion)
    }

    @Test
    fun incomeAndExpense_generateDistinctClientTransactionIds() {
        val income1 = Income(churchId = 1L, accountId = 1L, amount = BigDecimal("100.00"), source = "Cash", createdBy = 1L)
        val income2 = Income(churchId = 1L, accountId = 1L, amount = BigDecimal("100.00"), source = "Cash", createdBy = 1L)
        val expense1 = Expense(churchId = 1L, accountId = 1L, amount = BigDecimal("50.00"), category = "Maintenance", requestedBy = 1L)

        assertFalse(income1.clientTransactionId.isNullOrBlank())
        assertNotEquals(income1.clientTransactionId, income2.clientTransactionId)
        assertFalse(expense1.clientTransactionId.isNullOrBlank())
    }
}
