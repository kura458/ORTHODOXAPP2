package com.example.orthodoxapp.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.orthodoxapp.data.local.dao.FinanceDao
import com.example.orthodoxapp.data.local.dao.UserDao
import com.example.orthodoxapp.data.local.dao.SyncDao
import com.example.orthodoxapp.data.model.*
import com.example.orthodoxapp.data.model.Certificate
import com.example.orthodoxapp.security.DatabaseKeyManager
import com.example.orthodoxapp.utils.Constants
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        Certificate::class,
        User::class,
        Role::class,
        Diocese::class,
        Church::class,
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
    version = 27,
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

        fun getDatabase(context: android.content.Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                System.loadLibrary("sqlcipher")
                val passphrase = DatabaseKeyManager.getOrCreatePassphrase(context)
                val factory = SupportOpenHelperFactory(passphrase)
                val instance = androidx.room.Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    Constants.DATABASE_NAME
                )
                .openHelperFactory(factory)
                .addMigrations(MIGRATION_25_26, MIGRATION_26_27)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
