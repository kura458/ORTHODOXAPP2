package com.example.orthodoxapp.data.repository

import com.example.orthodoxapp.data.local.AppDatabase
import com.example.orthodoxapp.data.local.dao.FinanceDao
import com.example.orthodoxapp.data.local.dao.SyncDao
import com.example.orthodoxapp.data.model.*
import com.example.orthodoxapp.data.network.ApiService
import com.example.orthodoxapp.data.network.AuthResponse
import com.example.orthodoxapp.data.network.LoginRequest
import com.example.orthodoxapp.security.SecurityManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import androidx.room.withTransaction

@Suppress("SpellCheckingInspection", "unused")
class FinanceRepository(
    private val db: AppDatabase,
    private val dao: FinanceDao,
    private val syncDao: SyncDao,
    private val api: ApiService,
    private val exchangeRateApi: com.example.orthodoxapp.data.network.ExchangeRateApiService
) {
    val allOrganizations: Flow<List<OrganizationEntity>> = dao.getAllOrganizations()

    suspend fun getLatestExchangeRates(base: String) = exchangeRateApi.getLatestRates(base)
    companion object {
        internal fun parseAuthErrorMessage(httpCode: Int, rawErrorBody: String?): String {
            val json = rawErrorBody?.takeIf { it.isNotBlank() }?.let {
                runCatching { com.google.gson.JsonParser.parseString(it).asJsonObject }.getOrNull()
            }
            val code = json?.get("code")?.takeIf { !it.isJsonNull }?.asString?.trim()?.uppercase()
            val serverMessage = json?.get("message")?.takeIf { !it.isJsonNull }?.asString?.trim()?.takeIf { it.isNotBlank() }

            if (httpCode == 401) {
                return serverMessage ?: "Invalid email or password."
            }

            if (httpCode == 403) {
                return when (code) {
                    "PENDING_VERIFICATION" -> serverMessage ?: "Your account is pending Local Church verification."
                    "REJECTED", "REGISTRATION_REJECTED" -> serverMessage ?: "Your registration was rejected by the Local Church."
                    "ACCOUNT_INACTIVE" -> serverMessage ?: "Your account is inactive or pending password setup."
                    else -> com.example.orthodoxapp.util.ErrorHandler.toUserMessage(403, serverMessage)
                }
            }

            return com.example.orthodoxapp.util.ErrorHandler.toUserMessage(httpCode, serverMessage)
        }
    }

    // Auth Methods
    suspend fun login(email: String, passwordRaw: String): Result<AuthResponse> {
        return try {
            val response = api.login(LoginRequest(email.trim().lowercase(), passwordRaw))
            if (response.isSuccessful) {
                val body = response.body()
                if (body == null || body.token.isBlank()) {
                    Result.failure(Exception("Authentication response was missing a valid token."))
                } else {
                    val userEntity = body.user.toUserEntity()
                    SecurityManager.authenticate(userEntity, body.token, body.user.permissions)
                    runCatching { dao.insertUser(userEntity) }
                    Result.success(body)
                }
            } else {
                val rawErr = runCatching { response.errorBody()?.string() }.getOrNull()
                Result.failure(Exception(parseAuthErrorMessage(response.code(), rawErr)))
            }
        } catch (e: Exception) {
            runCatching { com.example.orthodoxapp.util.ErrorHandler.logError(null, "LOGIN_ATTEMPT", e, "login_failed") }
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun createManagedAccount(request: com.example.orthodoxapp.data.network.CreateAccountRequest): Result<com.example.orthodoxapp.data.network.CreateAccountResponse> {
        return try {
            val response = api.createAccount(request)
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    runCatching { dao.insertUser(body.user.toUserEntity()) }
                    Result.success(body)
                } else {
                    Result.failure(Exception("Empty server response."))
                }
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun changePasswordOnServer(currentPassword: String, newPassword: String): Result<Unit> {
        return try {
            val response = api.changePassword(
                com.example.orthodoxapp.data.network.ChangePasswordRequestDto(currentPassword, newPassword)
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun syncUsersFromServer(): Result<List<com.example.orthodoxapp.data.network.UserDto>> {
        return try {
            val response = api.getScopedUsers()
            val body = response.body()
            if (response.isSuccessful && body != null) {
                body.forEach { dto -> runCatching { dao.insertUser(dto.toUserEntity()) } }
                Result.success(body)
            } else {
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code())))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun updateSubordinateUserOnServer(
        userId: Long,
        name: String,
        email: String?,
        phone: String?,
        roleId: Long?
    ): Result<com.example.orthodoxapp.data.network.UserDto> {
        return try {
            val response = api.updateSubordinateUser(
                userId,
                com.example.orthodoxapp.data.network.UpdateSubordinateUserRequestDto(
                    name = name.trim(),
                    email = email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
                    phone = phone?.trim(),
                    roleId = roleId
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                runCatching { dao.insertUser(body.toUserEntity()) }
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun deleteSubordinateUserOnServer(userId: Long): Result<Unit> {
        return try {
            val response = api.deleteSubordinateUser(userId)
            if (response.isSuccessful) {
                syncUsersFromServer()
                Result.success(Unit)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun deleteChurchOnServer(churchId: Long): Result<Unit> {
        return try {
            val response = api.deleteChurch(churchId)
            if (response.isSuccessful) {
                syncOrganizationsFromServer()
                Result.success(Unit)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun deleteDioceseOnServer(dioceseId: Long): Result<Unit> {
        return try {
            val response = api.deleteDiocese(dioceseId)
            if (response.isSuccessful) {
                syncOrganizationsFromServer()
                Result.success(Unit)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun deleteOrganizationOnServer(orgId: Long): Result<Unit> {
        return try {
            val response = api.deleteOrganization(orgId)
            if (response.isSuccessful) {
                syncOrganizationsFromServer()
                Result.success(Unit)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun setUserActiveStatusOnServer(userId: Long, isActive: Boolean): Result<com.example.orthodoxapp.data.network.UserDto> {
        return try {
            val response = api.setUserActiveStatus(
                userId,
                com.example.orthodoxapp.data.network.SetUserStatusRequestDto(isActive)
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                runCatching { dao.insertUser(body.toUserEntity()) }
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun requestPasswordReset(email: String): Result<Unit> {
        return try {
            val response = api.requestPasswordReset(
                com.example.orthodoxapp.data.network.PasswordResetRequestDto(email.trim().lowercase())
            )
            if (response.isSuccessful) Result.success(Unit)
            else Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code())))
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun verifyPasswordResetOtp(email: String, otp: String): Result<String> {
        return try {
            val response = api.verifyPasswordResetOtp(
                com.example.orthodoxapp.data.network.VerifyPasswordResetOtpDto(
                    email = email.trim().lowercase(),
                    otp = otp.trim()
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null && body.resetToken.isNotBlank()) {
                Result.success(body.resetToken)
            } else {
                Result.failure(Exception("Invalid or expired verification code."))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun initiateGatewayPayment(
        request: com.example.orthodoxapp.data.network.GatewayPaymentInitiateRequest
    ): Result<com.example.orthodoxapp.data.network.GatewayPaymentInitiateResponse> =
        initiateGatewayPaymentWithRunner(request) { block -> db.withTransaction { block() } }

    internal suspend fun initiateGatewayPaymentWithRunner(
        request: com.example.orthodoxapp.data.network.GatewayPaymentInitiateRequest,
        runInTx: suspend (suspend () -> Unit) -> Unit
    ): Result<com.example.orthodoxapp.data.network.GatewayPaymentInitiateResponse> {
        val persistedClientTxId = request.clientTransactionId?.takeIf { it.isNotBlank() }
            ?: java.util.UUID.randomUUID().toString()
        val requestWithId = request.copy(clientTransactionId = persistedClientTxId)

        var localPaymentId = 0L
        return try {
            ensureLocalChurchExists(requestWithId.churchId)
            runInTx {
                localPaymentId = dao.insertPayment(
                    Payment(
                        paymentType = requestWithId.paymentType,
                        amount = requestWithId.originalAmount,
                        originalAmount = requestWithId.originalAmount,
                        currencyCode = requestWithId.currencyCode,
                        churchId = requestWithId.churchId,
                        memberId = requestWithId.memberId,
                        paymentMethod = requestWithId.paymentMethod,
                        referenceNumber = requestWithId.referenceNumber,
                        status = "PENDING_SYNC",
                        receiptNumber = "",
                        clientTransactionId = persistedClientTxId,
                        isSynced = false
                    )
                )
                syncDao.addToQueue(SyncQueue(entityType = "PAYMENT", entityId = localPaymentId, action = "INSERT"))
            }

            val response = api.initiateGatewayPayment(requestWithId)
            val body = response.body()
            if (response.isSuccessful && body != null) {
                dao.updatePaymentSyncState(localPaymentId, body.status, body.receiptNumber, isSynced = true)
                syncDao.removeByEntity("PAYMENT", localPaymentId)
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                if (response.code() in 400..499 && response.code() != 408 && response.code() != 429) {
                    dao.updatePaymentSyncState(localPaymentId, "FAILED", "", isSynced = false)
                }
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun getGatewayPaymentStatus(
        receiptNumber: String
    ): Result<com.example.orthodoxapp.data.network.GatewayPaymentStatusResponse> {
        return try {
            val response = api.getGatewayPaymentStatus(receiptNumber)
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun getAuthorizedExchangeRates(): Result<List<com.example.orthodoxapp.data.network.ServerExchangeRateDto>> {
        return try {
            val response = api.getAuthorizedExchangeRates()
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun syncPendingQueue(): SyncBatchResult {
        return SyncManager(syncDao, dao, api).syncPendingQueue()
    }

    suspend fun confirmPasswordReset(email: String, resetToken: String, newPassword: String): Result<Unit> {
        return try {
            val response = api.confirmPasswordReset(
                com.example.orthodoxapp.data.network.ConfirmPasswordResetDto(
                    email = email.trim().lowercase(),
                    resetToken = resetToken.trim(),
                    newPassword = newPassword
                )
            )
            if (response.isSuccessful) Result.success(Unit)
            else Result.failure(Exception("Unable to reset password. Request a new code and try again."))
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    // Flows
    val allDioceses: Flow<List<Diocese>> = dao.getAllDioceses()
    val allChurches: Flow<List<Church>> = dao.getAllChurches()
    val allUsers: Flow<List<User>> = dao.getAllUsers()
    val allTransactions: Flow<List<FinancialTransaction>> = dao.getAllTransactions()
    val allChureGroups: Flow<List<ChureGroup>> = dao.getAllChureGroups()
    val allIncome: Flow<List<Income>> = dao.getAllIncome()
    val allExpenses: Flow<List<Expense>> = dao.getAllExpenses()
    val allAuditLogs: Flow<List<AuditLog>> = dao.getAllAuditLogs()
    val allBudgets: Flow<List<Budget>> = dao.getAllBudgets()
    val allAccounts: Flow<List<Account>> = dao.getAllAccounts()
    val allAssets: Flow<List<ChurchAsset>> = dao.getAllAssets()

    // Scoped Data Access
    fun getIncomeByChurch(churchId: Long) = dao.getIncomeByChurch(churchId)
    fun getIncomeByDiocese(dioceseId: Long) = dao.getIncomeByDiocese(dioceseId)
    fun getIncomeByUserId(userId: Long) = dao.getIncomeByUserId(userId)
    fun getExpensesByChurch(churchId: Long) = dao.getExpensesByChurch(churchId)
    fun getExpensesByDiocese(dioceseId: Long) = dao.getExpensesByDiocese(dioceseId)
    fun getChurchesByDiocese(dioceseId: Long) = dao.getChurchesByDiocese(dioceseId)
    fun getAccountsByChurch(churchId: Long) = dao.getAccountsByChurch(churchId)
    fun getEmployeesByChurch(churchId: Long) = dao.getEmployeesByChurch(churchId)
    fun getAssetsByChurch(churchId: Long) = dao.getAssetsByChurch(churchId)
    fun getSalariesByChurch(churchId: Long) = dao.getSalariesByChurch(churchId)
    fun getUsersByChurch(churchId: Long) = dao.getUsersByChurch(churchId)
    fun getUsersByDiocese(dioceseId: Long) = dao.getUsersByDiocese(dioceseId)
    fun getRemindersByUser(userId: Long) = dao.getRemindersByUser(userId)
    fun getRemindersByChurch(churchId: Long) = dao.getRemindersByChurch(churchId)

    suspend fun insertReminder(reminder: Reminder) = dao.insertReminder(reminder)
    suspend fun updateReminder(reminder: Reminder) = dao.updateReminder(reminder)
    suspend fun deleteReminder(reminder: Reminder) = dao.deleteReminder(reminder)

    suspend fun insertAuditLog(log: AuditLog) {
        dao.insertAuditLog(log)
    }

    private suspend fun repositoryLogAction(userId: Long, action: String, details: String, tableName: String = "", recordId: Long = 0) {
        dao.insertAuditLog(AuditLog(
            userId = userId,
            action = action,
            details = details,
            tableName = tableName,
            recordId = recordId,
            timestamp = System.currentTimeMillis()
        ))
    }

    // Organization Methods
    suspend fun addDiocese(name: String, bishopName: String? = null, location: String? = null, description: String? = null): Long {
        return dao.insertDiocese(Diocese(name = name, bishopName = bishopName, location = location, description = description))
    }

    suspend fun addChurch(name: String, location: String, dioceseId: Long? = 1L): Long {
        return dao.insertChurch(Church(name = name, location = location, dioceseId = dioceseId, status = "ACTIVE"))
    }

    suspend fun addOrganizationWithAdmin(
        type: String,
        name: String,
        location: String,
        parentId: Long?,
        admin: User
    ) {
        db.withTransaction {
            if (type == "Diocese") {
                val dioceseId = dao.insertDiocese(Diocese(name = name, location = location))
                val adminUser = admin.copy(
                    dioceseId = dioceseId,
                    churchId = null,
                    role = "DIOCESE_ADMIN",
                    roleId = 2L
                )
                dao.insertUser(adminUser)
            } else {
                val churchId = dao.insertChurch(Church(name = name, location = location, dioceseId = parentId, status = "ACTIVE"))
                val adminUser = admin.copy(
                    dioceseId = parentId,
                    churchId = churchId,
                    role = "CHURCH_ADMIN",
                    roleId = 3L
                )
                dao.insertUser(adminUser)
            }
        }
    }

    suspend fun addDioceseWithChurchAndAdmin(
        dioceseName: String,
        dioceseLocation: String?,
        churchName: String,
        churchLocation: String?,
        admin: User
    ) {
        db.withTransaction {
            val dioceseId = dao.insertDiocese(Diocese(name = dioceseName, location = dioceseLocation))
            val churchId = dao.insertChurch(
                Church(
                    name = churchName,
                    location = churchLocation,
                    dioceseId = dioceseId,
                    status = "ACTIVE"
                )
            )
            val adminUser = admin.copy(
                dioceseId = dioceseId,
                churchId = churchId,
                role = "CHURCH_ADMIN",
                roleId = 3L
            )
            dao.insertUser(adminUser)
        }
    }


    suspend fun syncOrganizationsFromServer() {
        runCatching {
            val orgResp = api.getOrganizations()
            if (orgResp.isSuccessful) {
                val serverOrgs = orgResp.body().orEmpty().map { it.toEntity() }
                if (serverOrgs.isNotEmpty()) {
                    dao.insertOrganizations(serverOrgs)
                    dao.deleteOrganizationsNotIn(serverOrgs.map { it.id })
                } else {
                    dao.deleteAllOrganizations()
                }
            } else {
                android.util.Log.w("FinanceRepository", "getOrganizations failed: HTTP ${orgResp.code()}")
            }
        }.onFailure { e ->
            android.util.Log.e("FinanceRepository", "syncOrganizationsFromServer organizations failed", e)
        }
        runCatching {
            val dResp = api.getDioceses()
            if (dResp.isSuccessful) {
                val serverDioceses = dResp.body().orEmpty()
                if (serverDioceses.isNotEmpty()) {
                    serverDioceses.forEach { dao.insertDiocese(it) }
                    dao.deleteDiocesesNotIn(serverDioceses.map { it.id })
                } else {
                    dao.deleteAllDioceses()
                }
            } else {
                android.util.Log.w("FinanceRepository", "getDioceses failed: HTTP ${dResp.code()}")
            }
        }.onFailure { e ->
            android.util.Log.e("FinanceRepository", "syncOrganizationsFromServer dioceses failed", e)
        }
        runCatching {
            val iuResp = api.getIntermediateUnits()
            if (iuResp.isSuccessful) {
                val serverUnits = iuResp.body().orEmpty()
                if (serverUnits.isNotEmpty()) {
                    serverUnits.forEach { unit ->
                        if (dao.getDioceseByIdSync(unit.dioceseId) != null) {
                            dao.insertIntermediateUnit(unit)
                        }
                    }
                    dao.deleteIntermediateUnitsNotIn(serverUnits.map { it.id })
                }
            } else {
                android.util.Log.w("FinanceRepository", "getIntermediateUnits failed: HTTP ${iuResp.code()}")
            }
        }.onFailure { e ->
            android.util.Log.e("FinanceRepository", "syncOrganizationsFromServer intermediateUnits failed", e)
        }
        runCatching {
            val cResp = api.getChurches()
            if (cResp.isSuccessful) {
                val serverChurches = cResp.body().orEmpty()
                if (serverChurches.isNotEmpty()) {
                    serverChurches.forEach { church ->
                        val validDioceseId = church.dioceseId?.takeIf { dao.getDioceseByIdSync(it) != null }
                        val validUnitId = church.intermediateUnitId?.takeIf { dao.getIntermediateUnitByIdSync(it) != null }
                        dao.insertChurch(
                            church.copy(
                                dioceseId = validDioceseId,
                                intermediateUnitId = validUnitId
                            )
                        )
                    }
                    dao.deleteChurchesNotIn(serverChurches.map { it.id })
                } else {
                    dao.deleteAllChurches()
                }
            } else {
                android.util.Log.w("FinanceRepository", "getChurches failed: HTTP ${cResp.code()}")
            }
        }.onFailure { e ->
            android.util.Log.e("FinanceRepository", "syncOrganizationsFromServer churches failed", e)
        }
        runCatching {
            val pubResp = api.getPublicChurches()
            if (pubResp.isSuccessful) {
                pubResp.body().orEmpty().forEach { pc ->
                    if (dao.getChurchByIdSync(pc.id) == null) {
                        dao.insertChurch(
                            Church(
                                id = pc.id,
                                name = pc.name,
                                location = pc.location,
                                status = "ACTIVE"
                            )
                        )
                    }
                }
            }
        }.onFailure { e ->
            android.util.Log.e("FinanceRepository", "syncOrganizationsFromServer publicChurches failed", e)
        }
    }

    suspend fun createDioceseOnServer(name: String, bishopName: String? = null, description: String? = null): Result<Diocese> {
        return try {
            val response = api.createDiocese(
                com.example.orthodoxapp.data.network.SaveDioceseRequestDto(
                    name = name.trim(),
                    bishopName = bishopName?.trim()?.takeIf { it.isNotEmpty() },
                    description = description?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                runCatching { dao.insertDiocese(body) }
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { org.json.JSONObject(it).optString("message").takeIf { m -> m.isNotBlank() } }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun updateDioceseOnServer(diocese: Diocese): Result<Diocese> {
        return try {
            val response = api.updateDiocese(
                diocese.id,
                com.example.orthodoxapp.data.network.SaveDioceseRequestDto(
                    name = diocese.name.trim(),
                    bishopName = diocese.bishopName?.trim(),
                    description = diocese.description?.trim()
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                runCatching { dao.insertDiocese(body) }
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { org.json.JSONObject(it).optString("message").takeIf { m -> m.isNotBlank() } }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun createChurchOnServer(name: String, location: String?, dioceseId: Long, intermediateUnitId: Long? = null): Result<Church> {
        return try {
            val response = api.createChurch(
                com.example.orthodoxapp.data.network.SaveChurchRequestDto(
                    name = name.trim(),
                    location = location?.trim()?.takeIf { it.isNotEmpty() },
                    dioceseId = dioceseId,
                    intermediateUnitId = intermediateUnitId
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                runCatching { dao.insertChurch(body) }
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { org.json.JSONObject(it).optString("message").takeIf { m -> m.isNotBlank() } }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun updateChurchOnServer(church: Church): Result<Church> {
        return try {
            val response = api.updateChurch(
                church.id,
                com.example.orthodoxapp.data.network.SaveChurchRequestDto(
                    name = church.name.trim(),
                    location = church.location?.trim(),
                    dioceseId = church.dioceseId ?: 0L,
                    intermediateUnitId = church.intermediateUnitId
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                runCatching { dao.insertChurch(body) }
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { org.json.JSONObject(it).optString("message").takeIf { m -> m.isNotBlank() } }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun createWoredaOnServer(name: String, dioceseId: Long, adminName: String? = null, location: String? = null): Result<OrganizationEntity> {
        return try {
            val parentOrg = runCatching { dao.getOrganizationByLegacyDioceseId(dioceseId) }.getOrNull()
            val response = api.createOrganization(
                com.example.orthodoxapp.data.network.CreateOrganizationRequestDto(
                    name = name.trim(),
                    organizationType = OrganizationTypes.WOREDA,
                    parentOrganizationId = parentOrg?.id,
                    location = location?.trim()?.takeIf { it.isNotEmpty() },
                    leaderName = adminName?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                val entity = body.toEntity()
                runCatching { dao.insertOrganization(entity) }
                Result.success(entity)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { org.json.JSONObject(it).optString("message").takeIf { m -> m.isNotBlank() } }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun createDepartmentOnServer(name: String, churchId: Long, managerName: String? = null, description: String? = null): Result<ChurchDepartment> {
        return try {
            val response = api.createDepartment(
                com.example.orthodoxapp.data.network.SaveDepartmentRequestDto(
                    name = name.trim(),
                    churchId = churchId,
                    managerName = managerName?.trim()?.takeIf { it.isNotEmpty() },
                    description = description?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                runCatching { db.userDao().insertChurchDepartment(body) }
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { org.json.JSONObject(it).optString("message").takeIf { m -> m.isNotBlank() } }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun updateDiocese(diocese: Diocese) = dao.updateDiocese(diocese)
    suspend fun updateChurch(church: Church) = dao.updateChurch(church)
    suspend fun updateChurchStatus(id: Long, status: String) {
        dao.updateChurchStatus(id, status)
    }

    suspend fun registerUser(user: User): Long {
        return dao.insertUser(user)
    }

    suspend fun updateUser(user: User) {
        dao.updateUser(user)
    }

    suspend fun adminResetPasswordOnServer(userId: Long, newPassword: String?): Result<com.example.orthodoxapp.data.network.AdminResetPasswordResponseDto> {
        return try {
            val response = api.adminResetPassword(
                userId,
                com.example.orthodoxapp.data.network.AdminResetPasswordRequestDto(
                    newPassword = newPassword?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { org.json.JSONObject(it).optString("message").takeIf { m -> m.isNotBlank() } }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun updateProfileOnServer(name: String, phone: String?): Result<User> {
        return try {
            val response = api.updateProfile(
                com.example.orthodoxapp.data.network.UpdateProfileRequestDto(
                    name = name.trim(),
                    phone = phone?.trim()
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                val updatedEntity = body.toUserEntity()
                runCatching { dao.insertUser(updatedEntity) }
                Result.success(updatedEntity)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun getServerApprovedTotals(currency: String = "ETB"): Result<com.example.orthodoxapp.data.network.ApprovedTotalsResponseDto> {
        return try {
            val response = api.getApprovedTotals(currency)
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(body)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun getUserByEmail(email: String): User? {
        return dao.getUserByEmail(email)
    }

    suspend fun checkInactiveMembers() {
        val sixMonthsInMillis = 180L * 24 * 60 * 60 * 1000
        val sixMonthsAgo = System.currentTimeMillis() - sixMonthsInMillis
        dao.deactivateInactiveMembers(sixMonthsAgo)
    }

    private suspend fun ensureLocalChurchExists(churchId: Long) {
        if (com.example.orthodoxapp.security.SecurityManager.getAuthenticatedUser() == null) {
            throw SecurityException("Authenticated user session required.")
        }
        if (dao.getChurchByIdSync(churchId) == null) {
            syncOrganizationsFromServer()
        }
        if (dao.getChurchByIdSync(churchId) == null) {
            throw IllegalStateException("Assigned church (ID=$churchId) is not synced from server. Please refresh and try again.")
        }
    }

    private suspend fun ensureLocalParentsExist(churchId: Long, accountId: Long, userId: Long): Long {
        val currentUser = com.example.orthodoxapp.security.SecurityManager.getAuthenticatedUser()
            ?: throw SecurityException("Authenticated user session required.")
        ensureLocalChurchExists(churchId)
        if (dao.getUserByIdSync(userId) == null) {
            if (currentUser.id == userId) {
                dao.insertUser(currentUser)
            } else {
                throw SecurityException("Authenticated user mismatch for local transaction.")
            }
        }
        val existingAccounts = dao.getAccountsByChurch(churchId).first()
        val matchingAccount = existingAccounts.find { it.id == accountId } ?: existingAccounts.firstOrNull()
        return matchingAccount?.id ?: accountId
    }

    suspend fun addIncome(
        amount: java.math.BigDecimal,
        source: String,
        accountId: Long,
        churchId: Long,
        category: String? = "Other",
        @Suppress("UNUSED_PARAMETER") status: String = "LOCAL_DRAFT",
        userId: Long,
        description: String? = null,
        paymentMethod: String? = "Cash",
        referenceNumber: String? = null,
        originalAmount: java.math.BigDecimal? = null,
        originalCurrency: String? = "ETB",
        departmentId: Long? = null
    ) {
        // 1. Verify authoritative parents before atomic local insert + durable sync queue entry
        val validAccountId = ensureLocalParentsExist(churchId, accountId, userId)
        var insertedId = 0L
        db.withTransaction {
            val id = dao.insertIncome(
                Income(
                    amount = amount,
                    date = System.currentTimeMillis(),
                    source = source,
                    accountId = validAccountId,
                    churchId = churchId,
                    departmentId = departmentId,
                    category = category ?: "Other",
                    status = "LOCAL_DRAFT",
                    createdBy = userId,
                    description = description,
                    paymentMethod = paymentMethod,
                    referenceNumber = referenceNumber,
                    originalAmount = originalAmount,
                    originalCurrency = originalCurrency
                )
            )
            insertedId = id
            syncDao.addToQueue(SyncQueue(entityType = "INCOME", entityId = id, action = "INSERT"))
            repositoryLogAction(userId, "RECORD_INCOME_DRAFT", "Local income draft of $amount ETB queued: ${description ?: source}", "income", id)
        }

        // 2. Attempt immediate server submission & reconciliation; if offline, durable queue remains for SyncWorker
        runCatching {
            SyncManager(syncDao, dao, api).syncPendingQueue()
        }

        // Notification to Church Admin
        val admin = dao.getChurchAdminSync(churchId)
        if (admin != null && admin.id != userId) {
            val contributor = dao.getUserByIdSync(userId)
            val church = dao.getChurchByIdSync(churchId)
            val contributorName = contributor?.name ?: "Unknown Member"
            val churchName = church?.name ?: "Church"

            dao.insertNotification(
                Notification(
                    userId = admin.id,
                    title = "New Contribution Submitted",
                    message = "Ref: ${referenceNumber ?: "N/A"} - $contributorName ($churchName) contributed $amount ETB.",
                    type = "Approval",
                    entityId = insertedId
                )
            )
        }
    }

    suspend fun addExpense(
        amount: java.math.BigDecimal,
        recipient: String,
        accountId: Long,
        churchId: Long,
        category: String,
        @Suppress("UNUSED_PARAMETER") status: String = "LOCAL_DRAFT",
        userId: Long,
        description: String? = null,
        paymentMethod: String? = "Cash",
        referenceNumber: String? = null,
        departmentId: Long? = null
    ) {
        // 1. Verify authoritative parents before atomic local insert + durable sync queue entry
        val validAccountId = ensureLocalParentsExist(churchId, accountId, userId)
        db.withTransaction {
            val id = dao.insertExpense(
                Expense(
                    amount = amount,
                    date = System.currentTimeMillis(),
                    recipient = recipient,
                    accountId = validAccountId,
                    churchId = churchId,
                    departmentId = departmentId,
                    category = category,
                    status = "LOCAL_DRAFT",
                    requestedBy = userId,
                    description = description,
                    paymentMethod = paymentMethod,
                    referenceNumber = referenceNumber
                )
            )
            syncDao.addToQueue(SyncQueue(entityType = "EXPENSE", entityId = id, action = "INSERT"))
            repositoryLogAction(userId, "RECORD_EXPENSE_DRAFT", "Local expense draft of $amount ETB queued: ${description ?: recipient}", "expenses", id)
        }

        // 2. Attempt immediate server submission & reconciliation; if offline, durable queue remains for SyncWorker
        runCatching {
            SyncManager(syncDao, dao, api).syncPendingQueue()
        }
    }

    /**
     * Reconciles local Room cache with server-authoritative income and expense records.
     */
    suspend fun reconcileFromServer(): Result<Unit> {
        return try {
            val incomeResp = api.getIncome()
            val expenseResp = api.getExpenses()
            if (incomeResp.isSuccessful && expenseResp.isSuccessful) {
                db.withTransaction {
                    incomeResp.body()?.forEach { serverIncome ->
                        dao.insertIncome(serverIncome)
                    }
                    expenseResp.body()?.forEach { serverExpense ->
                        dao.insertExpense(serverExpense)
                    }
                }
                Result.success(Unit)
            } else {
                val code = if (!incomeResp.isSuccessful) incomeResp.code() else expenseResp.code()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(code)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    private suspend fun executeWorkflowAction(
        userId: Long,
        auditAction: String,
        auditDetails: String,
        onLocalSuccess: suspend () -> Unit,
        apiCall: suspend () -> retrofit2.Response<*>
    ): Result<Unit> {
        return try {
            val response = apiCall()
            if (response.isSuccessful) {
                onLocalSuccess()
                repositoryLogAction(userId, auditAction, auditDetails)
                Result.success(Unit)
            } else {
                val serverMessage = runCatching {
                    response.errorBody()?.string()?.let { bodyStr ->
                        org.json.JSONObject(bodyStr).optString("message").takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(response.code(), serverMessage)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun verifyIncome(id: Long, userId: Long): Result<Unit> = executeWorkflowAction(
        userId = userId,
        auditAction = "VERIFY_INCOME",
        auditDetails = "Income record $id verified via server",
        onLocalSuccess = { dao.updateIncomeStatus(id, "VERIFIED") },
        apiCall = { api.verifyIncome(id) }
    )

    suspend fun verifyExpense(id: Long, userId: Long): Result<Unit> = executeWorkflowAction(
        userId = userId,
        auditAction = "VERIFY_EXPENSE",
        auditDetails = "Expense record $id verified via server",
        onLocalSuccess = { dao.patchExpenseStatus(id, "VERIFIED") },
        apiCall = { api.verifyExpense(id) }
    )

    suspend fun verifyContribution(id: Long, userId: Long): Result<Unit> = executeWorkflowAction(
        userId = userId,
        auditAction = "VERIFY_CONTRIBUTION",
        auditDetails = "Member contribution $id verified via server",
        onLocalSuccess = {},
        apiCall = { api.verifyContribution(id) }
    )

    suspend fun approveContribution(id: Long, userId: Long): Result<Unit> = executeWorkflowAction(
        userId = userId,
        auditAction = "APPROVE_CONTRIBUTION",
        auditDetails = "Member contribution $id approved via server",
        onLocalSuccess = {},
        apiCall = { api.approveContribution(id) }
    )

    suspend fun rejectContribution(id: Long, userId: Long, reason: String = "Rejected by reviewer"): Result<Unit> = executeWorkflowAction(
        userId = userId,
        auditAction = "REJECT_CONTRIBUTION",
        auditDetails = "Member contribution $id rejected via server: $reason",
        onLocalSuccess = {},
        apiCall = {
            api.rejectContribution(
                id,
                com.example.orthodoxapp.data.network.RejectTransactionRequestDto(reason.ifBlank { "Rejected by reviewer" })
            )
        }
    )

    suspend fun approveIncome(id: Long, userId: Long): Result<Unit> = executeWorkflowAction(
        userId = userId,
        auditAction = "APPROVE_INCOME",
        auditDetails = "Income record $id approved via server",
        onLocalSuccess = { dao.updateIncomeStatus(id, "APPROVED") },
        apiCall = { api.approveIncome(id) }
    )

    suspend fun rejectIncome(id: Long, userId: Long, reason: String = "Rejected by reviewer"): Result<Unit> = executeWorkflowAction(
        userId = userId,
        auditAction = "REJECT_INCOME",
        auditDetails = "Income record $id rejected via server: $reason",
        onLocalSuccess = { dao.updateIncomeStatus(id, "REJECTED") },
        apiCall = {
            api.rejectIncome(
                id,
                com.example.orthodoxapp.data.network.RejectTransactionRequestDto(reason.ifBlank { "Rejected by reviewer" })
            )
        }
    )

    suspend fun pushNotificationToChurch(churchId: Long, title: String, message: String, type: String) {
        val members = dao.getUsersByChurch(churchId).first()
        for (member in members) {
            dao.insertNotification(Notification(
                userId = member.id,
                title = title,
                message = message,
                type = type
            ))
        }
    }

    suspend fun approveExpense(id: Long, userId: Long): Result<Unit> = executeWorkflowAction(
        userId = userId,
        auditAction = "APPROVE_EXPENSE",
        auditDetails = "Expense record $id approved via server",
        onLocalSuccess = { dao.patchExpenseStatus(id, "APPROVED") },
        apiCall = { api.approveExpense(id) }
    )

    suspend fun rejectExpense(id: Long, userId: Long, reason: String = "Rejected by reviewer"): Result<Unit> = executeWorkflowAction(
        userId = userId,
        auditAction = "REJECT_EXPENSE",
        auditDetails = "Expense record $id rejected via server: $reason",
        onLocalSuccess = { dao.patchExpenseStatus(id, "REJECTED") },
        apiCall = {
            api.rejectExpense(
                id,
                com.example.orthodoxapp.data.network.RejectTransactionRequestDto(reason.ifBlank { "Rejected by reviewer" })
            )
        }
    )

    suspend fun approveChurch(id: Long, userId: Long) {
        dao.updateChurchStatus(id, "ACTIVE")
        repositoryLogAction(userId, "APPROVE_CHURCH", "Church $id approved")
    }

    suspend fun rejectChurch(id: Long, userId: Long) {
        dao.updateChurchStatus(id, "REJECTED")
        repositoryLogAction(userId, "REJECT_CHURCH", "Church $id rejected")
    }

    val allNotifications: Flow<List<Notification>> = dao.getAllNotifications()
    fun getNotificationsByUser(userId: Long) = dao.getNotificationsByUserId(userId)

    suspend fun addNotification(userId: Long, title: String, message: String, type: String = "INFO") {
        dao.insertNotification(Notification(userId = userId, title = title, message = message, type = type))
    }

    suspend fun markNotificationRead(id: Long) = dao.markNotificationAsRead(id)


    // --- REAL-WORLD ENTERPRISE METHODS ---

    suspend fun addEmployee(fullName: String, role: String, churchId: Long, salary: Double, phone: String? = null) {
        dao.insertEmployee(Employee(fullName = fullName, role = role, churchId = churchId, salary = salary, phone = phone))
        repositoryLogAction(1L, "REGISTER_PERSONNEL", "Personnel $fullName ($role) registered", "employees")
    }

    suspend fun processSalary(employeeId: Long, amount: Double, month: Int, year: Int, userId: Long) {
        val id = dao.insertSalary(Salary(employeeId = employeeId, amount = amount, month = month, year = year, status = "PENDING"))
        repositoryLogAction(userId, "INIT_PAYROLL", "Salary for month $month processed", "salaries", id)
    }

    suspend fun addChurchAsset(name: String, type: String, value: Double, churchId: Long, description: String? = null) {
        dao.insertAsset(ChurchAsset(name = name, type = type, value = value, churchId = churchId, description = description))
        repositoryLogAction(1L, "REGISTER_ASSET", "Asset $name ($type) registered", "church_assets")
    }

    fun getCertificatesByUser(userId: Long): Flow<List<Certificate>> = dao.getCertificatesByUserId(userId)

    suspend fun addCertificate(userId: Long, churchId: Long, title: String, awardType: String, description: String? = null, issuerId: Long) {
        val certSerial = "CERT-${System.currentTimeMillis().toString().takeLast(6)}-${userId}"
        dao.insertCertificate(Certificate(
            userId = userId,
            churchId = churchId,
            title = title,
            awardType = awardType,
            description = description,
            issuedBy = issuerId,
            certificateId = certSerial
        ))
        
        // Notify the user
        dao.insertNotification(Notification(
            userId = userId,
            title = "New Award Received!",
            message = "Congratulations! You have been awarded a '$title' certificate for your $awardType.",
            type = "Award",
            entityId = null
        ))
        
        repositoryLogAction(issuerId, "ISSUE_CERTIFICATE", "Certificate $certSerial issued to user $userId", "certificates")
    }

    suspend fun submitForApproval(entityType: String, entityId: Long, reviewerId: Long, comments: String? = null) {
        dao.insertApproval(FinancialApproval(entityType = entityType, entityId = entityId, reviewerId = reviewerId, comments = comments, stage = 1, status = "PENDING"))
    }

    suspend fun getPublicChurches(): Result<List<com.example.orthodoxapp.data.network.PublicChurchDto>> {
        return try {
            val resp = api.getPublicChurches()
            if (resp.isSuccessful) Result.success(resp.body().orEmpty())
            else Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(resp.code())))
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun registerMemberOnServer(request: com.example.orthodoxapp.data.network.MemberRegisterRequestDto): Result<com.example.orthodoxapp.data.network.MemberRegisterResponseDto> {
        return try {
            val resp = api.registerMember(request)
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                Result.success(body)
            } else {
                val msg = runCatching {
                    resp.errorBody()?.string()?.let { org.json.JSONObject(it).optString("message").takeIf { m -> m.isNotBlank() } }
                }.getOrNull()
                Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(resp.code(), msg)))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun getPendingMembersFromServer(): Result<List<com.example.orthodoxapp.data.network.UserDto>> {
        return try {
            val resp = api.getPendingMembers()
            if (resp.isSuccessful) Result.success(resp.body().orEmpty())
            else Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(resp.code())))
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun getMyContributionsFromServer(): Result<List<com.example.orthodoxapp.data.network.MemberContributionDto>> {
        return try {
            val resp = api.getContributions(page = 1, pageSize = 50)
            if (resp.isSuccessful) Result.success(resp.body().orEmpty())
            else Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(resp.code())))
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun approveMemberOnServer(userId: Long): Result<Unit> {
        return try {
            val resp = api.approveMember(userId)
            if (resp.isSuccessful) Result.success(Unit)
            else Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(resp.code())))
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun rejectMemberOnServer(userId: Long, reason: String): Result<Unit> {
        return try {
            val resp = api.rejectMember(userId, com.example.orthodoxapp.data.network.RejectMemberRequestDto(reason.trim()))
            if (resp.isSuccessful) Result.success(Unit)
            else Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(resp.code())))
        } catch (e: Exception) {
            Result.failure(Exception(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)))
        }
    }

    suspend fun seedDatabase() {
        // Authoritative dioceses, churches, and users are synced from EOC-Finance-API.
    }
}
