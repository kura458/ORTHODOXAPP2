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
                "INSERT INTO dioceses (id, name, region) VALUES (1, 'Addis', 'Central')"
            )
            execSQL(
                "INSERT INTO churches (id, name, dioceseId, address, status) VALUES (10, 'St Mary', 1, 'Addis', 'ACTIVE')"
            )
            execSQL(
                "INSERT INTO accounts (id, churchId, name, balance) VALUES (1, 10, 'Cash', 0.0)"
            )
            execSQL(
                "INSERT INTO users (id, name, email, passwordHash, roleId, churchId, dioceseId, status, createdAt) " +
                    "VALUES (4, 'Treasurer', 't@church.org', 'hash', 4, 10, 1, 'ACTIVE', 1000)"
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
}
