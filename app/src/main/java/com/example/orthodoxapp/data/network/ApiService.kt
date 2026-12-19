package com.example.orthodoxapp.data.network

import com.example.orthodoxapp.data.model.*
import retrofit2.Response
import retrofit2.http.*

/**
 * Enterprise API Interface - Connection to ASP.NET Core Backend
 */
interface ApiService {

    // --- 🔐 AUTH MODULE ---
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("auth/register")
    suspend fun register(@Body user: User): Response<User>

    @POST("auth/accounts")
    suspend fun createAccount(@Body request: CreateAccountRequest): Response<CreateAccountResponse>

    @POST("auth/complete-setup")
    suspend fun completeAccountSetup(@Body request: CompleteAccountSetupRequest): Response<Unit>

    @POST("auth/password-reset/request")
    suspend fun requestPasswordReset(@Body request: PasswordResetRequestDto): Response<Unit>

    @POST("auth/password-reset/verify")
    suspend fun verifyPasswordResetOtp(@Body request: VerifyPasswordResetOtpDto): Response<VerifyPasswordResetOtpResponse>

    @POST("auth/password-reset/confirm")
    suspend fun confirmPasswordReset(@Body request: ConfirmPasswordResetDto): Response<Unit>

    // --- 💰 FINANCIAL MODULE ---
    @GET("financial/income")
    suspend fun getIncome(): Response<List<Income>>

    @POST("financial/income")
    suspend fun recordIncome(@Body income: Income): Response<Income>

    @POST("financial/income/{id}/approve")
    suspend fun approveIncome(@Path("id") id: Long): Response<Unit>

    @GET("financial/expenses")
    suspend fun getExpenses(): Response<List<Expense>>

    @POST("financial/expenses")
    suspend fun recordExpense(@Body expense: Expense): Response<Expense>

    // --- 🏢 ORGANIZATION MODULE ---
    @GET("organization/churches")
    suspend fun getChurches(): Response<List<Church>>

    @GET("organization/dioceses")
    suspend fun getDioceses(): Response<List<Diocese>>


    // --- 🛡️ AUDIT & REPORTING ---
    @GET("reports/church/{id}")
    suspend fun getChurchReport(@Path("id") id: Long): Response<FinancialSummary>

    // --- 💳 ENTERPRISE PAYMENT GATEWAY (Chapa, PayPal, Telebirr) ---
    @POST("payments/initialize")
    suspend fun initializePayment(@Body request: PaymentRequest): Response<PaymentInitResponse>

    @POST("payment/initiate")
    suspend fun initiateGatewayPayment(@Body request: GatewayPaymentInitiateRequest): Response<GatewayPaymentInitiateResponse>

    @GET("payment/status/{receiptNumber}")
    suspend fun getGatewayPaymentStatus(@Path("receiptNumber") receiptNumber: String): Response<GatewayPaymentStatusResponse>

    @GET("payments/verify/{transactionRef}")
    suspend fun verifyPayment(@Path("transactionRef") txRef: String): Response<PaymentVerificationResponse>
}

// Data Classes for Network Transfer
data class LoginRequest(val email: String, val password: String)
data class UserDto(
    val id: Long,
    val name: String = "",
    val email: String = "",
    val phone: String? = null,
    val isActive: Boolean = true,
    val roleId: Long = 7L,
    val roleName: String = "MEMBER",
    val churchId: Long? = null,
    val churchName: String? = null,
    val dioceseId: Long? = null,
    val dioceseName: String? = null
) {
    fun toUserEntity(): User = User(
        id = id,
        name = name,
        email = email,
        passwordHash = "", // Never store server passwords or hashes locally
        roleId = roleId,
        churchId = churchId,
        dioceseId = dioceseId,
        role = roleName.ifBlank { "MEMBER" },
        status = if (isActive) "ACTIVE" else "INACTIVE"
    )
}
data class CreateAccountRequest(
    val name: String,
    val email: String,
    val roleId: Long,
    val churchId: Long? = null,
    val dioceseId: Long? = null
)
data class CreateAccountResponse(
    val user: UserDto,
    val setupToken: String,
    val setupExpiresAtUtc: String
)
data class CompleteAccountSetupRequest(
    val email: String,
    val setupToken: String,
    val newPassword: String
)
data class PasswordResetRequestDto(val email: String)
data class VerifyPasswordResetOtpDto(val email: String, val otp: String)
data class VerifyPasswordResetOtpResponse(val resetToken: String, val expiresAtUtc: String)
data class ConfirmPasswordResetDto(val email: String, val resetToken: String, val newPassword: String)
data class AuthResponse(val token: String, val user: UserDto)
data class FinancialSummary(val totalIncome: Double, val totalExpense: Double, val balance: Double)

// Payment Data Classes
data class PaymentRequest(
    val amount: Double,
    val currency: String = "ETB",
    val email: String,
    val firstName: String,
    val lastName: String,
    val purpose: String, // "TITHE", "DONATION", "CHURE"
    val provider: String // "CHAPA", "PAYPAL", "TELEBIRR"
)

data class PaymentInitResponse(
    val checkoutUrl: String,
    val transactionReference: String
)

data class PaymentVerificationResponse(
    val status: String, // "SUCCESS", "PENDING", "FAILED"
    val amountPaid: Double,
    val transactionReference: String,
    val message: String
)

data class GatewayPaymentInitiateRequest(
    val paymentType: String,
    val originalAmount: Double,
    val currencyCode: String = "ETB",
    val churchId: Long,
    val memberId: Long? = null,
    val paymentMethod: String,
    val referenceNumber: String? = null
)

data class GatewayPaymentInitiateResponse(
    val paymentId: String,
    val receiptNumber: String,
    val status: String,
    val provider: String,
    val checkoutUrl: String,
    val amountEtb: Double
)

data class GatewayPaymentStatusResponse(
    val paymentId: String,
    val receiptNumber: String,
    val status: String,
    val paymentMethod: String,
    val amountEtb: Double,
    val verifiedAtUtc: String? = null
)
