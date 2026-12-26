package com.example.orthodoxapp.data.network

import com.example.orthodoxapp.data.model.*
import retrofit2.Response
import retrofit2.http.*
import java.math.BigDecimal

/**
 * Authoritative v1 API Contract matching ASP.NET Core /api/v1 endpoints.
 */
interface ApiService {

    // --- AUTH MODULE (/api/v1/auth) ---
    @POST("v1/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @GET("v1/auth/public-churches")
    suspend fun getPublicChurches(): Response<List<PublicChurchDto>>

    @POST("v1/auth/register-member")
    suspend fun registerMember(@Body request: MemberRegisterRequestDto): Response<MemberRegisterResponseDto>

    @GET("v1/auth/pending-members")
    suspend fun getPendingMembers(): Response<List<UserDto>>

    @POST("v1/auth/members/{userId}/approve")
    suspend fun approveMember(@Path("userId") userId: Long): Response<Unit>

    @POST("v1/auth/members/{userId}/reject")
    suspend fun rejectMember(@Path("userId") userId: Long, @Body request: RejectMemberRequestDto): Response<Unit>

    @POST("v1/auth/accounts")
    suspend fun createAccount(@Body request: CreateAccountRequest): Response<CreateAccountResponse>

    @POST("v1/auth/complete-setup")
    suspend fun completeAccountSetup(@Body request: CompleteAccountSetupRequest): Response<Unit>

    @POST("v1/auth/password-reset/request")
    suspend fun requestPasswordReset(@Body request: PasswordResetRequestDto): Response<Unit>

    @POST("v1/auth/password-reset/verify")
    suspend fun verifyPasswordResetOtp(@Body request: VerifyPasswordResetOtpDto): Response<VerifyPasswordResetOtpResponse>

    @POST("v1/auth/password-reset/confirm")
    suspend fun confirmPasswordReset(@Body request: ConfirmPasswordResetDto): Response<Unit>

    @PUT("v1/auth/profile")
    suspend fun updateProfile(@Body request: UpdateProfileRequestDto): Response<UserDto>

    @POST("v1/auth/change-password")
    suspend fun changePassword(@Body request: ChangePasswordRequestDto): Response<Unit>

    @POST("v1/auth/users/{userId}/reset-password")
    suspend fun adminResetPassword(
        @Path("userId") userId: Long,
        @Body request: AdminResetPasswordRequestDto
    ): Response<AdminResetPasswordResponseDto>

    @POST("v1/auth/users/{userId}/status")
    suspend fun setUserActiveStatus(
        @Path("userId") userId: Long,
        @Body request: SetUserStatusRequestDto
    ): Response<UserDto>

    @GET("v1/auth/users")
    suspend fun getScopedUsers(): Response<List<UserDto>>

    @PUT("v1/auth/users/{userId}")
    suspend fun updateSubordinateUser(
        @Path("userId") userId: Long,
        @Body request: UpdateSubordinateUserRequestDto
    ): Response<UserDto>

    @DELETE("v1/auth/users/{userId}")
    suspend fun deleteSubordinateUser(@Path("userId") userId: Long): Response<Unit>

    // --- FINANCIAL MODULE (/api/v1/financial) ---
    @GET("v1/financial/income")
    suspend fun getIncome(
        @Query("status") status: String? = null,
        @Query("category") category: String? = null,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 50
    ): Response<List<Income>>

    @POST("v1/financial/income")
    suspend fun recordIncome(@Body request: CreateIncomeRequestDto): Response<Income>

    @POST("v1/financial/income/{id}/submit")
    suspend fun submitIncome(@Path("id") id: Long): Response<Income>

    @POST("v1/financial/income/{id}/verify")
    suspend fun verifyIncome(@Path("id") id: Long): Response<Unit>

    @POST("v1/financial/income/{id}/approve")
    suspend fun approveIncome(@Path("id") id: Long): Response<Unit>

    @POST("v1/financial/income/{id}/reject")
    suspend fun rejectIncome(@Path("id") id: Long, @Body request: RejectTransactionRequestDto): Response<Unit>

    @GET("v1/financial/expenses")
    suspend fun getExpenses(
        @Query("status") status: String? = null,
        @Query("category") category: String? = null,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 50
    ): Response<List<Expense>>

    @POST("v1/financial/expenses")
    suspend fun recordExpense(@Body request: CreateExpenseRequestDto): Response<Expense>

    @POST("v1/financial/expenses/{id}/submit")
    suspend fun submitExpense(@Path("id") id: Long): Response<Expense>

    @POST("v1/financial/expenses/{id}/verify")
    suspend fun verifyExpense(@Path("id") id: Long): Response<Unit>

    @POST("v1/financial/expenses/{id}/approve")
    suspend fun approveExpense(@Path("id") id: Long): Response<Unit>

    @POST("v1/financial/expenses/{id}/reject")
    suspend fun rejectExpense(@Path("id") id: Long, @Body request: RejectTransactionRequestDto): Response<Unit>

    @GET("v1/financial/totals")
    suspend fun getApprovedTotals(@Query("currency") currency: String = "ETB"): Response<ApprovedTotalsResponseDto>

    @GET("v1/financial/contributions")
    suspend fun getContributions(
        @Query("status") status: String? = null,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 50
    ): Response<List<MemberContributionDto>>

    @POST("v1/financial/contributions")
    suspend fun recordContribution(@Body request: CreateContributionRequestDto): Response<MemberContributionDto>

    @POST("v1/financial/contributions/{id}/verify")
    suspend fun verifyContribution(@Path("id") id: Long): Response<Unit>

    @POST("v1/financial/contributions/{id}/approve")
    suspend fun approveContribution(@Path("id") id: Long): Response<Unit>

    @POST("v1/financial/contributions/{id}/reject")
    suspend fun rejectContribution(@Path("id") id: Long, @Body request: RejectTransactionRequestDto): Response<Unit>

    @GET("v1/financial/contributions/summary")
    suspend fun getContributionSummary(@Query("currency") currency: String = "ETB"): Response<ContributionSummaryResponseDto>

    @GET("v1/financial/exchange-rates")
    suspend fun getAuthorizedExchangeRates(): Response<List<ServerExchangeRateDto>>

    // --- ORGANIZATION MODULE (/api/v1/organization) ---
    @GET("v1/organization/organizations")
    suspend fun getOrganizations(
        @Query("type") type: String? = null,
        @Query("parentId") parentId: Long? = null
    ): Response<List<OrganizationDto>>

    @POST("v1/organization/organizations")
    suspend fun createOrganization(@Body request: CreateOrganizationRequestDto): Response<OrganizationDto>

    @GET("v1/organization/churches")
    suspend fun getChurches(): Response<List<Church>>

    @DELETE("v1/organization/churches/{id}")
    suspend fun deleteChurch(@Path("id") id: Long): Response<Unit>

    @DELETE("v1/organization/dioceses/{id}")
    suspend fun deleteDiocese(@Path("id") id: Long): Response<Unit>

    @DELETE("v1/organization/organizations/{id}")
    suspend fun deleteOrganization(@Path("id") id: Long): Response<Unit>

    @GET("v1/organization/dioceses")
    suspend fun getDioceses(): Response<List<Diocese>>

    @GET("v1/organization/intermediate-units")
    suspend fun getIntermediateUnits(): Response<List<IntermediateUnit>>

    @POST("v1/organization/dioceses")
    suspend fun createDiocese(@Body request: SaveDioceseRequestDto): Response<Diocese>

    @PUT("v1/organization/dioceses/{id}")
    suspend fun updateDiocese(@Path("id") id: Long, @Body request: SaveDioceseRequestDto): Response<Diocese>

    @POST("v1/organization/churches")
    suspend fun createChurch(@Body request: SaveChurchRequestDto): Response<Church>

    @PUT("v1/organization/churches/{id}")
    suspend fun updateChurch(@Path("id") id: Long, @Body request: SaveChurchRequestDto): Response<Church>

    @POST("v1/organization/departments")
    suspend fun createDepartment(@Body request: SaveDepartmentRequestDto): Response<ChurchDepartment>

    // --- REPORTING (/api/v1/report) ---
    @GET("v1/report/church/{id}")
    suspend fun getChurchReport(@Path("id") id: Long): Response<FinancialSummary>

    // --- PAYMENT GATEWAY (/api/v1/payment) ---
    @POST("v1/payment/initiate")
    suspend fun initiateGatewayPayment(@Body request: GatewayPaymentInitiateRequest): Response<GatewayPaymentInitiateResponse>

    @GET("v1/payment/status/{receiptNumber}")
    suspend fun getGatewayPaymentStatus(@Path("receiptNumber") receiptNumber: String): Response<GatewayPaymentStatusResponse>

    @GET("v1/report/church/{churchId}/summary")
    suspend fun getChurchReportSummary(
        @Path("churchId") churchId: Long,
        @Query("period") period: String = "ALL"
    ): Response<ChurchFinancialReportResponse>
}

// Data Classes for Network Transfer
data class LoginRequest(val email: String, val password: String)
data class ChangePasswordRequestDto(
    val currentPassword: String,
    val newPassword: String
)

data class SetUserStatusRequestDto(
    val isActive: Boolean
)

data class UpdateSubordinateUserRequestDto(
    val name: String,
    val email: String? = null,
    val phone: String? = null,
    val roleId: Long? = null
)

data class AdminResetPasswordRequestDto(val newPassword: String? = null)
data class AdminResetPasswordResponseDto(
    val userId: Long,
    val name: String,
    val email: String,
    val temporaryPassword: String
)
data class SaveDioceseRequestDto(
    val name: String,
    val bishopName: String? = null,
    val description: String? = null
)
data class SaveChurchRequestDto(
    val name: String,
    val location: String? = null,
    val dioceseId: Long,
    val intermediateUnitId: Long? = null
)
data class SaveDepartmentRequestDto(
    val name: String,
    val churchId: Long,
    val managerName: String? = null,
    val description: String? = null
)
data class UserDto(
    val id: Long,
    val name: String = "",
    val email: String = "",
    val phone: String? = null,
    val address: String? = null,
    val memberCode: String? = null,
    val verificationStatus: String = "APPROVED",
    val isActive: Boolean = true,
    val roleId: Long = 0L,
    val roleName: String = "",
    val organizationId: Long? = null,
    val organizationName: String? = null,
    val organizationType: String? = null,
    val churchId: Long? = null,
    val churchName: String? = null,
    val dioceseId: Long? = null,
    val dioceseName: String? = null,
    val intermediateUnitId: Long? = null,
    val departmentId: Long? = null,
    val permissions: List<String> = emptyList()
) {
    fun toUserEntity(): User = User(
        id = id,
        name = name,
        email = email,
        phone = phone,
        passwordHash = "", // Never store server passwords or hashes locally
        roleId = roleId,
        organizationId = organizationId,
        organizationName = organizationName,
        organizationType = organizationType,
        churchId = churchId,
        dioceseId = dioceseId,
        intermediateUnitId = intermediateUnitId,
        departmentId = departmentId,
        role = UserRole.normalize(roleName),
        status = if (isActive) "ACTIVE" else "INACTIVE"
    )
}
data class OrganizationDto(
    val id: Long,
    val name: String,
    val organizationType: String,
    val parentOrganizationId: Long? = null,
    val parentOrganizationName: String? = null,
    val location: String? = null,
    val contactInformation: String? = null,
    val leaderName: String? = null,
    val status: String = "ACTIVE",
    val legacyDioceseId: Long? = null,
    val legacyIntermediateUnitId: Long? = null,
    val legacyChurchId: Long? = null
) {
    fun toEntity(): OrganizationEntity = OrganizationEntity(
        id = id,
        name = name,
        organizationType = organizationType,
        parentOrganizationId = parentOrganizationId,
        parentOrganizationName = parentOrganizationName,
        location = location,
        contactInformation = contactInformation,
        leaderName = leaderName,
        status = status,
        legacyDioceseId = legacyDioceseId,
        legacyIntermediateUnitId = legacyIntermediateUnitId,
        legacyChurchId = legacyChurchId
    )
}
data class CreateOrganizationRequestDto(
    val name: String,
    val organizationType: String,
    val parentOrganizationId: Long? = null,
    val location: String? = null,
    val contactInformation: String? = null,
    val leaderName: String? = null
)
data class CreateAccountRequest(
    val name: String,
    val email: String,
    val roleId: Long,
    val phone: String? = null,
    val address: String? = null,
    val memberCode: String? = null,
    val verificationStatus: String = "APPROVED",
    val isActive: Boolean = true,
    val organizationId: Long? = null,
    val churchId: Long? = null,
    val dioceseId: Long? = null,
    val intermediateUnitId: Long? = null,
    val departmentId: Long? = null,
    val initialPermissions: List<String>? = null
)
data class PublicChurchDto(
    val id: Long,
    val name: String,
    val location: String? = null,
    val dioceseId: Long
)
data class MemberRegisterRequestDto(
    val fullName: String,
    val phone: String,
    val email: String? = null,
    val address: String,
    val churchId: Long,
    val memberCode: String? = null,
    val password: String,
    val confirmPassword: String
)
data class MemberRegisterResponseDto(
    val userId: Long,
    val memberCode: String = "",
    val verificationStatus: String = "PENDING_VERIFICATION",
    val message: String = "",
    val localChurchAdminName: String? = null,
    val localChurchAdminPhone: String? = null
)
data class RejectMemberRequestDto(val reason: String)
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
data class UpdateProfileRequestDto(val name: String, val phone: String? = null)
data class AuthResponse(val token: String, val user: UserDto)
data class FinancialSummary(val totalIncome: BigDecimal, val totalExpense: BigDecimal, val balance: BigDecimal)

data class CreateIncomeRequestDto(
    val churchId: Long? = null,
    val organizationId: Long? = null,
    val departmentId: Long? = null,
    val amount: BigDecimal,
    val currency: String = "ETB",
    val originalAmount: BigDecimal? = null,
    val originalCurrency: String? = "ETB",
    val source: String,
    val category: String = "Tithe",
    val status: String? = null,
    val description: String? = null,
    val paymentMethod: String? = "Cash",
    val referenceNumber: String? = null,
    val clientTransactionId: String? = null
)

data class CreateExpenseRequestDto(
    val churchId: Long? = null,
    val organizationId: Long? = null,
    val departmentId: Long? = null,
    val amount: BigDecimal,
    val currency: String = "ETB",
    val recipient: String,
    val category: String = "Maintenance",
    val status: String? = null,
    val description: String? = null,
    val paymentMethod: String? = "Cash",
    val referenceNumber: String? = null,
    val clientTransactionId: String? = null
)

data class RejectTransactionRequestDto(val reason: String)

data class ApprovedTotalsResponseDto(
    val currency: String,
    val approvedIncome: BigDecimal,
    val approvedExpenses: BigDecimal,
    val approvedBalance: BigDecimal
)

data class MemberContributionDto(
    val id: Long,
    val churchId: Long,
    val memberId: Long,
    val amount: BigDecimal,
    val currency: String,
    val category: String,
    val status: String,
    val date: String,
    val referenceNumber: String? = null
)

data class CreateContributionRequestDto(
    val churchId: Long,
    val memberId: Long,
    val amount: BigDecimal,
    val currency: String = "ETB",
    val category: String = "Tithe",
    val referenceNumber: String? = null,
    val notes: String? = null,
    val clientTransactionId: String? = null,
    val status: String = "SUBMITTED"
)

data class ContributionSummaryResponseDto(
    val currency: String,
    val approvedContributions: BigDecimal,
    val count: Int
)

data class GatewayPaymentInitiateRequest(
    val paymentType: String,
    val originalAmount: BigDecimal,
    val currencyCode: String = "ETB",
    val churchId: Long,
    val memberId: Long? = null,
    val paymentMethod: String,
    val referenceNumber: String? = null,
    val clientTransactionId: String? = null
)

data class GatewayPaymentInitiateResponse(
    val paymentId: String,
    val receiptNumber: String,
    val status: String,
    val provider: String,
    val checkoutUrl: String,
    val amountEtb: BigDecimal
)

data class GatewayPaymentStatusResponse(
    val paymentId: String,
    val receiptNumber: String,
    val status: String,
    val paymentMethod: String,
    val amountEtb: BigDecimal,
    val verifiedAtUtc: String? = null
)

data class ChurchFinancialReportResponse(
    val churchId: Long,
    val churchName: String,
    val period: String,
    val totalIncome: BigDecimal,
    val totalExpenses: BigDecimal,
    val netBalance: BigDecimal,
    val generatedAt: String
)

data class ServerExchangeRateDto(
    val currencyCode: String,
    val rateToEtb: Double,
    val source: String,
    val lastUpdatedUtc: String,
    val isStale: Boolean
)
