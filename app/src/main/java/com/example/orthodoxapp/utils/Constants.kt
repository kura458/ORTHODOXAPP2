package com.example.orthodoxapp.utils

/**
 * Shared client-side constants.
 * Note: API base URL is configured per build variant via BuildConfig.API_BASE_URL.
 */
object Constants {
    const val DATABASE_NAME = "orthodox_database"

    // Canonical SRS 4 Role IDs matching backend AppRoles.cs
    const val ROLE_ADMIN = 1L
    const val ROLE_CASHIER = 2L
    const val ROLE_CONTROLLER = 3L
    const val ROLE_MEMBER = 4L

    // Legacy IDs kept for backward-compatible local mapping
    const val ROLE_SYNOD_ADMIN = 1L
    const val ROLE_DIOCESE_ADMIN = 1L
    const val ROLE_INTERMEDIATE_UNIT_ADMIN = 1L
    const val ROLE_CHURCH_ADMIN = 1L
    const val ROLE_TREASURER = 2L
    const val ROLE_FINANCIAL_CONTROLLER = 3L
}

/**
 * Centralized permission identifiers matching backend AppPermissions.cs.
 */
object AppPermissions {
    const val MANAGE_ORGANIZATION = "MANAGE_ORGANIZATION"
    const val MANAGE_USERS = "MANAGE_USERS"
    const val MANAGE_DEPARTMENTS = "MANAGE_DEPARTMENTS"
    const val RECORD_INCOME = "RECORD_INCOME"
    const val RECORD_EXPENSE = "RECORD_EXPENSE"
    const val EDIT_FINANCIAL_RECORDS = "EDIT_FINANCIAL_RECORDS"
    const val VIEW_FINANCIAL_RECORDS = "VIEW_FINANCIAL_RECORDS"
    const val VIEW_FINANCIAL_REPORTS = "VIEW_FINANCIAL_REPORTS"
    const val VERIFY_TRANSACTIONS = "VERIFY_TRANSACTIONS"
    const val RETURN_FOR_CORRECTION = "RETURN_FOR_CORRECTION"
    const val APPROVE_TRANSACTIONS = "APPROVE_TRANSACTIONS"
    const val REJECT_TRANSACTIONS = "REJECT_TRANSACTIONS"
    const val AUDIT_FINANCES = "AUDIT_FINANCES"
    const val VIEW_AUDIT_LOGS = "VIEW_AUDIT_LOGS"
    const val MANAGE_BUDGETS = "MANAGE_BUDGETS"
    const val MANAGE_APPROVAL_POLICIES = "MANAGE_APPROVAL_POLICIES"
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
