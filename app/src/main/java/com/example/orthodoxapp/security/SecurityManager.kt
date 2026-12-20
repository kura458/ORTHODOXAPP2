package com.example.orthodoxapp.security

import android.content.Context
import com.example.orthodoxapp.data.local.SharedPrefsHelper
import com.example.orthodoxapp.data.model.User
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.utils.Constants

/**
 * Ecclesiastical Security Manager
 *
 * Aligns client UI role presentation with backend RBAC policies.
 * Backend authorization and server-side church/diocese scoping remain authoritative.
 */
object SecurityManager {

    private var authenticatedUser: User? = null
    private var authToken: String? = null
    private var prefsHelper: SharedPrefsHelper? = null

    fun initialize(context: Context) {
        prefsHelper = SharedPrefsHelper(context.applicationContext)
        this.authToken = prefsHelper?.getAuthToken()
    }

    fun getAuthToken(): String? = authToken

    fun getAuthenticatedUser(): User? = authenticatedUser

    fun authenticate(user: User, token: String) {
        this.authenticatedUser = user
        this.authToken = token

        prefsHelper?.saveAuthToken(token)
        user.id?.let { prefsHelper?.saveUserId(it) }
        user.roleId?.let { prefsHelper?.saveRoleId(it) }
    }

    fun logout() {
        this.authenticatedUser = null
        this.authToken = null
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
     * Core UI Authorization Logic aligned with all six backend roles.
     * Note: UI visibility is usability only; backend enforces all permissions.
     */
    fun canPerform(role: UserRole, action: Action, resource: Resource): Boolean {
        if (role == UserRole.SYNOD_ADMIN) return true

        return when (resource) {
            Resource.FINANCIALS -> when (role) {
                UserRole.DIOCESE_ADMIN -> action in listOf(Action.READ, Action.APPROVE, Action.EXPORT)
                UserRole.CHURCH_ADMIN -> action in listOf(Action.CREATE, Action.READ, Action.UPDATE, Action.APPROVE, Action.EXPORT)
                UserRole.TREASURER -> action in listOf(Action.CREATE, Action.READ, Action.UPDATE, Action.EXPORT)
                UserRole.APPROVER -> action in listOf(Action.READ, Action.APPROVE, Action.EXPORT)
                UserRole.AUDITOR -> action in listOf(Action.READ, Action.EXPORT, Action.AUDIT)
                UserRole.MEMBER -> action == Action.READ
                else -> false
            }
            Resource.USERS -> when (role) {
                UserRole.CHURCH_ADMIN -> action in listOf(Action.CREATE, Action.READ, Action.UPDATE)
                UserRole.DIOCESE_ADMIN -> action == Action.READ
                else -> false
            }
            Resource.DIOCESE -> action == Action.READ
            Resource.CHURCH -> when (role) {
                UserRole.DIOCESE_ADMIN -> action in listOf(Action.CREATE, Action.READ, Action.UPDATE)
                UserRole.CHURCH_ADMIN -> action in listOf(Action.READ, Action.UPDATE)
                else -> action == Action.READ
            }
            Resource.AUDIT_LOGS -> when (role) {
                UserRole.AUDITOR, UserRole.DIOCESE_ADMIN, UserRole.CHURCH_ADMIN -> action in listOf(Action.READ, Action.AUDIT)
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

    fun isWithinScope(user: User, targetChurchId: Long? = null, targetDioceseId: Long? = null): Boolean {
        val role = user.roleId?.let { getRoleFromId(it) } ?: return false

        if (role == UserRole.SYNOD_ADMIN) return true

        return when (role) {
            UserRole.DIOCESE_ADMIN -> user.dioceseId != null && user.dioceseId == targetDioceseId
            UserRole.CHURCH_ADMIN,
            UserRole.TREASURER,
            UserRole.APPROVER,
            UserRole.AUDITOR,
            UserRole.MEMBER -> user.churchId != null && user.churchId == targetChurchId
            else -> false
        }
    }

    fun getRoleFromId(id: Long): UserRole? {
        return when (id) {
            Constants.ROLE_SYNOD_ADMIN -> UserRole.SYNOD_ADMIN
            Constants.ROLE_DIOCESE_ADMIN -> UserRole.DIOCESE_ADMIN
            Constants.ROLE_CHURCH_ADMIN -> UserRole.CHURCH_ADMIN
            Constants.ROLE_TREASURER -> UserRole.TREASURER
            Constants.ROLE_APPROVER -> UserRole.APPROVER
            Constants.ROLE_AUDITOR -> UserRole.AUDITOR
            Constants.ROLE_MEMBER -> UserRole.MEMBER
            else -> null // Fail closed for unknown role IDs
        }
    }
}
