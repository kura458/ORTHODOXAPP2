package com.example.orthodoxapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.orthodoxapp.data.model.*
import com.example.orthodoxapp.data.repository.FinanceRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.example.orthodoxapp.security.SignalRManager
import com.example.orthodoxapp.security.SecurityManager
import kotlinx.coroutines.ExperimentalCoroutinesApi

@OptIn(ExperimentalCoroutinesApi::class)
sealed class LoginState {
    object Idle : LoginState()
    object Loading : LoginState()
    data class Success(val role: String) : LoginState()
    data class Error(val message: String) : LoginState()
}

sealed class ActionState {
    object Idle : ActionState()
    object Loading : ActionState()
    object Success : ActionState()
    data class Error(val message: String) : ActionState()
}

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("SpellCheckingInspection")
class FinancialViewModel(
    private val repository: FinanceRepository,
    private val onAuthenticated: () -> Unit = {}
) : ViewModel() {

    private val _actionState = MutableStateFlow<ActionState>(ActionState.Idle)
    val actionState: StateFlow<ActionState> = _actionState

    fun resetActionState() { _actionState.value = ActionState.Idle }

    val currentUser = MutableStateFlow<User?>(null)
    private val _loginState = MutableStateFlow<LoginState>(LoginState.Idle)
    val loginState: StateFlow<LoginState> = _loginState
    val currentRole = MutableStateFlow(UserRole.MEMBER)
    val isDarkMode = MutableStateFlow(false)
    val currentLanguage = MutableStateFlow(
        com.example.orthodoxapp.util.Language.entries.find {
            it.code.equals(SecurityManager.getLanguageCode(), ignoreCase = true)
        } ?: com.example.orthodoxapp.util.Language.ENGLISH
    )
    
    sealed class ExchangeRateStatus {
        object Loading : ExchangeRateStatus()
        data class Ready(val source: String, val lastUpdatedUtc: String) : ExchangeRateStatus()
        data class Unavailable(val message: String) : ExchangeRateStatus()
    }

    // Never seed hardcoded foreign currency rates; only base ETB (1.0) is known without server rates.
    private val _exchangeRates = MutableStateFlow<Map<String, Double>>(mapOf("ETB" to 1.0))
    val exchangeRates: StateFlow<Map<String, Double>> = _exchangeRates

    private val _exchangeRateStatus = MutableStateFlow<ExchangeRateStatus>(ExchangeRateStatus.Loading)
    val exchangeRateStatus: StateFlow<ExchangeRateStatus> = _exchangeRateStatus

    fun fetchExchangeRates() {
        viewModelScope.launch {
            _exchangeRateStatus.value = ExchangeRateStatus.Loading
            val result = repository.getAuthorizedExchangeRates()
            if (result.isSuccess) {
                val allRates = result.getOrThrow()
                val freshRates = allRates.filter { !it.isStale && it.rateToEtb > 0.0 }
                val updatedMap = mutableMapOf("ETB" to 1.0)
                freshRates.forEach { updatedMap[it.currencyCode.uppercase()] = it.rateToEtb }
                _exchangeRates.value = updatedMap

                val latest = freshRates.firstOrNull()
                _exchangeRateStatus.value = if (latest != null) {
                    ExchangeRateStatus.Ready(latest.source, latest.lastUpdatedUtc)
                } else {
                    ExchangeRateStatus.Unavailable("No fresh server-authorized foreign exchange rates available.")
                }
            } else {
                _exchangeRates.value = mapOf("ETB" to 1.0)
                _exchangeRateStatus.value = ExchangeRateStatus.Unavailable(
                    result.exceptionOrNull()?.message ?: "Unable to fetch authorized exchange rates."
                )
            }
        }
    }
    
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    sealed class GatewayPaymentState {
        object Idle : GatewayPaymentState()
        object Initiating : GatewayPaymentState()
        data class PendingConfirmation(
            val receiptNumber: String,
            val checkoutUrl: String,
            val provider: String,
            val amountEtb: java.math.BigDecimal
        ) : GatewayPaymentState()
        data class Verified(val receiptNumber: String) : GatewayPaymentState()
        data class Failed(val message: String) : GatewayPaymentState()
    }

    private val _gatewayPaymentState = MutableStateFlow<GatewayPaymentState>(GatewayPaymentState.Idle)
    val gatewayPaymentState: StateFlow<GatewayPaymentState> = _gatewayPaymentState

    fun simulateLocalPayment(
        paymentType: String,
        amount: java.math.BigDecimal,
        churchId: Long,
        paymentMethod: String,
        referenceNumber: String
    ) {
        if (_gatewayPaymentState.value is GatewayPaymentState.Initiating) return
        viewModelScope.launch {
            _gatewayPaymentState.value = GatewayPaymentState.Initiating
            try {
                val actorId = currentUser.value?.id
                if (actorId == null) {
                    _gatewayPaymentState.value = GatewayPaymentState.Failed("Authenticated session required to record payment.")
                    return@launch
                }
                val targetAccountId = repository.getAccountsByChurch(churchId).first().firstOrNull()?.id ?: 1L
                repository.addIncome(
                    amount = amount,
                    source = "$paymentMethod ($paymentType)",
                    accountId = targetAccountId,
                    churchId = churchId,
                    category = paymentType,
                    status = "LOCAL_DRAFT",
                    userId = actorId,
                    description = "$paymentType contribution via $paymentMethod (Ref: $referenceNumber)",
                    paymentMethod = paymentMethod,
                    referenceNumber = referenceNumber
                )
                _gatewayPaymentState.value = GatewayPaymentState.Verified(referenceNumber)
            } catch (e: Exception) {
                com.example.orthodoxapp.util.ErrorHandler.logError(currentUser.value?.id, "SIMULATE_LOCAL_PAYMENT", e, "churchId=$churchId")
                _gatewayPaymentState.value = GatewayPaymentState.Failed(
                    com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e)
                )
            }
        }
    }

    fun initiateGatewayPayment(
        paymentType: String,
        originalAmount: java.math.BigDecimal,
        currencyCode: String,
        churchId: Long,
        paymentMethod: String,
        referenceNumber: String?
    ) {
        if (_gatewayPaymentState.value is GatewayPaymentState.Initiating) return
        viewModelScope.launch {
            _gatewayPaymentState.value = GatewayPaymentState.Initiating
            val result = repository.initiateGatewayPayment(
                com.example.orthodoxapp.data.network.GatewayPaymentInitiateRequest(
                    paymentType = paymentType,
                    originalAmount = originalAmount,
                    currencyCode = currencyCode,
                    churchId = churchId,
                    memberId = if (currentRole.value == UserRole.MEMBER) currentUser.value?.id else null,
                    paymentMethod = paymentMethod,
                    referenceNumber = referenceNumber
                )
            )
            if (result.isSuccess) {
                val init = result.getOrThrow()
                _gatewayPaymentState.value = GatewayPaymentState.PendingConfirmation(
                    receiptNumber = init.receiptNumber,
                    checkoutUrl = init.checkoutUrl,
                    provider = init.provider,
                    amountEtb = init.amountEtb
                )
            } else {
                _gatewayPaymentState.value = GatewayPaymentState.Failed(
                    result.exceptionOrNull()?.message ?: "Could not initiate payment with backend."
                )
            }
        }
    }

    fun refreshGatewayPaymentStatus(receiptNumber: String) {
        viewModelScope.launch {
            val current = _gatewayPaymentState.value
            val result = repository.getGatewayPaymentStatus(receiptNumber)
            if (result.isSuccess) {
                val status = result.getOrThrow()
                when (status.status.uppercase()) {
                    "COMPLETED", "SYNCED", "APPROVED" -> {
                        _gatewayPaymentState.value = GatewayPaymentState.Verified(status.receiptNumber)
                    }
                    "FAILED", "CANCELLED", "REVERSED" -> {
                        _gatewayPaymentState.value = GatewayPaymentState.Failed(
                            "Payment ${status.status.lowercase()}. No funds were recorded in the ledger."
                        )
                    }
                    else -> {
                        if (current !is GatewayPaymentState.PendingConfirmation) {
                            _gatewayPaymentState.value = GatewayPaymentState.PendingConfirmation(
                                receiptNumber = status.receiptNumber,
                                checkoutUrl = "",
                                provider = status.paymentMethod,
                                amountEtb = status.amountEtb
                            )
                        }
                    }
                }
            } else {
                _gatewayPaymentState.value = GatewayPaymentState.Failed(
                    result.exceptionOrNull()?.message ?: "Failed to verify payment status."
                )
            }
        }
    }

    fun resetGatewayPaymentState() {
        _gatewayPaymentState.value = GatewayPaymentState.Idle
    }

    sealed class RefreshState {
        object Idle : RefreshState()
        object Loading : RefreshState()
        data class Success(val syncedCount: Int, val message: String) : RefreshState()
        data class Error(val message: String, val isOffline: Boolean) : RefreshState()
    }

    private val _refreshState = MutableStateFlow<RefreshState>(RefreshState.Idle)
    val refreshState: StateFlow<RefreshState> = _refreshState

    fun refreshData() {
        viewModelScope.launch {
            _isRefreshing.value = true
            _refreshState.value = RefreshState.Loading
            try {
                val syncResult = repository.syncPendingQueue()
                val reconcileResult = repository.reconcileFromServer()
                repository.getMyContributionsFromServer().onSuccess { _memberContributions.value = it }
                fetchExchangeRates()
                runCatching { repository.checkInactiveMembers() }

                if (reconcileResult.isSuccess && syncResult.transientFailureCount == 0 && syncResult.permanentFailureCount == 0) {
                    _refreshState.value = RefreshState.Success(
                        syncedCount = syncResult.syncedCount,
                        message = if (syncResult.syncedCount > 0)
                            "Synced ${syncResult.syncedCount} item(s) and refreshed from server."
                        else
                            "Data refreshed from server."
                    )
                } else {
                    val errMsg = reconcileResult.exceptionOrNull()?.message
                        ?: syncResult.summaryMessage()
                    _refreshState.value = RefreshState.Error(
                        message = errMsg,
                        isOffline = syncResult.transientFailureCount > 0 || reconcileResult.isFailure
                    )
                }
            } catch (e: Exception) {
                _refreshState.value = RefreshState.Error(
                    message = com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e),
                    isOffline = e is java.io.IOException
                )
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun toggleDarkMode(enabled: Boolean) {
        isDarkMode.value = enabled
    }

    fun toggleLanguage() {
        val next = if (currentLanguage.value == com.example.orthodoxapp.util.Language.ENGLISH)
            com.example.orthodoxapp.util.Language.AMHARIC
        else
            com.example.orthodoxapp.util.Language.ENGLISH
        setLanguage(next)
    }

    fun setLanguage(language: com.example.orthodoxapp.util.Language) {
        currentLanguage.value = language
        SecurityManager.saveLanguageCode(language.code)
    }

    // Server-issued single-use reset token returned after backend OTP verification
    private var _serverResetToken: String? = null

    fun requestPasswordReset(email: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            _serverResetToken = null
            _actionState.value = ActionState.Loading
            val result = repository.requestPasswordReset(email)
            if (result.isSuccess) {
                _actionState.value = ActionState.Idle
                onComplete(true)
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to request password reset."
                )
                onComplete(false)
            }
        }
    }

    fun verifyPasswordResetOtp(email: String, inputOtp: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.verifyPasswordResetOtp(email, inputOtp)
            if (result.isSuccess) {
                _serverResetToken = result.getOrThrow()
                _actionState.value = ActionState.Idle
                onComplete(true)
            } else {
                _serverResetToken = null
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Invalid or expired OTP code."
                )
                onComplete(false)
            }
        }
    }
        
    val groups: StateFlow<List<ChureGroup>> = repository.allChureGroups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accounts: StateFlow<List<Account>> = repository.allAccounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        
    val transactions: StateFlow<List<FinancialTransaction>> = repository.allTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AuditLog>> = repository.allAuditLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBudgets: StateFlow<List<Budget>> = repository.allBudgets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val employees: StateFlow<List<Employee>> = combine(currentUser, currentRole) { user, role ->
        user?.churchId?.let { repository.getEmployeesByChurch(it) } ?: flowOf(emptyList())
    }.flatMapLatest { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val salaries: StateFlow<List<Salary>> = combine(currentUser, currentRole) { user, role ->
        user?.churchId?.let { repository.getSalariesByChurch(it) } ?: flowOf(emptyList())
    }.flatMapLatest { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val assets: StateFlow<List<ChurchAsset>> = combine(currentUser, currentRole) { user, role ->
        when {
            role != UserRole.MEMBER && user != null && com.example.orthodoxapp.security.SecurityManager.isPatriarchateScope(user) -> repository.allAssets
            else -> user?.churchId?.let { repository.getAssetsByChurch(it) } ?: flowOf(emptyList())
        }
    }.flatMapLatest { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<Notification>> = currentUser.flatMapLatest { user ->
        user?.id?.let { repository.getNotificationsByUser(it) } ?: flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reminders: StateFlow<List<Reminder>> = currentUser.flatMapLatest { user ->
        user?.id?.let { repository.getRemindersByUser(it) } ?: flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addReminder(title: String, description: String, dueDate: Long) {
        viewModelScope.launch {
            val user = currentUser.value ?: return@launch
            val churchId = user.churchId ?: 1L
            val reminder = Reminder(
                userId = user.id,
                churchId = churchId,
                title = title,
                description = description,
                dueDate = dueDate,
                isCompleted = false
            )
            repository.insertReminder(reminder)
        }
    }

    fun toggleReminderCompleted(reminder: Reminder) {
        viewModelScope.launch {
            repository.updateReminder(reminder.copy(isCompleted = !reminder.isCompleted))
        }
    }

    fun deleteReminder(reminder: Reminder) {
        viewModelScope.launch {
            repository.deleteReminder(reminder)
        }
    }

    val certificates: StateFlow<List<Certificate>> = currentUser.flatMapLatest { user ->
        user?.id?.let { repository.getCertificatesByUser(it) } ?: flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun issueCertificate(userId: Long, title: String, awardType: String, description: String? = null) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            try {
                val churchId = currentUser.value?.churchId
                    ?: throw IllegalStateException("Assigned churchId is required to issue a certificate.")
                val issuerId = currentUser.value?.id
                    ?: throw IllegalStateException("Authenticated user ID is required to issue a certificate.")
                repository.addCertificate(userId, churchId, title, awardType, description, issuerId)
                _actionState.value = ActionState.Success
            } catch (e: Exception) {
                _actionState.value = ActionState.Error(e.message ?: "Failed to issue certificate")
            }
        }
    }

    fun addAsset(name: String, type: String, value: Double, churchId: Long, description: String? = null) {
        viewModelScope.launch {
            if (name.isBlank() || type.isBlank() || value <= 0.0) {
                _actionState.value = ActionState.Error("Asset name, type, and a positive valuation are required.")
                return@launch
            }
            _actionState.value = ActionState.Loading
            try {
                repository.addChurchAsset(name.trim(), type.trim(), value, churchId, description?.trim())
                logAudit("ADD_ASSET", "Asset: ${name.trim()} (${type.trim()}) Value=$value ChurchId=$churchId", "church_assets", churchId)
                _actionState.value = ActionState.Success
            } catch (e: Exception) {
                _actionState.value = ActionState.Error(e.message ?: "Failed to register asset")
            }
        }
    }

    init {
        seedInitialData()
        restoreSession()
        fetchExchangeRates()
    }

    private fun restoreSession() {
        if (!SecurityManager.isTokenValid()) {
            currentUser.value = null
            currentRole.value = UserRole.MEMBER
            return
        }
        val restoredUser = SecurityManager.getAuthenticatedUser()
        if (restoredUser != null) {
            currentUser.value = restoredUser
            currentRole.value = restoredUser.roleId?.let { SecurityManager.getRoleFromId(it) }
                ?: UserRole.fromString(restoredUser.role)
        } else {
            SecurityManager.getCurrentRole()?.let { currentRole.value = it }
        }
        onAuthenticated()
        val userId = restoredUser?.id ?: SecurityManager.getStoredUserId()
        if (userId != -1L) {
            viewModelScope.launch {
                try {
                    repository.syncOrganizationsFromServer()
                    repository.allUsers.first().find { it.id == userId }?.let { dbUser ->
                        if (currentUser.value == null) currentUser.value = dbUser
                    }
                    repository.checkInactiveMembers()
                } catch (_: Exception) {}
            }
        }
    }

    fun login(email: String, passwordRaw: String) {
        viewModelScope.launch {
            val normalizedEmail = email.trim().lowercase()
            val trimmedPassword = passwordRaw.trim()

            if (normalizedEmail.isBlank() || trimmedPassword.isBlank()) {
                _loginState.value = LoginState.Error("Email and password are required.")
                return@launch
            }

            _loginState.value = LoginState.Loading
            try {
                val result = repository.login(normalizedEmail, trimmedPassword)
                if (result.isSuccess) {
                    val auth = result.getOrThrow()
                    if (auth.token.isBlank()) {
                        _loginState.value = LoginState.Error("Authentication failed: invalid server token.")
                        return@launch
                    }
                    loginWithSession(auth.user.toUserEntity(), auth.token, auth.user.permissions)
                } else {
                    val message = result.exceptionOrNull()?.message ?: "Invalid email or password."
                    _loginState.value = LoginState.Error(message)
                }
            } catch (e: Exception) {
                _loginState.value = LoginState.Error(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e))
            }
        }
    }

    fun register(
        name: String, email: String, passwordRaw: String, roleName: String,
        churchId: Long? = null, customChurchName: String? = null
    ) {
        viewModelScope.launch {
            _loginState.value = LoginState.Loading
            // Prevent public registration of privileged admin roles
            val prohibitedRoles = setOf("SYNOD_ADMIN", "DIOCESE_ADMIN", "CHURCH_ADMIN")
            if (roleName.uppercase() in prohibitedRoles) {
                _loginState.value = LoginState.Error("Public registration for admin roles is not allowed")
                return@launch
            }
            val user = User(
                name = name,
                email = email.trim().lowercase(),
                passwordHash = "",
                churchId = churchId,
                customChurchName = customChurchName,
                role = roleName.uppercase(),
                roleId = com.example.orthodoxapp.utils.Constants.ROLE_MEMBER
            )
            
            try {
                repository.registerUser(user)
                _loginState.value = LoginState.Success(user.role ?: "MEMBER")
            } catch (e: Exception) {
                _loginState.value = LoginState.Error("Registration failed: ${e.message}")
            }
        }
    }

    private val _adminResetResult = MutableStateFlow<com.example.orthodoxapp.data.network.AdminResetPasswordResponseDto?>(null)
    val adminResetResult: StateFlow<com.example.orthodoxapp.data.network.AdminResetPasswordResponseDto?> = _adminResetResult

    fun clearAdminResetResult() {
        _adminResetResult.value = null
    }

    fun adminResetPassword(userId: Long, newPassword: String?) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.adminResetPasswordOnServer(userId, newPassword)
            if (result.isSuccess) {
                _adminResetResult.value = result.getOrThrow()
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to reset password."
                )
            }
        }
    }

    fun changePassword(currentPassword: String, newPassword: String) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.changePasswordOnServer(currentPassword, newPassword)
            if (result.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to change password."
                )
            }
        }
    }

    fun loadScopedUsers() {
        viewModelScope.launch {
            repository.syncUsersFromServer()
        }
    }

    fun updateSubordinateUser(userId: Long, name: String, email: String?, phone: String?, roleId: Long?) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.updateSubordinateUserOnServer(userId, name, email, phone, roleId)
            if (result.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to update user."
                )
            }
        }
    }

    fun deleteSubordinateUser(userId: Long) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.deleteSubordinateUserOnServer(userId)
            if (result.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to delete user."
                )
            }
        }
    }

    fun deleteChurch(churchId: Long) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.deleteChurchOnServer(churchId)
            if (result.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to delete church."
                )
            }
        }
    }

    fun deleteDiocese(dioceseId: Long) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.deleteDioceseOnServer(dioceseId)
            if (result.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to delete diocese."
                )
            }
        }
    }

    fun deleteOrganization(orgId: Long) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.deleteOrganizationOnServer(orgId)
            if (result.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to delete organization."
                )
            }
        }
    }

    fun setUserActiveStatus(userId: Long, isActive: Boolean) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.setUserActiveStatusOnServer(userId, isActive)
            if (result.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to update account status."
                )
            }
        }
    }

    fun confirmPasswordReset(email: String, newPasswordRaw: String) {
        viewModelScope.launch {
            val resetToken = _serverResetToken
            if (resetToken.isNullOrBlank()) {
                _actionState.value = ActionState.Error("Please verify your OTP code first.")
                return@launch
            }
            _actionState.value = ActionState.Loading
            val result = repository.confirmPasswordReset(email, resetToken, newPasswordRaw)
            if (result.isSuccess) {
                _serverResetToken = null
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to reset password."
                )
            }
        }
    }

    fun updateUser(user: User) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.updateProfileOnServer(user.name, user.phone)
            if (result.isSuccess) {
                val synced = result.getOrThrow()
                currentUser.value = synced
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to update profile on server."
                )
            }
        }
    }

    private fun loginWithSession(user: User, token: String, permissions: Collection<String> = emptyList()) {
        currentUser.value = user
        currentRole.value = user.roleId?.let { SecurityManager.getRoleFromId(it) } ?: UserRole.MEMBER
        SecurityManager.authenticate(user, token, permissions)
        if (token.isNotBlank()) {
            onAuthenticated()
            viewModelScope.launch { repository.syncOrganizationsFromServer() }
        }
        val roleString = user.roleId?.let { SecurityManager.getRoleFromId(it)?.name?.lowercase() } ?: "member"
        setRole(roleString)
        _loginState.value = LoginState.Success(roleString)
    }

    fun issueAuthorizedCertificate(
        targetUserId: Long,
        churchId: Long,
        title: String,
        awardType: String,
        description: String
    ) {
        viewModelScope.launch {
            val actor = SecurityManager.getAuthenticatedUser()
            val allowedRoles = setOf("SYNOD_ADMIN", "DIOCESE_ADMIN", "CHURCH_ADMIN")
            if (actor == null || actor.role?.uppercase() !in allowedRoles) {
                _actionState.value = ActionState.Error("Only an authorized church, diocese, or synod administrator can issue certificates.")
                return@launch
            }
            if (title.isBlank() || description.isBlank()) {
                _actionState.value = ActionState.Error("Certificate title and achievement description are required.")
                return@launch
            }
            _actionState.value = ActionState.Loading
            try {
                repository.addCertificate(
                    userId = targetUserId,
                    churchId = churchId,
                    title = title.trim(),
                    awardType = awardType.trim(),
                    description = description.trim(),
                    issuerId = actor.id
                )
                repository.insertAuditLog(
                    AuditLog(
                        userId = actor.id,
                        action = "CERTIFICATE_ISSUED",
                        tableName = "certificates",
                        recordId = targetUserId,
                        details = "Issued '$title' ($awardType) for user=$targetUserId, church=$churchId",
                        timestamp = System.currentTimeMillis()
                    )
                )
                _actionState.value = ActionState.Success
            } catch (e: Exception) {
                _actionState.value = ActionState.Error(e.message ?: "Failed to issue certificate.")
            }
        }
    }

    fun setRole(roleString: String) {
        currentRole.value = UserRole.fromString(roleString)
    }

    fun logout() {
        SecurityManager.logout()
        currentUser.value = null
        currentRole.value = UserRole.MEMBER
        _loginState.value = LoginState.Idle
    }

    fun refreshOrganizations() {
        viewModelScope.launch {
            repository.syncOrganizationsFromServer()
        }
    }

    fun resetLoginState() {
        _loginState.value = LoginState.Idle
    }

    private fun seedInitialData() {
        if (!com.example.orthodoxapp.BuildConfig.DEBUG) return
        viewModelScope.launch {
            try {
                val existingUsers = repository.allUsers.first()
                if (existingUsers.none { it.id == 1L }) {
                    repository.seedDatabase()
                }
            } catch (_: Exception) {}
        }
    }

    fun registerChurchLocation(churchId: Long, latitude: Double, longitude: Double) {
        viewModelScope.launch {
            val actor = SecurityManager.getAuthenticatedUser()
            val allowedRoles = setOf("SYNOD_ADMIN", "DIOCESE_ADMIN", "CHURCH_ADMIN")
            if (actor == null || actor.role?.uppercase() !in allowedRoles) {
                _actionState.value = ActionState.Error("Only an authorized administrator can register church coordinates.")
                return@launch
            }
            if (!isValidCoordinates(latitude, longitude)) {
                _actionState.value = ActionState.Error("Invalid coordinates. Latitude must be [-90, 90] and longitude [-180, 180].")
                return@launch
            }
            _actionState.value = ActionState.Loading
            try {
                val church = repository.allChurches.first().find { it.id == churchId }
                if (church == null) {
                    _actionState.value = ActionState.Error("Church not found.")
                    return@launch
                }
                repository.updateChurch(church.copy(latitude = latitude, longitude = longitude))
                logAudit("CHURCH_LOCATION_UPDATED", "Updated coordinates for church=$churchId ($latitude, $longitude)", "churches", churchId)
                _actionState.value = ActionState.Success
            } catch (e: Exception) {
                _actionState.value = ActionState.Error(e.message ?: "Failed to update church location.")
            }
        }
    }

    companion object {
        fun isValidCoordinates(latitude: Double, longitude: Double): Boolean =
            !latitude.isNaN() && !longitude.isNaN() &&
                latitude in -90.0..90.0 && longitude in -180.0..180.0
    }

    val income: StateFlow<List<Income>> = combine(currentUser, currentRole) { user, role ->
        when {
            role == UserRole.MEMBER -> user?.id?.let { repository.getIncomeByUserId(it) } ?: flowOf(emptyList())
            user != null && com.example.orthodoxapp.security.SecurityManager.isPatriarchateScope(user) -> repository.allIncome
            user?.churchId != null -> repository.getIncomeByChurch(user.churchId)
            user?.dioceseId != null -> repository.getIncomeByDiocese(user.dioceseId)
            else -> flowOf(emptyList())
        }
    }.flatMapLatest { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenses: StateFlow<List<Expense>> = combine(currentUser, currentRole) { user, role ->
        when {
            role == UserRole.MEMBER -> flowOf(emptyList())
            user != null && com.example.orthodoxapp.security.SecurityManager.isPatriarchateScope(user) -> repository.allExpenses
            user?.churchId != null -> repository.getExpensesByChurch(user.churchId)
            user?.dioceseId != null -> repository.getExpensesByDiocese(user.dioceseId)
            else -> flowOf(emptyList())
        }
    }.flatMapLatest { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dioceses: StateFlow<List<Diocese>> = repository.allDioceses.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    
    val allChurches: StateFlow<List<Church>> = repository.allChurches.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val organizations: StateFlow<List<OrganizationEntity>> = repository.allOrganizations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val churches: StateFlow<List<Church>> = combine(currentRole, currentUser) { role, user ->
        if (user == null) {
            repository.allChurches
        } else {
            when {
                role != UserRole.MEMBER && com.example.orthodoxapp.security.SecurityManager.isPatriarchateScope(user) -> repository.allChurches
                user.churchId != null -> repository.allChurches.map { list -> list.filter { it.id == user.churchId } }
                user.intermediateUnitId != null -> repository.allChurches.map { list -> list.filter { it.intermediateUnitId == user.intermediateUnitId } }
                user.dioceseId != null -> repository.getChurchesByDiocese(user.dioceseId)
                else -> flowOf(emptyList())
            }
        }
    }.flatMapLatest { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val users: StateFlow<List<User>> = combine(currentUser, currentRole) { user, role ->
        when {
            role != UserRole.MEMBER && user != null && com.example.orthodoxapp.security.SecurityManager.isPatriarchateScope(user) -> repository.allUsers
            user?.churchId != null -> repository.getUsersByChurch(user.churchId)
            user?.intermediateUnitId != null -> repository.allUsers.map { list ->
                list.filter { it.intermediateUnitId == user.intermediateUnitId || it.organizationId == user.organizationId }
            }
            user?.dioceseId != null -> repository.getUsersByDiocese(user.dioceseId)
            else -> flowOf(emptyList())
        }
    }.flatMapLatest { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addIncome(
        amount: java.math.BigDecimal,
        source: String,
        accountId: Long,
        churchId: Long,
        category: String? = null,
        description: String? = null,
        paymentMethod: String? = "Cash",
        referenceNumber: String? = null,
        originalAmount: java.math.BigDecimal? = null,
        originalCurrency: String? = "ETB"
    ) {
        val actorUserId = currentUser.value?.id
        if (actorUserId == null) {
            _actionState.value = ActionState.Error("Authenticated session required to record income.")
            return
        }
        val ref = referenceNumber ?: "INC-${System.currentTimeMillis().toString().takeLast(8)}"
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            try {
                val targetAccountId = if (accountId == 1L) {
                    repository.getAccountsByChurch(churchId).first().firstOrNull()?.id ?: 1L
                } else accountId
                repository.addIncome(
                    amount,
                    source,
                    targetAccountId,
                    churchId,
                    category ?: "Other",
                    "LOCAL_DRAFT",
                    actorUserId,
                    description,
                    paymentMethod,
                    ref,
                    originalAmount,
                    originalCurrency
                )
                runCatching { repository.syncPendingQueue() }
                _actionState.value = ActionState.Success
            } catch (e: Exception) {
                com.example.orthodoxapp.util.ErrorHandler.logError(actorUserId, "ADD_INCOME", e, "churchId=$churchId")
                _actionState.value = ActionState.Error(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e))
            }
        }
    }

    fun addExpense(amount: java.math.BigDecimal, recipient: String, accountId: Long, churchId: Long, category: String? = "Other", description: String? = null, paymentMethod: String? = "Cash", referenceNumber: String? = null) {
        val actorUserId = currentUser.value?.id
        if (actorUserId == null) {
            _actionState.value = ActionState.Error("Authenticated session required to record expenses.")
            return
        }
        val ref = referenceNumber ?: "EXP-${System.currentTimeMillis().toString().takeLast(8)}"
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            try {
                val targetAccountId = if (accountId == 1L) {
                    repository.getAccountsByChurch(churchId).first().firstOrNull()?.id ?: 1L
                } else accountId
                repository.addExpense(amount, recipient, targetAccountId, churchId, category ?: "Other", "LOCAL_DRAFT", actorUserId, description, paymentMethod, ref)
                runCatching { repository.syncPendingQueue() }
                _actionState.value = ActionState.Success
            } catch (e: Exception) {
                com.example.orthodoxapp.util.ErrorHandler.logError(actorUserId, "ADD_EXPENSE", e, "churchId=$churchId")
                _actionState.value = ActionState.Error(com.example.orthodoxapp.util.ErrorHandler.toUserMessage(e))
            }
        }
    }

    fun addDiocese(name: String, location: String? = null, bishopName: String? = null, adminName: String? = null, adminEmail: String? = null, @Suppress("UNUSED_PARAMETER") adminPassword: String? = null) {
        viewModelScope.launch {
            try {
                _actionState.value = ActionState.Loading
                val cleanName = name.trim()
                val effectiveBishop = bishopName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: adminName?.trim()?.takeIf { it.isNotEmpty() }
                val dioceseResult = repository.createDioceseOnServer(cleanName, effectiveBishop, location)
                if (dioceseResult.isFailure) {
                    _actionState.value = ActionState.Error(
                        dioceseResult.exceptionOrNull()?.message ?: "Failed to create diocese on server"
                    )
                    return@launch
                }
                val serverDiocese = dioceseResult.getOrThrow()
                val actualAdminEmail = if (adminEmail.isNullOrBlank())
                    "admin.${cleanName.replace(" ", ".").replace("'", "").lowercase()}@church.com"
                    else adminEmail.trim().lowercase()
                val created = repository.createManagedAccount(
                    com.example.orthodoxapp.data.network.CreateAccountRequest(
                        name = adminName?.takeIf { it.isNotBlank() } ?: "Admin of $cleanName",
                        email = actualAdminEmail,
                        roleId = com.example.orthodoxapp.utils.Constants.ROLE_ADMIN,
                        dioceseId = serverDiocese.id
                    )
                )
                if (created.isSuccess) {
                    _actionState.value = ActionState.Success
                } else {
                    _actionState.value = ActionState.Error(created.exceptionOrNull()?.message ?: "Failed to create diocese admin account")
                }
            } catch (e: Exception) {
                _actionState.value = ActionState.Error(e.message ?: "Failed to add diocese")
            }
        }
    }

    fun addChurch(name: String, location: String, dioceseId: Long, adminName: String? = null, adminEmail: String? = null, @Suppress("UNUSED_PARAMETER") adminPassword: String? = null, intermediateUnitId: Long? = null) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            try {
                val cleanName = name.trim()
                val churchResult = repository.createChurchOnServer(cleanName, location, dioceseId, intermediateUnitId)
                if (churchResult.isFailure) {
                    _actionState.value = ActionState.Error(
                        churchResult.exceptionOrNull()?.message ?: "Failed to create church on server"
                    )
                    return@launch
                }
                val serverChurch = churchResult.getOrThrow()
                val actualAdminEmail = if (adminEmail.isNullOrBlank())
                    "admin.${cleanName.replace(" ", ".").replace("'", "").lowercase()}@church.com"
                    else adminEmail.trim().lowercase()
                val created = repository.createManagedAccount(
                    com.example.orthodoxapp.data.network.CreateAccountRequest(
                        name = adminName?.takeIf { it.isNotBlank() } ?: "Admin of $cleanName",
                        email = actualAdminEmail,
                        roleId = com.example.orthodoxapp.utils.Constants.ROLE_ADMIN,
                        dioceseId = dioceseId,
                        intermediateUnitId = intermediateUnitId,
                        churchId = serverChurch.id
                    )
                )
                if (created.isSuccess) {
                    _actionState.value = ActionState.Success
                } else {
                    _actionState.value = ActionState.Error(created.exceptionOrNull()?.message ?: "Failed to create church admin account")
                }
            } catch (e: Exception) {
                _actionState.value = ActionState.Error(e.message ?: "Failed to add church")
            }
        }
    }

    fun addWoreda(name: String, dioceseId: Long, adminName: String? = null, location: String? = null) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val res = repository.createWoredaOnServer(name, dioceseId, adminName, location)
            if (res.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(res.exceptionOrNull()?.message ?: "Failed to create woreda")
            }
        }
    }

    fun addDepartment(name: String, churchId: Long, managerName: String? = null, description: String? = null) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val res = repository.createDepartmentOnServer(name, churchId, managerName, description)
            if (res.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(res.exceptionOrNull()?.message ?: "Failed to create department")
            }
        }
    }

    fun updateDiocese(
        dioceseId: Long,
        name: String,
        location: String?,
        bishopName: String? = null,
        adminEmail: String? = null
    ) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            try {
                val existing = repository.allDioceses.first().find { it.id == dioceseId }
                if (existing == null) {
                    _actionState.value = ActionState.Error("Diocese not found.")
                    return@launch
                }
                val cleanName = name.trim()
                val cleanBishop = bishopName?.trim()?.takeIf { it.isNotEmpty() } ?: existing.bishopName
                val cleanLocation = location?.trim()?.takeIf { it.isNotEmpty() } ?: existing.location

                val existingBishopEmail = repository.allUsers.first()
                    .find { it.dioceseId == dioceseId && it.churchId == null && it.roleId == com.example.orthodoxapp.utils.Constants.ROLE_ADMIN }
                    ?.email
                    ?.trim()
                    ?.lowercase()
                val targetEmail = adminEmail?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

                if (targetEmail != null && targetEmail != existingBishopEmail) {
                    val created = repository.createManagedAccount(
                        com.example.orthodoxapp.data.network.CreateAccountRequest(
                            name = cleanBishop ?: "Bishop of $cleanName",
                            email = targetEmail,
                            roleId = com.example.orthodoxapp.utils.Constants.ROLE_ADMIN,
                            dioceseId = dioceseId
                        )
                    )
                    if (created.isFailure) {
                        _actionState.value = ActionState.Error(
                            created.exceptionOrNull()?.message ?: "Failed to assign bishop account"
                        )
                        return@launch
                    }
                }

                val updatedDiocese = existing.copy(
                    name = cleanName,
                    location = cleanLocation,
                    bishopName = cleanBishop
                )
                val serverUpdate = repository.updateDioceseOnServer(updatedDiocese)
                if (serverUpdate.isFailure) {
                    _actionState.value = ActionState.Error(
                        serverUpdate.exceptionOrNull()?.message ?: "Failed to update diocese on server"
                    )
                    return@launch
                }
                _actionState.value = ActionState.Success
            } catch (e: Exception) {
                _actionState.value = ActionState.Error(e.message ?: "Failed to update diocese")
            }
        }
    }

    fun updateChurch(
        churchId: Long,
        name: String,
        location: String,
        dioceseId: Long
    ) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            try {
                val existing = repository.allChurches.first().find { it.id == churchId }
                if (existing == null) {
                    _actionState.value = ActionState.Error("Church not found.")
                    return@launch
                }
                val updatedChurch = existing.copy(
                    name = name.trim(),
                    location = location.trim(),
                    dioceseId = dioceseId
                )
                val serverUpdate = repository.updateChurchOnServer(updatedChurch)
                if (serverUpdate.isFailure) {
                    _actionState.value = ActionState.Error(
                        serverUpdate.exceptionOrNull()?.message ?: "Failed to update church on server"
                    )
                    return@launch
                }
                _actionState.value = ActionState.Success
            } catch (e: Exception) {
                _actionState.value = ActionState.Error(e.message ?: "Failed to update church")
            }
        }
    }

    fun addDioceseWithChurchAndAdmin(
        dioceseName: String,
        dioceseLocation: String?,
        churchName: String,
        churchLocation: String?,
        adminName: String? = null,
        adminEmail: String? = null,
        @Suppress("UNUSED_PARAMETER") adminPassword: String? = null
    ) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            try {
                val cleanDioceseName = dioceseName.trim()
                val actualAdminEmail = if (adminEmail.isNullOrBlank())
                    "admin.${cleanDioceseName.replace(" ", ".").replace("'", "").lowercase()}@church.com"
                    else adminEmail.trim().lowercase()

                val created = repository.createManagedAccount(
                    com.example.orthodoxapp.data.network.CreateAccountRequest(
                        name = adminName?.takeIf { it.isNotBlank() } ?: "Admin of $cleanDioceseName",
                        email = actualAdminEmail,
                        roleId = com.example.orthodoxapp.utils.Constants.ROLE_ADMIN
                    )
                )
                if (created.isSuccess) {
                    val resp = created.getOrThrow()
                    repository.addDioceseWithChurchAndAdmin(
                        dioceseName = cleanDioceseName,
                        dioceseLocation = dioceseLocation,
                        churchName = churchName,
                        churchLocation = churchLocation,
                        admin = resp.user.toUserEntity()
                    )
                    _actionState.value = ActionState.Success
                } else {
                    _actionState.value = ActionState.Error(created.exceptionOrNull()?.message ?: "Failed to create admin account")
                }
            } catch (e: Exception) {
                _actionState.value = ActionState.Error(e.message ?: "Failed to add combined diocese/church")
            }
        }
    }

    fun addUser(
        name: String,
        email: String,
        roleId: Long,
        churchId: Long? = null,
        dioceseId: Long? = null,
        phone: String? = null,
        organizationId: Long? = null,
        intermediateUnitId: Long? = null
    ) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val created = repository.createManagedAccount(
                com.example.orthodoxapp.data.network.CreateAccountRequest(
                    name = name.trim(),
                    email = email.trim().lowercase(),
                    phone = phone?.trim()?.takeIf { it.isNotEmpty() },
                    roleId = roleId,
                    organizationId = organizationId,
                    churchId = churchId,
                    dioceseId = dioceseId,
                    intermediateUnitId = intermediateUnitId
                )
            )
            if (created.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(created.exceptionOrNull()?.message ?: "Failed to create user account")
            }
        }
    }

    fun pushAnnouncement(title: String, message: String) {
        viewModelScope.launch {
            currentUser.value?.churchId?.let { churchId ->
                repository.pushNotificationToChurch(churchId, title, message, "ALERT")
            }
        }
    }

    fun submitSupportInquiry(churchId: Long, subject: String, message: String) {
        val actor = currentUser.value ?: return
        val cleanSubject = subject.trim()
        val cleanMessage = message.trim()
        if (cleanSubject.isBlank() || cleanMessage.isBlank()) return
        viewModelScope.launch {
            repository.pushNotificationToChurch(
                churchId = churchId,
                title = "Member Inquiry: $cleanSubject",
                message = "From ${actor.name} (${actor.email}): $cleanMessage",
                type = "ALERT"
            )
            logAudit(
                action = "SUPPORT_INQUIRY",
                details = "Inquiry '$cleanSubject' submitted for church=$churchId",
                tableName = "notifications",
                recordId = churchId
            )
        }
    }

    private val _serverTotals = MutableStateFlow<com.example.orthodoxapp.data.network.ApprovedTotalsResponseDto?>(null)
    val serverTotals: StateFlow<com.example.orthodoxapp.data.network.ApprovedTotalsResponseDto?> = _serverTotals

    fun fetchServerApprovedTotals(currency: String = "ETB") {
        viewModelScope.launch {
            val result = repository.getServerApprovedTotals(currency)
            if (result.isSuccess) {
                _serverTotals.value = result.getOrThrow()
            }
        }
    }

    fun verifyContribution(contributionId: Long) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.verifyContribution(contributionId, currentUser.value?.id ?: 1L)
            if (result.isSuccess) {
                repository.getMyContributionsFromServer().onSuccess { _memberContributions.value = it }
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to verify gift."
                )
            }
        }
    }

    fun approveContribution(contributionId: Long) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.approveContribution(contributionId, currentUser.value?.id ?: 1L)
            if (result.isSuccess) {
                repository.getMyContributionsFromServer().onSuccess { _memberContributions.value = it }
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to approve gift."
                )
            }
        }
    }

    fun rejectContribution(contributionId: Long, reason: String = "Rejected by reviewer") {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.rejectContribution(contributionId, currentUser.value?.id ?: 1L, reason)
            if (result.isSuccess) {
                repository.getMyContributionsFromServer().onSuccess { _memberContributions.value = it }
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to reject gift."
                )
            }
        }
    }

    fun verifyIncome(incomeId: Long) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.verifyIncome(incomeId, currentUser.value?.id ?: 1L)
            if (result.isSuccess) {
                refreshData()
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to verify income."
                )
            }
        }
    }

    fun verifyExpense(expenseId: Long) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.verifyExpense(expenseId, currentUser.value?.id ?: 1L)
            if (result.isSuccess) {
                refreshData()
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to verify expense."
                )
            }
        }
    }

    fun approveIncome(incomeId: Long) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.approveIncome(incomeId, currentUser.value?.id ?: 1L)
            if (result.isSuccess) {
                refreshData()
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to approve income."
                )
            }
        }
    }

    fun rejectIncome(incomeId: Long, reason: String = "Rejected by reviewer") {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.rejectIncome(incomeId, currentUser.value?.id ?: 1L, reason)
            if (result.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to reject income."
                )
            }
        }
    }

    fun addEmployee(fullName: String, role: String, churchId: Long, salary: Double, phone: String? = null) {
        viewModelScope.launch {
            if (fullName.isBlank() || role.isBlank() || salary <= 0.0) {
                _actionState.value = ActionState.Error("Personnel name, role, and a positive salary are required.")
                return@launch
            }
            _actionState.value = ActionState.Loading
            try {
                repository.addEmployee(fullName.trim(), role.trim(), churchId, salary, phone?.trim())
                logAudit("ADD_EMPLOYEE", "Employee: ${fullName.trim()} Role=${role.trim()} ChurchId=$churchId", "employees", churchId)
                _actionState.value = ActionState.Success
            } catch (e: Exception) {
                _actionState.value = ActionState.Error(e.message ?: "Failed to register personnel")
            }
        }
    }

    fun logAudit(action: String, details: String?, tableName: String = "", recordId: Long = 0L) {
        viewModelScope.launch {
            repository.insertAuditLog(
                AuditLog(
                    userId = currentUser.value?.id ?: 1L,
                    action = action,
                    details = details,
                    tableName = tableName,
                    recordId = recordId,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    fun approveIncome(income: Income) = approveIncome(income.id)

    fun approveExpense(expense: Expense) = approveExpense(expense.id)

    fun approveExpense(expenseId: Long) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.approveExpense(expenseId, currentUser.value?.id ?: 1L)
            if (result.isSuccess) {
                refreshData()
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to approve expense."
                )
            }
        }
    }

    fun rejectExpense(id: Long, reason: String = "Rejected by reviewer") {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val result = repository.rejectExpense(id, currentUser.value?.id ?: 1L, reason)
            if (result.isSuccess) {
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(
                    result.exceptionOrNull()?.message ?: "Failed to reject expense."
                )
            }
        }
    }

    fun approveChurch(id: Long) {
        viewModelScope.launch { repository.approveChurch(id, currentUser.value?.id ?: 1L) }
    }

    fun rejectChurch(id: Long) {
        viewModelScope.launch { repository.rejectChurch(id, currentUser.value?.id ?: 1L) }
    }

    private fun getRoleFromId(id: Long): UserRole = SecurityManager.getRoleFromId(id) ?: UserRole.MEMBER

    fun addChurchAdmin(churchId: Long, name: String, email: String) =
        assignChurchStaff(churchId, name, email, com.example.orthodoxapp.utils.Constants.ROLE_ADMIN)

    fun addDioceseAdmin(dioceseId: Long, name: String, email: String) =
        assignDioceseStaff(dioceseId, name, email, com.example.orthodoxapp.utils.Constants.ROLE_ADMIN)

    fun addWoredaAdmin(woreda: com.example.orthodoxapp.data.model.OrganizationEntity, name: String, email: String) =
        assignWoredaStaff(woreda, name, email, com.example.orthodoxapp.utils.Constants.ROLE_ADMIN)

    fun assignChurchStaff(churchId: Long, name: String, email: String, roleId: Long) {
        assignStaffAccount(
            defaultName = defaultNameForRole(roleId, "Church"),
            name = name,
            email = email,
            roleId = roleId,
            churchId = churchId
        )
    }

    fun assignDioceseStaff(dioceseId: Long, name: String, email: String, roleId: Long) {
        assignStaffAccount(
            defaultName = defaultNameForRole(roleId, "Diocese"),
            name = name,
            email = email,
            roleId = roleId,
            dioceseId = dioceseId
        )
    }

    fun assignWoredaStaff(woreda: com.example.orthodoxapp.data.model.OrganizationEntity, name: String, email: String, roleId: Long) {
        assignStaffAccount(
            defaultName = defaultNameForRole(roleId, "Woreda"),
            name = name,
            email = email,
            roleId = roleId,
            organizationId = woreda.id,
            dioceseId = woreda.legacyDioceseId,
            intermediateUnitId = woreda.legacyIntermediateUnitId
        )
    }

    private fun defaultNameForRole(roleId: Long, levelLabel: String): String = when (roleId) {
        com.example.orthodoxapp.utils.Constants.ROLE_CASHIER -> "$levelLabel Cashier"
        com.example.orthodoxapp.utils.Constants.ROLE_CONTROLLER -> "$levelLabel Controller"
        else -> "$levelLabel Admin"
    }

    private fun assignStaffAccount(
        defaultName: String,
        name: String,
        email: String,
        roleId: Long = com.example.orthodoxapp.utils.Constants.ROLE_ADMIN,
        organizationId: Long? = null,
        dioceseId: Long? = null,
        intermediateUnitId: Long? = null,
        churchId: Long? = null
    ) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            try {
                val actualName = if (name.isBlank()) defaultName else name.trim()
                val created = repository.createManagedAccount(
                    com.example.orthodoxapp.data.network.CreateAccountRequest(
                        name = actualName,
                        email = email.trim().lowercase(),
                        roleId = roleId,
                        organizationId = organizationId,
                        churchId = churchId,
                        dioceseId = dioceseId,
                        intermediateUnitId = intermediateUnitId
                    )
                )
                if (created.isSuccess) {
                    _actionState.value = ActionState.Success
                } else {
                    _actionState.value = ActionState.Error(created.exceptionOrNull()?.message ?: "Failed to assign admin")
                }
            } catch (e: Exception) {
                _actionState.value = ActionState.Error("Failed to assign admin: ${e.message}")
            }
        }
    }

    private val _publicChurches = MutableStateFlow<List<com.example.orthodoxapp.data.network.PublicChurchDto>>(emptyList())
    val publicChurches: StateFlow<List<com.example.orthodoxapp.data.network.PublicChurchDto>> = _publicChurches

    private val _pendingMembers = MutableStateFlow<List<com.example.orthodoxapp.data.network.UserDto>>(emptyList())
    val pendingMembers: StateFlow<List<com.example.orthodoxapp.data.network.UserDto>> = _pendingMembers

    private val _memberContributions = MutableStateFlow<List<com.example.orthodoxapp.data.network.MemberContributionDto>>(emptyList())
    val memberContributions: StateFlow<List<com.example.orthodoxapp.data.network.MemberContributionDto>> = _memberContributions

    private val _memberRegistrationStep = MutableStateFlow<com.example.orthodoxapp.data.network.MemberRegisterResponseDto?>(null)
    val memberRegistrationStep: StateFlow<com.example.orthodoxapp.data.network.MemberRegisterResponseDto?> = _memberRegistrationStep

    fun loadPublicChurches() {
        viewModelScope.launch {
            repository.getPublicChurches().onSuccess { _publicChurches.value = it }
        }
    }

    fun registerMember(
        fullName: String,
        phone: String,
        email: String?,
        address: String,
        churchId: Long,
        memberCode: String?,
        password: String,
        confirmPassword: String
    ) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val res = repository.registerMemberOnServer(
                com.example.orthodoxapp.data.network.MemberRegisterRequestDto(
                    fullName = fullName,
                    phone = phone,
                    email = email?.takeIf { it.isNotBlank() },
                    address = address,
                    churchId = churchId,
                    memberCode = memberCode?.takeIf { it.isNotBlank() },
                    password = password,
                    confirmPassword = confirmPassword
                )
            )
            if (res.isSuccess) {
                _memberRegistrationStep.value = res.getOrThrow()
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(res.exceptionOrNull()?.message ?: "Member registration failed.")
            }
        }
    }

    fun resetMemberRegistrationFlow() {
        _memberRegistrationStep.value = null
    }

    fun loadPendingMembers() {
        viewModelScope.launch {
            repository.getPendingMembersFromServer().onSuccess { _pendingMembers.value = it }
        }
    }

    fun loadMyContributions() {
        if (currentRole.value != UserRole.MEMBER) return
        viewModelScope.launch {
            repository.getMyContributionsFromServer().onSuccess { _memberContributions.value = it }
        }
    }

    fun approvePendingMember(userId: Long) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val res = repository.approveMemberOnServer(userId)
            if (res.isSuccess) {
                loadPendingMembers()
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(res.exceptionOrNull()?.message ?: "Failed to approve member.")
            }
        }
    }

    fun rejectPendingMember(userId: Long, reason: String) {
        viewModelScope.launch {
            _actionState.value = ActionState.Loading
            val res = repository.rejectMemberOnServer(userId, reason)
            if (res.isSuccess) {
                loadPendingMembers()
                _actionState.value = ActionState.Success
            } else {
                _actionState.value = ActionState.Error(res.exceptionOrNull()?.message ?: "Failed to reject member.")
            }
        }
    }
}
