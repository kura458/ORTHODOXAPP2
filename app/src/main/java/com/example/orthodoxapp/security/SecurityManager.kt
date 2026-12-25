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
        val storedToken = prefsHelper?.getAuthToken()
        val storedSessionJson = prefsHelper?.getSessionMetadata()
        restoreSession(storedToken, storedSessionJson)
    }

    internal fun restoreSession(
        storedToken: String?,
        storedSessionJson: String?,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L
    ): Boolean {
        if (storedToken.isNullOrBlank() || isJwtExpired(storedToken, nowEpochSeconds) || storedSessionJson.isNullOrBlank()) {
            if (!storedToken.isNullOrBlank() || !storedSessionJson.isNullOrBlank()) {
                logout()
            } else {
                this.authenticatedUser = null
                this.authToken = null
                this.grantedPermissions = emptySet()
            }
            return false
        }

        val parsed = deserializeSession(storedSessionJson)
        if (parsed == null || parsed.first.id <= 0L || (parsed.first.roleId?.let { getRoleFromId(it) } == null)) {
            logout()
            return false
        }

        this.authenticatedUser = parsed.first
        this.authToken = storedToken
        this.grantedPermissions = parsed.second
        return true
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
        prefsHelper?.saveSessionMetadata(serializeSession(user, this.grantedPermissions))
    }

    fun logout() {
        this.authenticatedUser = null
        this.authToken = null
        this.grantedPermissions = emptySet()
        prefsHelper?.clearAll()
    }

    fun isTokenValid(nowEpochSeconds: Long = System.currentTimeMillis() / 1000L): Boolean {
        val token = authToken
        if (token.isNullOrBlank() || authenticatedUser == null) return false
        return !isJwtExpired(token, nowEpochSeconds)
    }

    internal fun isJwtExpired(
        token: String,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L
    ): Boolean {
        val parts = token.split(".")
        if (parts.size != 3 || parts[1].isBlank()) return true
        return try {
            val padded = parts[1].replace('-', '+').replace('_', '/').let {
                val rem = it.length % 4
                if (rem == 0) it else it + "=".repeat(4 - rem)
            }
            val payloadBytes = decodeBase64(padded)
            val json = com.google.gson.JsonParser.parseString(String(payloadBytes, Charsets.UTF_8)).asJsonObject
            if (json.has("exp") && !json.get("exp").isJsonNull) {
                val exp = json.get("exp").asLong
                exp <= nowEpochSeconds
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun decodeBase64(input: String): ByteArray {
        return try {
            java.util.Base64.getDecoder().decode(input)
        } catch (_: Throwable) {
            android.util.Base64.decode(input, android.util.Base64.DEFAULT)
        }
    }

    private data class SessionSnapshot(
        val id: Long,
        val name: String,
        val email: String,
        val phone: String? = null,
        val roleId: Long,
        val role: String? = null,
        val organizationId: Long? = null,
        val organizationName: String? = null,
        val organizationType: String? = null,
        val churchId: Long? = null,
        val dioceseId: Long? = null,
        val intermediateUnitId: Long? = null,
        val departmentId: Long? = null,
        val status: String = "ACTIVE",
        val permissions: List<String> = emptyList()
    )

    private val sessionGson = com.google.gson.Gson()

    internal fun serializeSession(user: User, permissions: Set<String>): String {
        val snap = SessionSnapshot(
            id = user.id,
            name = user.name,
            email = user.email,
            phone = user.phone,
            roleId = user.roleId ?: -1L,
            role = user.role,
            organizationId = user.organizationId,
            organizationName = user.organizationName,
            organizationType = user.organizationType,
            churchId = user.churchId,
            dioceseId = user.dioceseId,
            intermediateUnitId = user.intermediateUnitId,
            departmentId = user.departmentId,
            status = user.status,
            permissions = permissions.toList()
        )
        return sessionGson.toJson(snap)
    }

    internal fun deserializeSession(jsonStr: String): Pair<User, Set<String>>? {
        return try {
            val snap = sessionGson.fromJson(jsonStr, SessionSnapshot::class.java) ?: return null
            if (snap.id <= 0L || snap.roleId <= 0L) return null
            val user = User(
                id = snap.id,
                name = snap.name,
                email = snap.email,
                passwordHash = "", // Never stored
                phone = snap.phone,
                roleId = snap.roleId,
                role = snap.role,
                organizationId = snap.organizationId,
                organizationName = snap.organizationName,
                organizationType = snap.organizationType,
                churchId = snap.churchId,
                dioceseId = snap.dioceseId,
                intermediateUnitId = snap.intermediateUnitId,
                departmentId = snap.departmentId,
                status = snap.status
            )
            Pair(user, snap.permissions.filter { it.isNotBlank() }.toSet())
        } catch (_: Exception) {
            null
        }
    }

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
     * Core UI Authorization Logic aligned with the 4 SRS roles (ADMIN, CASHIER, CONTROLLER, MEMBER).
     * Note: UI visibility is usability only; backend enforces all permissions and revocations.
     */
    fun canPerform(role: UserRole, action: Action, resource: Resource): Boolean {
        return when (resource) {
            Resource.FINANCIALS -> when (role) {
                UserRole.ADMIN -> action in listOf(Action.READ, Action.APPROVE, Action.EXPORT, Action.CREATE, Action.UPDATE)
                UserRole.CASHIER -> action in listOf(Action.CREATE, Action.READ, Action.UPDATE, Action.EXPORT)
                UserRole.CONTROLLER -> action in listOf(Action.READ, Action.EXPORT, Action.AUDIT, Action.APPROVE)
                UserRole.MEMBER -> action == Action.READ
            }
            Resource.USERS -> when (role) {
                UserRole.ADMIN -> action in listOf(Action.CREATE, Action.READ, Action.UPDATE)
                else -> false
            }
            Resource.DIOCESE,
            Resource.CHURCH -> when (role) {
                UserRole.ADMIN -> action in listOf(Action.CREATE, Action.READ, Action.UPDATE)
                else -> action == Action.READ
            }
            Resource.AUDIT_LOGS -> when (role) {
                UserRole.CONTROLLER,
                UserRole.ADMIN -> action in listOf(Action.READ, Action.AUDIT)
                else -> false
            }
            Resource.REPORTING -> role != UserRole.MEMBER
            Resource.SYSTEM_CONFIG -> role == UserRole.ADMIN
        }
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

    fun isPatriarchateScope(user: User): Boolean {
        if (user.role?.let { UserRole.fromString(it) } == UserRole.MEMBER) return false
        return user.organizationType == com.example.orthodoxapp.data.model.OrganizationTypes.PATRIARCHATE ||
            (user.churchId == null && user.intermediateUnitId == null && user.dioceseId == null)
    }

    fun isWithinScope(
        user: User,
        targetChurchId: Long? = null,
        targetDioceseId: Long? = null,
        targetIntermediateUnitId: Long? = null,
        targetDepartmentId: Long? = null
    ): Boolean {
        val role = user.roleId?.let { getRoleFromId(it) }
            ?: user.role?.let { UserRole.fromString(it) }
            ?: return false

        if (isPatriarchateScope(user) && role != UserRole.MEMBER) return true

        if (user.departmentId != null && targetDepartmentId != null && user.departmentId != targetDepartmentId) {
            return false
        }

        if (role == UserRole.MEMBER || user.churchId != null) {
            return user.churchId != null && user.churchId == targetChurchId
        }
        if (user.intermediateUnitId != null) {
            return user.intermediateUnitId == targetIntermediateUnitId
        }
        if (user.dioceseId != null) {
            return user.dioceseId == targetDioceseId
        }
        return false
    }

    fun getRoleFromId(id: Long): UserRole? {
        return when (id) {
            1L, 8L -> UserRole.ADMIN
            2L -> UserRole.CASHIER
            3L, 5L -> UserRole.CONTROLLER
            4L, 7L -> UserRole.MEMBER
            else -> null
        }
    }
}
