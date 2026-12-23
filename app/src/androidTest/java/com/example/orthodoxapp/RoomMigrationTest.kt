package com.example.orthodoxapp

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.orthodoxapp.data.local.AppDatabase
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    fun migrate25To26_preservesIncomeRows() {
        val dbName = "migration-test-db"
        helper.createDatabase(dbName, 25).apply {
            execSQL(
                "INSERT INTO dioceses (id, name, location) VALUES (1, 'Addis', 'Central')"
            )
            execSQL(
                "INSERT INTO churches (id, name, dioceseId, location, status) VALUES (10, 'St Mary', 1, 'Addis', 'ACTIVE')"
            )
            execSQL(
                "INSERT INTO accounts (id, churchId, name, balance) VALUES (1, 10, 'Cash', 0.0)"
            )
            execSQL(
                "INSERT INTO users (id, name, email, passwordHash, roleId, churchId, dioceseId, status) " +
                    "VALUES (4, 'Treasurer', 't@church.org', 'hash', 4, 10, 1, 'ACTIVE')"
            )
            execSQL(
                "INSERT INTO income (id, churchId, accountId, amount, source, status, createdBy, date) " +
                    "VALUES (100, 10, 1, 250.0, 'Tithe', 'SUBMITTED', 4, 1000)"
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            dbName,
            26,
            true,
            AppDatabase.MIGRATION_25_26
        )

        val cursor = migratedDb.query("SELECT id, amount, source, clientTransactionId FROM income WHERE id = 100")
        assertTrue(cursor.moveToFirst())
        assertEquals(250.0, cursor.getDouble(1), 0.001)
        assertEquals("Tithe", cursor.getString(2))
        assertNull(cursor.getString(3))
        cursor.close()
        migratedDb.close()
    }

    @Test
    fun migrate25To27_preservesIncomeExpensesPaymentsAndSyncQueue() {
        val dbName = "migration-test-25-27-db"
        helper.createDatabase(dbName, 25).apply {
            execSQL("INSERT INTO dioceses (id, name, location) VALUES (1, 'Addis', 'Central')")
            execSQL("INSERT INTO churches (id, name, dioceseId, location, status) VALUES (10, 'St Mary', 1, 'Addis', 'ACTIVE')")
            execSQL("INSERT INTO accounts (id, churchId, name, balance) VALUES (1, 10, 'Cash', 0.0)")
            execSQL(
                "INSERT INTO users (id, name, email, passwordHash, roleId, churchId, dioceseId, status) " +
                    "VALUES (4, 'Treasurer', 't@church.org', 'hash', 4, 10, 1, 'ACTIVE')"
            )
            execSQL(
                "INSERT INTO income (id, churchId, accountId, amount, source, status, createdBy, date) " +
                    "VALUES (100, 10, 1, 1000.0, 'Tithe', 'APPROVED', 4, 1000)"
            )
            execSQL(
                "INSERT INTO expenses (id, churchId, accountId, amount, category, recipient, status, requestedBy, date) " +
                    "VALUES (200, 10, 1, 500.0, 'Maintenance', 'Vendor', 'APPROVED', 4, 1000)"
            )
            execSQL(
                "INSERT INTO payments (id, paymentType, amount, originalAmount, currencyCode, paymentDate, churchId, paymentMethod, status, receiptNumber) " +
                    "VALUES (300, 'Tithe', 250.0, 250.0, 'ETB', 1000, 10, 'Telebirr', 'Pending', 'RCPT-300')"
            )
            execSQL(
                "INSERT INTO sync_queue (id, entityType, entityId, action, timestamp, isSynced, retryCount) " +
                    "VALUES (400, 'PAYMENT', 300, 'CREATE', 1000, 0, 0)"
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            dbName,
            27,
            true,
            AppDatabase.MIGRATION_25_26,
            AppDatabase.MIGRATION_26_27
        )

        migratedDb.query("SELECT amount FROM income WHERE id = 100").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1000.0, c.getDouble(0), 0.001)
        }
        migratedDb.query("SELECT amount FROM expenses WHERE id = 200").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(500.0, c.getDouble(0), 0.001)
        }
        migratedDb.query("SELECT receiptNumber, clientTransactionId, isSynced FROM payments WHERE id = 300").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("RCPT-300", c.getString(0))
            assertNull(c.getString(1))
            assertEquals(0, c.getInt(2))
        }
        migratedDb.query("SELECT entityType, entityId FROM sync_queue WHERE id = 400").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("PAYMENT", c.getString(0))
            assertEquals(300L, c.getLong(1))
        }
        migratedDb.close()
    }

    @Test
    fun migrate25To29_preservesFinancialRowsAndConvertsToExactBigDecimalText() {
        val dbName = "migration-test-25-29-db"
        helper.createDatabase(dbName, 25).apply {
            execSQL("INSERT INTO dioceses (id, name, location) VALUES (1, 'Addis', 'Central')")
            execSQL("INSERT INTO churches (id, name, dioceseId, location, status) VALUES (10, 'St Mary', 1, 'Addis', 'ACTIVE')")
            execSQL("INSERT INTO accounts (id, churchId, name, balance) VALUES (1, 10, 'Cash', 0.0)")
            execSQL(
                "INSERT INTO users (id, name, email, passwordHash, roleId, churchId, dioceseId, status) " +
                    "VALUES (4, 'Treasurer', 't@church.org', 'hash', 4, 10, 1, 'ACTIVE')"
            )
            execSQL(
                "INSERT INTO income (id, churchId, accountId, amount, source, status, createdBy, date) " +
                    "VALUES (100, 10, 1, 1234.56, 'Tithe', 'APPROVED', 4, 1000)"
            )
            execSQL(
                "INSERT INTO expenses (id, churchId, accountId, amount, category, recipient, status, requestedBy, date) " +
                    "VALUES (200, 10, 1, 500.25, 'Maintenance', 'Vendor', 'APPROVED', 4, 1000)"
            )
            execSQL(
                "INSERT INTO payments (id, paymentType, amount, originalAmount, currencyCode, paymentDate, churchId, paymentMethod, status, receiptNumber) " +
                    "VALUES (300, 'Tithe', 250.75, 250.75, 'ETB', 1000, 10, 'Telebirr', 'Pending', 'RCPT-300')"
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            dbName,
            29,
            true,
            AppDatabase.MIGRATION_25_26,
            AppDatabase.MIGRATION_26_27,
            AppDatabase.MIGRATION_27_28,
            AppDatabase.MIGRATION_28_29
        )

        migratedDb.query("SELECT amount FROM income WHERE id = 100").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("1234.56", c.getString(0))
        }
        migratedDb.query("SELECT amount FROM expenses WHERE id = 200").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("500.25", c.getString(0))
        }
        migratedDb.query("SELECT amount, originalAmount, receiptNumber FROM payments WHERE id = 300").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("250.75", c.getString(0))
            assertEquals("250.75", c.getString(1))
            assertEquals("RCPT-300", c.getString(2))
        }
        migratedDb.close()
    }
}
