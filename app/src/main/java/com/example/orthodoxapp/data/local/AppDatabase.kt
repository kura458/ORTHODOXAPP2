package com.example.orthodoxapp.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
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
    version = 28,
    exportSchema = true
)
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

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "orthodox_database"
                )
                .addMigrations(MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28)
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
