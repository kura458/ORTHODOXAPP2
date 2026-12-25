package com.example.orthodoxapp

import com.example.orthodoxapp.data.model.OrganizationTypes
import com.example.orthodoxapp.data.model.User
import com.example.orthodoxapp.data.network.UserDto
import com.example.orthodoxapp.data.repository.FinanceRepository
import com.example.orthodoxapp.security.SecurityManager
import com.example.orthodoxapp.utils.AppPermissions
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class AuthSessionAndErrorUnitTest {

    @After
    fun tearDown() {
        SecurityManager.logout()
    }

    private fun buildJwtWithExp(expEpochSeconds: Long): String {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"10","exp":$expEpochSeconds}""".toByteArray())
        return "$header.$payload.sig"
    }

    @Test
    fun test01_successfulAuthenticate_storesUserPermissionsAndOrgScope() {
        val dto = UserDto(
            id = 10L,
            name = "Abebe",
            email = "abebe@eoc.et",
            phone = "0911223344",
            roleId = 3L,
            roleName = "CONTROLLER",
            organizationId = 6L,
            organizationName = "Bole Medhanealem",
            organizationType = OrganizationTypes.LOCAL_CHURCH,
            churchId = 1L,
            dioceseId = 1L,
            permissions = listOf(AppPermissions.VERIFY_TRANSACTIONS, AppPermissions.VIEW_AUDIT_LOGS)
        )
        val user = dto.toUserEntity()
        val token = buildJwtWithExp((System.currentTimeMillis() / 1000L) + 3600)

        SecurityManager.authenticate(user, token, dto.permissions)

        assertTrue(SecurityManager.isTokenValid())
        assertTrue(SecurityManager.hasPermission(AppPermissions.VERIFY_TRANSACTIONS))
        assertTrue(SecurityManager.hasPermission(AppPermissions.VIEW_AUDIT_LOGS))
        assertEquals(6L, SecurityManager.getAuthenticatedUser()?.organizationId)
        assertEquals(OrganizationTypes.LOCAL_CHURCH, SecurityManager.getAuthenticatedUser()?.organizationType)
    }

    @Test
    fun test02_loginPendingVerification403_displaysCorrectMessage() {
        val msg = FinanceRepository.parseAuthErrorMessage(
            403,
            """{"code":"PENDING_VERIFICATION","message":"Your account is pending Local Church verification."}"""
        )
        assertTrue(msg.contains("pending Local Church verification", ignoreCase = true))
    }

    @Test
    fun test03_loginRejected403_displaysCorrectMessage() {
        val msg = FinanceRepository.parseAuthErrorMessage(
            403,
            """{"code":"REGISTRATION_REJECTED","message":"Your registration was rejected: Unknown parishioner"}"""
        )
        assertTrue(msg.contains("rejected", ignoreCase = true))
        assertTrue(msg.contains("Unknown parishioner"))
    }

    @Test
    fun test04_http401_isHandledSafely() {
        val msg = FinanceRepository.parseAuthErrorMessage(401, null)
        assertEquals("Invalid email or password.", msg)
    }

    @Test
    fun test05_http403UnknownOrMalformed_usesSafeFallback() {
        val msg = FinanceRepository.parseAuthErrorMessage(403, "not-json")
        assertEquals("You do not have permission to perform this action.", msg)
    }

    @Test
    fun test06_appRestart_restoresValidSession() {
        val user = User(
            id = 12L,
            name = "Diocese Admin",
            email = "diocese@eoc.et",
            passwordHash = "",
            roleId = 1L,
            role = "ADMIN",
            organizationId = 2L,
            organizationName = "Addis Ababa Diocese",
            organizationType = OrganizationTypes.DIOCESE,
            dioceseId = 1L
        )
        val perms = setOf(AppPermissions.MANAGE_USERS, AppPermissions.APPROVE_TRANSACTIONS)
        val json = SecurityManager.serializeSession(user, perms)
        val now = 1_700_000_000L
        val validToken = buildJwtWithExp(now + 3600)

        SecurityManager.logout()
        val restored = SecurityManager.restoreSession(validToken, json, nowEpochSeconds = now)

        assertTrue(restored)
        assertTrue(SecurityManager.isTokenValid(now))
        assertEquals(12L, SecurityManager.getAuthenticatedUser()?.id)
    }

    @Test
    fun test07_appRestart_handlesIncompleteSessionSafely() {
        val now = 1_700_000_000L
        val validToken = buildJwtWithExp(now + 3600)

        // Missing session metadata JSON
        assertFalse(SecurityManager.restoreSession(validToken, null, nowEpochSeconds = now))
        assertFalse(SecurityManager.isTokenValid(now))
        assertNull(SecurityManager.getAuthenticatedUser())

        // Corrupt JSON
        assertFalse(SecurityManager.restoreSession(validToken, "{bad", nowEpochSeconds = now))
        assertFalse(SecurityManager.isTokenValid(now))
    }

    @Test
    fun test08_logout_clearsEntireSession() {
        val user = User(id = 5L, name = "Cashier", email = "c@eoc.et", passwordHash = "", roleId = 2L, role = "CASHIER")
        val token = buildJwtWithExp((System.currentTimeMillis() / 1000L) + 3600)
        SecurityManager.authenticate(user, token, listOf(AppPermissions.RECORD_INCOME))

        SecurityManager.logout()

        assertFalse(SecurityManager.isTokenValid())
        assertNull(SecurityManager.getAuthenticatedUser())
        assertNull(SecurityManager.getAuthToken())
        assertTrue(SecurityManager.getPermissions().isEmpty())
    }

    @Test
    fun test09_expiredToken_failsValidationAndDoesNotRestore() {
        val user = User(id = 5L, name = "Admin", email = "a@eoc.et", passwordHash = "", roleId = 1L, role = "ADMIN")
        val json = SecurityManager.serializeSession(user, setOf(AppPermissions.MANAGE_USERS))
        val now = 1_700_000_000L
        val expiredToken = buildJwtWithExp(now - 60)

        assertFalse(SecurityManager.restoreSession(expiredToken, json, nowEpochSeconds = now))
        assertFalse(SecurityManager.isTokenValid(now))
        assertNull(SecurityManager.getAuthenticatedUser())
    }

    @Test
    fun test10_permissionsAndOrgScope_remainConsistentAfterRestoration() {
        val user = User(
            id = 20L,
            name = "Woreda Admin",
            email = "wreda@eoc.et",
            passwordHash = "",
            roleId = 1L,
            role = "ADMIN",
            organizationId = 4L,
            organizationName = "Bole Wereda Betekihinet",
            organizationType = OrganizationTypes.WOREDA,
            dioceseId = 1L,
            intermediateUnitId = 1L
        )
        val perms = setOf(AppPermissions.MANAGE_USERS, AppPermissions.VIEW_FINANCIAL_REPORTS)
        val json = SecurityManager.serializeSession(user, perms)
        val now = 1_700_000_000L
        val token = buildJwtWithExp(now + 3600)

        assertTrue(SecurityManager.restoreSession(token, json, nowEpochSeconds = now))
        val restoredUser = SecurityManager.getAuthenticatedUser()
        assertNotNull(restoredUser)
        assertEquals(4L, restoredUser?.organizationId)
        assertEquals("Bole Wereda Betekihinet", restoredUser?.organizationName)
        assertEquals(OrganizationTypes.WOREDA, restoredUser?.organizationType)
        assertTrue(SecurityManager.hasPermission(AppPermissions.MANAGE_USERS))
        assertTrue(SecurityManager.hasPermission(AppPermissions.VIEW_FINANCIAL_REPORTS))
    }
}
