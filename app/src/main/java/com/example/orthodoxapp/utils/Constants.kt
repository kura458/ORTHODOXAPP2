package com.example.orthodoxapp.utils

/**
 * Shared client-side constants.
 * Note: API base URL is configured per build variant via BuildConfig.API_BASE_URL.
 */
object Constants {
    const val DATABASE_NAME = "orthodox_database"

    // Canonical Role IDs matching backend AppRoles.cs
    const val ROLE_SYNOD_ADMIN = 1L
    const val ROLE_DIOCESE_ADMIN = 2L
    const val ROLE_CHURCH_ADMIN = 3L
    const val ROLE_TREASURER = 4L
    const val ROLE_APPROVER = 5L
    const val ROLE_AUDITOR = 6L
    const val ROLE_MEMBER = 7L
}

/**
 * Canonical transaction workflow statuses matching backend TransactionStatuses.cs.
 */
object TransactionStatus {
    const val DRAFT = "DRAFT"
    const val SUBMITTED = "SUBMITTED"
    const val APPROVED = "APPROVED"
    const val REJECTED = "REJECTED"
}
