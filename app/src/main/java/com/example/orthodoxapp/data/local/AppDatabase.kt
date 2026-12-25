package com.example.orthodoxapp.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.orthodoxapp.data.local.dao.FinanceDao
import com.example.orthodoxapp.data.local.dao.UserDao
import com.example.orthodoxapp.data.local.dao.SyncDao
import com.example.orthodoxapp.data.model.*
import com.example.orthodoxapp.data.model.Certificate

@Database(
    entities = [
        Certificate::class,
        User::class,
        Role::class,
        OrganizationEntity::class,
        Diocese::class,
        IntermediateUnit::class,
        Church::class,
        ChurchDepartment::class,
        Income::class,
        Expense::class,
        SyncQueue::class,
        AuditLog::class,
        FinancialTransaction::class,
        Account::class,
        ChureGroup::class,
        ChureMember::class,
        ChurePayment::class,
        ChurePayout::class,
        Payment::class,
        Permission::class,
        UserRoleJoin::class,
        RolePermissionJoin::class,
        Notification::class,
        Document::class,
        Reminder::class,
        Budget::class,
        LedgerEntry::class,
        Employee::class,
        Salary::class,
        SalaryPayment::class,
        SalaryLedgerEntry::class,
        SalaryApproval::class,
        SyncLog::class,
        LoginHistory::class,
        Report::class,
        ChurchAsset::class,
        FinancialApproval::class
    ],
    version = 31,
    exportSchema = true
)
@TypeConverters(MoneyTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun financeDao(): FinanceDao
    abstract fun userDao(): UserDao
    abstract fun syncDao(): SyncDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE income ADD COLUMN clientTransactionId TEXT")
                db.execSQL("ALTER TABLE expenses ADD COLUMN clientTransactionId TEXT")
            }
        }

        val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE payments ADD COLUMN clientTransactionId TEXT")
                db.execSQL("ALTER TABLE payments ADD COLUMN isSynced INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS intermediate_units (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        dioceseId INTEGER NOT NULL,
                        administratorName TEXT,
                        description TEXT,
                        status TEXT NOT NULL DEFAULT 'ACTIVE',
                        FOREIGN KEY(dioceseId) REFERENCES dioceses(id) ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_intermediate_units_dioceseId ON intermediate_units(dioceseId)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS church_departments (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        churchId INTEGER NOT NULL,
                        managerName TEXT,
                        description TEXT,
                        status TEXT NOT NULL DEFAULT 'ACTIVE',
                        FOREIGN KEY(churchId) REFERENCES churches(id) ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_church_departments_churchId ON church_departments(churchId)")

                db.execSQL("ALTER TABLE churches ADD COLUMN intermediateUnitId INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_churches_intermediateUnitId ON churches(intermediateUnitId)")

                db.execSQL("ALTER TABLE users ADD COLUMN intermediateUnitId INTEGER")
                db.execSQL("ALTER TABLE users ADD COLUMN departmentId INTEGER")

                // Migrate legacy role IDs (6=AUDITOR -> 5=FINANCIAL_CONTROLLER, 9=DEPARTMENT_MANAGER -> 3=CHURCH_ADMIN)
                db.execSQL("UPDATE users SET roleId = 5, role = 'FINANCIAL_CONTROLLER' WHERE roleId = 6")
                db.execSQL("UPDATE users SET roleId = 3, role = 'CHURCH_ADMIN' WHERE roleId = 9")
            }
        }

        val MIGRATION_28_29 = object : Migration(28, 29) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Convert REAL monetary columns in income, expenses, and payments to exact TEXT decimals
                // and add structured departmentId to income and expenses without losing precision.
                db.execSQL("""
                    CREATE TABLE income_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        churchId INTEGER NOT NULL,
                        departmentId INTEGER,
                        accountId INTEGER NOT NULL,
                        amount TEXT NOT NULL,
                        source TEXT NOT NULL,
                        status TEXT NOT NULL,
                        createdBy INTEGER NOT NULL,
                        approvedBy INTEGER,
                        category TEXT,
                        date INTEGER NOT NULL,
                        description TEXT,
                        paymentMethod TEXT,
                        referenceNumber TEXT,
                        originalAmount TEXT,
                        originalCurrency TEXT,
                        clientTransactionId TEXT,
                        FOREIGN KEY(churchId) REFERENCES churches(id) ON DELETE CASCADE,
                        FOREIGN KEY(accountId) REFERENCES accounts(id) ON DELETE CASCADE,
                        FOREIGN KEY(createdBy) REFERENCES users(id) ON DELETE SET NULL,
                        FOREIGN KEY(approvedBy) REFERENCES users(id) ON DELETE SET NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO income_new (id, churchId, departmentId, accountId, amount, source, status, createdBy, approvedBy, category, date, description, paymentMethod, referenceNumber, originalAmount, originalCurrency, clientTransactionId)
                    SELECT id, churchId, NULL, accountId, PRINTF('%.2f', amount), source, status, createdBy, approvedBy, category, date, description, paymentMethod, referenceNumber,
                           CASE WHEN originalAmount IS NOT NULL THEN PRINTF('%.2f', originalAmount) ELSE NULL END,
                           originalCurrency, clientTransactionId
                    FROM income
                """.trimIndent())
                db.execSQL("DROP TABLE income")
                db.execSQL("ALTER TABLE income_new RENAME TO income")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_income_churchId ON income(churchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_income_accountId ON income(accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_income_createdBy ON income(createdBy)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_income_approvedBy ON income(approvedBy)")

                db.execSQL("""
                    CREATE TABLE expenses_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        churchId INTEGER NOT NULL,
                        departmentId INTEGER,
                        accountId INTEGER NOT NULL,
                        amount TEXT NOT NULL,
                        category TEXT NOT NULL,
                        status TEXT NOT NULL,
                        requestedBy INTEGER NOT NULL,
                        approvedBy INTEGER,
                        recipient TEXT,
                        date INTEGER NOT NULL,
                        description TEXT,
                        paymentMethod TEXT,
                        referenceNumber TEXT,
                        clientTransactionId TEXT,
                        FOREIGN KEY(churchId) REFERENCES churches(id) ON DELETE CASCADE,
                        FOREIGN KEY(accountId) REFERENCES accounts(id) ON DELETE CASCADE,
                        FOREIGN KEY(requestedBy) REFERENCES users(id) ON DELETE SET NULL,
                        FOREIGN KEY(approvedBy) REFERENCES users(id) ON DELETE SET NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO expenses_new (id, churchId, departmentId, accountId, amount, category, status, requestedBy, approvedBy, recipient, date, description, paymentMethod, referenceNumber, clientTransactionId)
                    SELECT id, churchId, NULL, accountId, PRINTF('%.2f', amount), category, status, requestedBy, approvedBy, recipient, date, description, paymentMethod, referenceNumber, clientTransactionId
                    FROM expenses
                """.trimIndent())
                db.execSQL("DROP TABLE expenses")
                db.execSQL("ALTER TABLE expenses_new RENAME TO expenses")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_churchId ON expenses(churchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_accountId ON expenses(accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_requestedBy ON expenses(requestedBy)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_approvedBy ON expenses(approvedBy)")

                db.execSQL("""
                    CREATE TABLE payments_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        paymentType TEXT NOT NULL,
                        amount TEXT NOT NULL,
                        originalAmount TEXT NOT NULL,
                        currencyCode TEXT NOT NULL,
                        paymentDate INTEGER NOT NULL,
                        churchId INTEGER NOT NULL,
                        memberId INTEGER,
                        paymentMethod TEXT NOT NULL,
                        referenceNumber TEXT,
                        status TEXT NOT NULL,
                        receiptNumber TEXT NOT NULL,
                        clientTransactionId TEXT,
                        isSynced INTEGER NOT NULL,
                        FOREIGN KEY(churchId) REFERENCES churches(id) ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO payments_new (id, paymentType, amount, originalAmount, currencyCode, paymentDate, churchId, memberId, paymentMethod, referenceNumber, status, receiptNumber, clientTransactionId, isSynced)
                    SELECT id, paymentType, PRINTF('%.2f', amount), PRINTF('%.2f', originalAmount), currencyCode, paymentDate, churchId, memberId, paymentMethod, referenceNumber, status, receiptNumber, clientTransactionId, isSynced
                    FROM payments
                """.trimIndent())
                db.execSQL("DROP TABLE payments")
                db.execSQL("ALTER TABLE payments_new RENAME TO payments")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payments_churchId ON payments(churchId)")
            }
        }

        val MIGRATION_29_30 = object : Migration(29, 30) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS organizations (
                        id INTEGER PRIMARY KEY NOT NULL,
                        name TEXT NOT NULL,
                        organizationType TEXT NOT NULL,
                        parentOrganizationId INTEGER,
                        parentOrganizationName TEXT,
                        location TEXT,
                        contactInformation TEXT,
                        leaderName TEXT,
                        status TEXT NOT NULL,
                        legacyDioceseId INTEGER,
                        legacyIntermediateUnitId INTEGER,
                        legacyChurchId INTEGER
                    )
                """.trimIndent())

                val existingCols = mutableSetOf<String>()
                db.query("PRAGMA table_info(users)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) existingCols.add(cursor.getString(nameIdx))
                    }
                }
                if (!existingCols.contains("organizationId")) {
                    db.execSQL("ALTER TABLE users ADD COLUMN organizationId INTEGER")
                }
                if (!existingCols.contains("organizationName")) {
                    db.execSQL("ALTER TABLE users ADD COLUMN organizationName TEXT")
                }
                if (!existingCols.contains("organizationType")) {
                    db.execSQL("ALTER TABLE users ADD COLUMN organizationType TEXT")
                }

                db.execSQL("UPDATE users SET role = 'ADMIN' WHERE role IN ('SYNOD_ADMIN','DIOCESE_ADMIN','INTERMEDIATE_UNIT_ADMIN','CHURCH_ADMIN')")
                db.execSQL("UPDATE users SET role = 'CASHIER' WHERE role = 'TREASURER'")
                db.execSQL("UPDATE users SET role = 'CONTROLLER' WHERE role IN ('FINANCIAL_CONTROLLER','AUDITOR')")
            }
        }

        val MIGRATION_30_31 = object : Migration(30, 31) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS income_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        churchId INTEGER NOT NULL,
                        departmentId INTEGER,
                        accountId INTEGER NOT NULL,
                        amount TEXT NOT NULL,
                        source TEXT NOT NULL,
                        status TEXT NOT NULL,
                        createdBy INTEGER NOT NULL,
                        approvedBy INTEGER,
                        category TEXT,
                        date INTEGER NOT NULL,
                        description TEXT,
                        paymentMethod TEXT,
                        referenceNumber TEXT,
                        originalAmount TEXT,
                        originalCurrency TEXT,
                        clientTransactionId TEXT,
                        FOREIGN KEY(churchId) REFERENCES churches(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(createdBy) REFERENCES users(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(approvedBy) REFERENCES users(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO income_new (id, churchId, departmentId, accountId, amount, source, status, createdBy, approvedBy, category, date, description, paymentMethod, referenceNumber, originalAmount, originalCurrency, clientTransactionId)
                    SELECT id, churchId, departmentId, accountId, amount, source, status, createdBy, approvedBy, category, date, description, paymentMethod, referenceNumber, originalAmount, originalCurrency, clientTransactionId FROM income
                """.trimIndent())
                db.execSQL("DROP TABLE income")
                db.execSQL("ALTER TABLE income_new RENAME TO income")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_income_churchId ON income(churchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_income_accountId ON income(accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_income_createdBy ON income(createdBy)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_income_approvedBy ON income(approvedBy)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS expenses_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        churchId INTEGER NOT NULL,
                        departmentId INTEGER,
                        accountId INTEGER NOT NULL,
                        amount TEXT NOT NULL,
                        category TEXT NOT NULL,
                        status TEXT NOT NULL,
                        requestedBy INTEGER NOT NULL,
                        approvedBy INTEGER,
                        recipient TEXT,
                        date INTEGER NOT NULL,
                        description TEXT,
                        paymentMethod TEXT,
                        referenceNumber TEXT,
                        clientTransactionId TEXT,
                        FOREIGN KEY(churchId) REFERENCES churches(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(requestedBy) REFERENCES users(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(approvedBy) REFERENCES users(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO expenses_new (id, churchId, departmentId, accountId, amount, category, status, requestedBy, approvedBy, recipient, date, description, paymentMethod, referenceNumber, clientTransactionId)
                    SELECT id, churchId, departmentId, accountId, amount, category, status, requestedBy, approvedBy, recipient, date, description, paymentMethod, referenceNumber, clientTransactionId FROM expenses
                """.trimIndent())
                db.execSQL("DROP TABLE expenses")
                db.execSQL("ALTER TABLE expenses_new RENAME TO expenses")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_churchId ON expenses(churchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_accountId ON expenses(accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_requestedBy ON expenses(requestedBy)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_approvedBy ON expenses(approvedBy)")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val builder = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "orthodox_database"
                )
                .addMigrations(MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28, MIGRATION_28_29, MIGRATION_29_30, MIGRATION_30_31)
                val instance = builder.build()
                INSTANCE = instance
                instance
            }
        }
    }
}
