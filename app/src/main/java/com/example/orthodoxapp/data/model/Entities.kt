package com.example.orthodoxapp.data.model

import androidx.room.*
import java.math.BigDecimal

/**
 * Canonical SRS Roles (Sec 3):
 * 3 staff roles (ADMIN, CASHIER, CONTROLLER) scoped by OrganizationId/OrganizationType
 * across the 4 hierarchy levels (PATRIARCHATE, DIOCESE, WOREDA, LOCAL_CHURCH), plus MEMBER.
 */
enum class UserRole {
    ADMIN,
    CASHIER,
    CONTROLLER,
    MEMBER;

    companion object {
        fun normalize(raw: String?): String = when (raw?.trim()?.uppercase()) {
            "ADMIN", "SYNOD_ADMIN", "DIOCESE_ADMIN", "INTERMEDIATE_UNIT_ADMIN", "CHURCH_ADMIN" -> "ADMIN"
            "CASHIER", "TREASURER" -> "CASHIER"
            "CONTROLLER", "FINANCIAL_CONTROLLER", "AUDITOR" -> "CONTROLLER"
            "MEMBER" -> "MEMBER"
            else -> "MEMBER"
        }

        fun fromString(raw: String?): UserRole = when (normalize(raw)) {
            "ADMIN" -> ADMIN
            "CASHIER" -> CASHIER
            "CONTROLLER" -> CONTROLLER
            else -> MEMBER
        }
    }
}

object OrganizationTypes {
    const val PATRIARCHATE = "PATRIARCHATE"
    const val DIOCESE = "DIOCESE"
    const val WOREDA = "WOREDA"
    const val LOCAL_CHURCH = "LOCAL_CHURCH"
}

@Entity(tableName = "organizations")
data class OrganizationEntity(
    @PrimaryKey val id: Long = 0,
    val name: String,
    val organizationType: String = OrganizationTypes.LOCAL_CHURCH,
    val parentOrganizationId: Long? = null,
    val parentOrganizationName: String? = null,
    val location: String? = null,
    val contactInformation: String? = null,
    val leaderName: String? = null,
    val status: String = "ACTIVE",
    val legacyDioceseId: Long? = null,
    val legacyIntermediateUnitId: Long? = null,
    val legacyChurchId: Long? = null
)

// --- USER CORE TABLES ---

@Entity(tableName = "roles")
data class Role(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String // SYNOD_ADMIN, DIOCESE_ADMIN, CHURCH_ADMIN, etc.
)

@Entity(tableName = "permissions")
data class Permission(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String // INCOME_CREATE, EXPENSE_APPROVE, etc.
)

// ============================================================
//  ETHIOPIAN ORTHODOX CHURCH HIERARCHY
//
//  Holy Synod (ቅዱስ ሲኖዶስ)
//      ↓
//  Diocese / Eparchy (ሀገረ ስብከት) — Bishop's Area
//      ↓
//  Church / Parish (ቤተ ክርስቲያን)
//      ↓
//  Members (ምዕመናን)
// ============================================================

/**
 * Diocese (ሀገረ ስብከት) — Ethiopian Orthodox episcopal territory.
 */
@Entity(tableName = "dioceses")
data class Diocese(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val bishopName: String? = null,
    val location: String? = null,
    val description: String? = null
)


/**
 * Level 3 in the five-level ecclesiastical hierarchy:
 * Holy Synod -> Diocese -> Intermediate Administrative Unit -> Local Church -> Church Department.
 */
@Entity(
    tableName = "intermediate_units",
    foreignKeys = [
        ForeignKey(entity = Diocese::class, parentColumns = ["id"], childColumns = ["dioceseId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("dioceseId")]
)
data class IntermediateUnit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dioceseId: Long,
    val administratorName: String? = null,
    val description: String? = null,
    val status: String = "ACTIVE"
)

/**
 * Individual Church / Parish (ቤተ ክርስቲያን).
 */
    @Entity(
        tableName = "churches",
        foreignKeys = [
            ForeignKey(entity = Diocese::class, parentColumns = ["id"], childColumns = ["dioceseId"], onDelete = ForeignKey.SET_NULL),
            ForeignKey(entity = IntermediateUnit::class, parentColumns = ["id"], childColumns = ["intermediateUnitId"], onDelete = ForeignKey.SET_NULL)
        ],
        indices = [
            Index("dioceseId"),
            Index("intermediateUnitId")
        ]
    )
    data class Church(
        @PrimaryKey(autoGenerate = true) val id: Long = 0,
        val name: String,
        val location: String? = null,
        val latitude: Double? = null,
        val longitude: Double? = null,
        val dioceseId: Long? = null,
        val intermediateUnitId: Long? = null,
        val status: String = "ACTIVE"
    )

/**
 * Level 5 in the five-level ecclesiastical hierarchy (e.g., Sunday School, Choir, Development).
 */
@Entity(
    tableName = "church_departments",
    foreignKeys = [
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("churchId")]
)
data class ChurchDepartment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val churchId: Long,
    val managerName: String? = null,
    val description: String? = null,
    val status: String = "ACTIVE"
)

/**
 * App User — linked to their level in the 5-level church hierarchy.
 */
@Entity(tableName = "users")
data class User(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val email: String,
    val roleId: Long? = null,
    val passwordHash: String,
    val organizationId: Long? = null,
    val organizationName: String? = null,
    val organizationType: String? = null,
    val churchId: Long? = null,
    val dioceseId: Long? = null,
    val intermediateUnitId: Long? = null,
    val departmentId: Long? = null,
    val phone: String? = null,
    val position: String? = null, // e.g., "Priest", "Chief Accountant", "Deacon"
    val status: String = "ACTIVE",
    val customChurchName: String? = null,
    val role: String? = null
)

@Entity(
    tableName = "user_roles",
    primaryKeys = ["userId", "roleId"],
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Role::class, parentColumns = ["id"], childColumns = ["roleId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("userId"), Index("roleId")]
)
data class UserRoleJoin(
    val userId: Long,
    val roleId: Long
)

@Entity(
    tableName = "role_permissions",
    primaryKeys = ["roleId", "permissionId"],
    foreignKeys = [
        ForeignKey(entity = Role::class, parentColumns = ["id"], childColumns = ["roleId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Permission::class, parentColumns = ["id"], childColumns = ["permissionId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("roleId"), Index("permissionId")]
)
data class RolePermissionJoin(
    val roleId: Long,
    val permissionId: Long
)

// --- FINANCIAL CORE SYSTEM ---

@Entity(
    tableName = "accounts",
    foreignKeys = [
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("churchId")]
)
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val churchId: Long,
    val name: String, // Cash, Bank, Project
    val balance: Double = 0.0
)

@Entity(
    tableName = "income",
    foreignKeys = [
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["createdBy"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["approvedBy"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("churchId"), Index("accountId"), Index("createdBy"), Index("approvedBy")]
)
data class Income(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val churchId: Long,
    val departmentId: Long? = null,
    val accountId: Long,
    val amount: BigDecimal, // Converted to ETB
    val source: String, // Tithe, Donation
    val status: String = "PENDING", // PENDING, APPROVED
    val createdBy: Long,
    val approvedBy: Long? = null,
    val category: String? = "Tithe",
    val date: Long = System.currentTimeMillis(),
    val description: String? = null,
    val paymentMethod: String? = "Cash",
    val referenceNumber: String? = null,
    val originalAmount: BigDecimal? = null,
    val originalCurrency: String? = "ETB",
    val clientTransactionId: String? = java.util.UUID.randomUUID().toString()
)

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["requestedBy"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["approvedBy"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("churchId"), Index("accountId"), Index("requestedBy"), Index("approvedBy")]
)
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val churchId: Long,
    val departmentId: Long? = null,
    val accountId: Long,
    val amount: BigDecimal,
    val category: String,
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED
    val requestedBy: Long,
    val approvedBy: Long? = null,
    val recipient: String? = null,
    val date: Long = System.currentTimeMillis(),
    val description: String? = null,
    val paymentMethod: String? = "Cash",
    val referenceNumber: String? = null,
    val clientTransactionId: String? = java.util.UUID.randomUUID().toString()
)

// --- CHURE SYSTEM (UNIQUE FEATURE) ---

@Entity(
    tableName = "chure_groups",
    foreignKeys = [
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("churchId")]
)
data class ChureGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val churchId: Long,
    val name: String,
    val contributionAmount: Double = 0.0,
    val frequency: String = "",
    val startDate: Long = 0L,
    val rotationIndex: Int = 0
)

@Entity(
    tableName = "chure_members",
    foreignKeys = [
        ForeignKey(entity = ChureGroup::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("groupId"), Index("userId")]
)
data class ChureMember(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val userId: Long,
    val contributionAmount: Double,
    val status: String = "ACTIVE"
)

@Entity(
    tableName = "chure_payments",
    foreignKeys = [
        ForeignKey(entity = ChureMember::class, parentColumns = ["id"], childColumns = ["memberId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("memberId")]
)
data class ChurePayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val memberId: Long,
    val amount: Double,
    val paymentDate: Long = System.currentTimeMillis(),
    val periodNumber: Int = 0,
    val status: String = "PAID" // PAID, LATE
)

@Entity(
    tableName = "chure_payouts",
    foreignKeys = [
        ForeignKey(entity = ChureGroup::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["recipientUserId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("groupId"), Index("recipientUserId")]
)
data class ChurePayout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val recipientUserId: Long,
    val amount: Double,
    val payoutDate: Long = System.currentTimeMillis(),
    val periodNumber: Int = 0
)

// --- AUDIT SYSTEM ---

@Entity(
    tableName = "audit_logs",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("userId")]
)
data class AuditLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long?,
    val action: String,
    val details: String? = null,
    val tableName: String = "",
    val recordId: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val oldValue: String? = null,
    val newValue: String? = null
)

// --- NOTIFICATION SYSTEM ---

@Entity(
    tableName = "notifications",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("userId")]
)
data class Notification(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val title: String,
    val message: String,
    val type: String, // Payment, Approval, Alert
    val entityId: Long? = null,
    val isRead: Boolean = false,
    val date: Long = System.currentTimeMillis()
)

// --- DOCUMENT SYSTEM ---

@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["uploadedBy"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("uploadedBy"), Index("churchId")]
)
data class Document(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileUrl: String,
    val fileType: String, // Receipt, Report
    val uploadedBy: Long?,
    val churchId: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val referenceType: String? = null,
    val referenceId: Long? = null
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(entity = Account::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("accountId"), Index("churchId")]
)
data class FinancialTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val churchId: Long,
    val amount: Double,
    val type: String, // INCOME, EXPENSE
    val description: String,
    val date: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("userId"), Index("churchId")]
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val churchId: Long,
    val title: String,
    val description: String,
    val dueDate: Long,
    val isCompleted: Boolean = false
)

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("churchId")]
)
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val churchId: Long,
    val category: String,
    val amount: Double,
    val period: String, // Monthly, Yearly
    val startDate: Long,
    val endDate: Long
)

@Entity(
    tableName = "ledger",
    foreignKeys = [
        ForeignKey(entity = Account::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("accountId")]
)
data class LedgerEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val churchId: Long = 0,
    val description: String = "",
    val debit: Double = 0.0,
    val credit: Double = 0.0,
    val referenceType: String, // Income, Expense
    val referenceId: Long,
    val date: Long = System.currentTimeMillis()
)

// --- SALARY MANAGEMENT SYSTEM ---

@Entity(
    tableName = "employees",
    foreignKeys = [
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("churchId")]
)
data class Employee(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val role: String, // Pastor, Cleaner, Accountant, etc.
    val churchId: Long,
    val phone: String? = null,
    val salary: Double = 0.0,
    val isActive: Boolean = true
)

@Entity(
    tableName = "salaries",
    foreignKeys = [
        ForeignKey(entity = Employee::class, parentColumns = ["id"], childColumns = ["employeeId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("employeeId")]
)
data class Salary(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val employeeId: Long,
    val amount: Double,
    val month: Int,
    val year: Int,
    val status: String = "PENDING", // PENDING, PAID, APPROVED
    val paidDate: Long? = null
)

@Entity(
    tableName = "salary_payments",
    foreignKeys = [
        ForeignKey(entity = Salary::class, parentColumns = ["id"], childColumns = ["salaryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["approvedBy"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("salaryId"), Index("approvedBy")]
)
data class SalaryPayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val salaryId: Long,
    val amountPaid: Double,
    val paymentMethod: String, // Cash, Bank, Telebirr
    val transactionDate: Long = System.currentTimeMillis(),
    val approvedBy: Long?
)

@Entity(
    tableName = "salary_ledger",
    foreignKeys = [
        ForeignKey(entity = Employee::class, parentColumns = ["id"], childColumns = ["employeeId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("employeeId")]
)
data class SalaryLedgerEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val employeeId: Long,
    val debit: Double = 0.0,
    val credit: Double = 0.0,
    val balanceAfter: Double,
    val referenceId: Long,
    val date: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "financial_approvals",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["reviewerId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("reviewerId")]
)
data class FinancialApproval(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entityType: String, // INCOME, EXPENSE, CHURCH
    val entityId: Long,
    val reviewerId: Long?,
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED
    val comments: String? = null,
    val stage: Int = 1,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "church_assets",
    foreignKeys = [
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("churchId")]
)
data class ChurchAsset(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String, // Land, Sacred Object, Vehicle, etc.
    val value: Double,
    val churchId: Long,
    val description: String? = null,
    val condition: String = "GOOD", // EXCELLENT, GOOD, FAIR, POOR
    val purchaseDate: Long = System.currentTimeMillis()
)


@Entity(
    tableName = "salary_approvals",
    foreignKeys = [
        ForeignKey(entity = Salary::class, parentColumns = ["id"], childColumns = ["salaryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["approvedBy"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("salaryId"), Index("approvedBy")]
)
data class SalaryApproval(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val salaryId: Long,
    val approvedBy: Long?,
    val status: String, // APPROVED, REJECTED
    val comment: String?,
    val date: Long = System.currentTimeMillis()
)


@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("churchId")]
)
data class Payment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val paymentType: String,
    val amount: BigDecimal,
    val originalAmount: BigDecimal,
    val currencyCode: String,
    val paymentDate: Long = System.currentTimeMillis(),
    val churchId: Long,
    val memberId: Long? = null,
    val paymentMethod: String,
    val referenceNumber: String? = null,
    val status: String = "Pending",
    val receiptNumber: String = "",
    val clientTransactionId: String? = null,
    val isSynced: Boolean = false
)

@Entity(tableName = "sync_queue")
data class SyncQueue(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entityType: String,
    val entityId: Long,
    val action: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isSynced: Int = 0,
    val retryCount: Int = 0,
    val lastError: String? = null
)

@Entity(tableName = "sync_logs")
data class SyncLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: String,
    val startTime: Long,
    val endTime: Long,
    val itemsProcessed: Int,
    val status: String,
    val errorMessage: String? = null
)

@Entity(
    tableName = "login_history",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("userId")]
)
data class LoginHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val loginTime: Long = System.currentTimeMillis(),
    val deviceName: String? = null,
    val ipAddress: String? = null,
    val status: String = "SUCCESS"
)

@Entity(
    tableName = "reports",
    foreignKeys = [
        ForeignKey(entity = Church::class, parentColumns = ["id"], childColumns = ["churchId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("churchId")]
)
data class Report(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val churchId: Long,
    val title: String,
    val type: String,
    val format: String,
    val generatedAt: Long = System.currentTimeMillis(),
    val fileUrl: String? = null,
    val generatedBy: Long
)

// Certificate moved to separate file Certificate.kt

// --- DTOs for UI ---

data class PaymentReceipt(
    val churchName: String,
    val amount: Double,
    val receiptNumber: String,
    val paymentDate: String,
    val paymentType: String,
    val paymentMethod: String,
    val referenceNumber: String? = null,
    val memberName: String? = null,
    val generatedBy: String,
    val verificationUrl: String
)

data class Currency(val code: String, val flag: String, val rateToEtb: Double)
