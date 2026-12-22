package com.example.orthodoxapp.security

import android.content.Context
import com.example.orthodoxapp.data.local.SharedPrefsHelper
import com.example.orthodoxapp.data.model.User
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.utils.Constants


object SecurityManager {

    private var authenticatedUser: User? = null
    private var authToken: String? = null
    private var grantedPermissions: Set<String> = emptySet()
    private var prefsHelper: SharedPrefsHelper? = null

    fun initialize(context: Context) {
        prefsHelper = SharedPrefsHelper(context.applicationContext)
        this.authToken = prefsHelper?.getAuthToken()
    }

    fun getAuthToken(): String? = authToken

    fun getAuthenticatedUser(): User? = authenticatedUser

    fun getPermissions(): Set<String> = grantedPermissions

    fun hasPermission(permission: String): Boolean = permission in grantedPermissions

    fun authenticate(user: User, token: String, permissions: Collection<String> = emptyList()) {
        this.authenticatedUser = user
        this.authToken = token
        this.grantedPermissions = permissions.toSet()

        prefsHelper?.saveAuthToken(token)
        user.id.let { if (it > 0) prefsHelper?.saveUserId(it) }
        user.roleId?.let { prefsHelper?.saveRoleId(it) }
    }

    fun logout() {
        this.authenticatedUser = null
        this.authToken = null
        this.grantedPermissions = emptySet()
        prefsHelper?.clearAll()
    }

    fun isTokenValid(): Boolean = !authToken.isNullOrBlank()

    fun getStoredRoleId(): Long = prefsHelper?.getRoleId() ?: -1L

    fun getStoredUserId(): Long = prefsHelper?.getUserId() ?: -1L

    fun saveLanguageCode(code: String) {
        prefsHelper?.saveLanguageCode(code)
    }

    fun getLanguageCode(): String = prefsHelper?.getLanguageCode() ?: "EN"

    fun setLocalServerConfig(enabled: Boolean, rawUrl: String) {
        prefsHelper?.setUseLocalServer(enabled)
        prefsHelper?.saveLocalServerUrl(rawUrl)
    }

    fun isUseLocalServer(): Boolean = prefsHelper?.isUseLocalServer() ?: false

    fun getLocalServerUrl(): String = prefsHelper?.getLocalServerUrl() ?: ""

    enum class Action {
        CREATE, READ, UPDATE, DELETE, APPROVE, EXPORT, AUDIT
    }

    enum class Resource {
        FINANCIALS, USERS, DIOCESE, CHURCH, AUDIT_LOGS, REPORTING, SYSTEM_CONFIG
    }

    /**
     * Core UI Authorization Logic aligned with the 7 core backend roles.
     * Note: UI visibility is usability only; backend enforces all permissions and revocations.
     */
    fun canPerform(role: UserRole, action: Action, resource: Resource): Boolean {
        if (role == UserRole.SYNOD_ADMIN) return true

        return when (resource) {
            Resource.FINANCIALS -> when (role) {
                UserRole.DIOCESE_ADMIN -> action in listOf(Action.READ, Action.APPROVE, Action.EXPORT)
                UserRole.INTERMEDIATE_UNIT_ADMIN -> action in listOf(Action.READ, Action.APPROVE, Action.EXPORT)
                UserRole.CHURCH_ADMIN -> action in listOf(Action.READ, Action.APPROVE, Action.EXPORT)
                UserRole.TREASURER -> action in listOf(Action.CREATE, Action.READ, Action.UPDATE, Action.EXPORT)
                UserRole.FINANCIAL_CONTROLLER -> when (action) {
                    Action.READ, Action.EXPORT -> true
                    Action.APPROVE -> hasPermission(com.example.orthodoxapp.utils.AppPermissions.APPROVE_TRANSACTIONS)
                    Action.AUDIT -> hasPermission(com.example.orthodoxapp.utils.AppPermissions.AUDIT_FINANCES)
                    else -> false
                }
                UserRole.MEMBER -> action == Action.READ
                else -> false
            }
            Resource.USERS -> when (role) {
                UserRole.CHURCH_ADMIN -> action in listOf(Action.CREATE, Action.READ, Action.UPDATE)
                UserRole.INTERMEDIATE_UNIT_ADMIN,
                UserRole.DIOCESE_ADMIN -> action in listOf(Action.CREATE, Action.READ)
                else -> false
            }
            Resource.DIOCESE -> action == Action.READ
            Resource.CHURCH -> when (role) {
                UserRole.DIOCESE_ADMIN,
                UserRole.INTERMEDIATE_UNIT_ADMIN -> action in listOf(Action.CREATE, Action.READ, Action.UPDATE)
                UserRole.CHURCH_ADMIN -> action in listOf(Action.READ, Action.UPDATE)
                else -> action == Action.READ
            }
            Resource.AUDIT_LOGS -> when (role) {
                UserRole.FINANCIAL_CONTROLLER,
                UserRole.DIOCESE_ADMIN,
                UserRole.INTERMEDIATE_UNIT_ADMIN,
                UserRole.CHURCH_ADMIN -> action in listOf(Action.READ, Action.AUDIT)
                else -> false
            }
            Resource.REPORTING -> role != UserRole.MEMBER
            Resource.SYSTEM_CONFIG -> false
        } && (action != Action.DELETE || role == UserRole.SYNOD_ADMIN)
    }

    fun getCurrentRole(): UserRole? {
        val roleId = getStoredRoleId()
        if (roleId == -1L) return null
        return getRoleFromId(roleId)
    }

    fun enforcePermission(action: Action, resource: Resource) {
        val role = getCurrentRole() ?: throw SecurityException("User not authenticated.")
        if (!canPerform(role, action, resource)) {
            throw SecurityException("Access Denied: You do not have permission to perform this action.")
        }
    }

    fun isWithinScope(
        user: User,
        targetChurchId: Long? = null,
        targetDioceseId: Long? = null,
        targetIntermediateUnitId: Long? = null,
        targetDepartmentId: Long? = null
    ): Boolean {
        val role = user.roleId?.let { getRoleFromId(it) } ?: return false

        if (role == UserRole.SYNOD_ADMIN) return true

        if (user.departmentId != null && targetDepartmentId != null && user.departmentId != targetDepartmentId) {
            return false
        }

        return when (role) {
            UserRole.DIOCESE_ADMIN -> user.dioceseId != null && user.dioceseId == targetDioceseId
            UserRole.INTERMEDIATE_UNIT_ADMIN -> user.intermediateUnitId != null && user.intermediateUnitId == targetIntermediateUnitId
            UserRole.FINANCIAL_CONTROLLER -> when {
                user.departmentId != null -> user.departmentId == targetDepartmentId
                user.churchId != null -> user.churchId == targetChurchId
                user.intermediateUnitId != null -> user.intermediateUnitId == targetIntermediateUnitId
                user.dioceseId != null -> user.dioceseId == targetDioceseId
                else -> false
            }
            UserRole.CHURCH_ADMIN,
            UserRole.TREASURER,
            UserRole.MEMBER -> user.churchId != null && user.churchId == targetChurchId
            else -> false
        }
    }

    fun getRoleFromId(id: Long): UserRole? {
        return when (id) {
            Constants.ROLE_SYNOD_ADMIN -> UserRole.SYNOD_ADMIN
            Constants.ROLE_DIOCESE_ADMIN -> UserRole.DIOCESE_ADMIN
            Constants.ROLE_INTERMEDIATE_UNIT_ADMIN -> UserRole.INTERMEDIATE_UNIT_ADMIN
            Constants.ROLE_CHURCH_ADMIN -> UserRole.CHURCH_ADMIN
            Constants.ROLE_TREASURER -> UserRole.TREASURER
            Constants.ROLE_FINANCIAL_CONTROLLER -> UserRole.FINANCIAL_CONTROLLER
            Constants.ROLE_MEMBER -> UserRole.MEMBER
            else -> null // Fail closed for unknown role IDs
        }
    }
}
