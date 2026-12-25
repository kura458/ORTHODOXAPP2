namespace EOC.Finance.API.Constants;

/// <summary>
/// Centralized permission identifiers for fine-grained RBAC and separation of duties (SRS Sec 3 & FR-05).
/// </summary>
public static class AppPermissions
{
    public const string ManageOrganization = "MANAGE_ORGANIZATION";
    public const string ManageUsers = "MANAGE_USERS";
    public const string ManageDepartments = "MANAGE_DEPARTMENTS";
    public const string RecordIncome = "RECORD_INCOME";
    public const string RecordExpense = "RECORD_EXPENSE";
    public const string EditFinancialRecords = "EDIT_FINANCIAL_RECORDS";
    public const string ViewFinancialRecords = "VIEW_FINANCIAL_RECORDS";
    public const string ViewFinancialReports = "VIEW_FINANCIAL_REPORTS";
    public const string VerifyTransactions = "VERIFY_TRANSACTIONS";
    public const string ReturnForCorrection = "RETURN_FOR_CORRECTION";
    public const string ApproveTransactions = "APPROVE_TRANSACTIONS";
    public const string RejectTransactions = "REJECT_TRANSACTIONS";
    public const string AuditFinances = "AUDIT_FINANCES";
    public const string ViewAuditLogs = "VIEW_AUDIT_LOGS";
    public const string ManageBudgets = "MANAGE_BUDGETS";
    public const string ManageApprovalPolicies = "MANAGE_APPROVAL_POLICIES";
    public const string RecordInKindDonation = "RECORD_IN_KIND_DONATION";
    public const string InitiateFundTransfer = "INITIATE_FUND_TRANSFER";
    public const string ConfirmFundTransfer = "CONFIRM_FUND_TRANSFER";

    public static readonly IReadOnlySet<string> All = new HashSet<string>(StringComparer.Ordinal)
    {
        ManageOrganization,
        ManageUsers,
        ManageDepartments,
        RecordIncome,
        RecordExpense,
        EditFinancialRecords,
        ViewFinancialRecords,
        ViewFinancialReports,
        VerifyTransactions,
        ReturnForCorrection,
        ApproveTransactions,
        RejectTransactions,
        AuditFinances,
        ViewAuditLogs,
        ManageBudgets,
        ManageApprovalPolicies,
        RecordInKindDonation,
        InitiateFundTransfer,
        ConfirmFundTransfer
    };

    public static bool IsKnownPermission(string? permission) =>
        !string.IsNullOrWhiteSpace(permission) && All.Contains(permission);

    /// <summary>
    /// Baseline permissions per canonical SRS role (Role + Organization Scope + Permission):
    /// - ADMIN: Manages org/users, final approval (per policy), budgets, policy config.
    /// - CASHIER: Records contributions, income, expenses, in-kind donations, fund transfers.
    /// - CONTROLLER: Verifies transactions/evidence, returns for correction, audits & reports.
    /// - MEMBER: Own contributions & receipts only.
    /// </summary>
    public static IReadOnlySet<string> GetDefaultPermissionsForRole(string? role) =>
        AppRoles.NormalizeRole(role) switch
        {
            AppRoles.Admin => new HashSet<string>(StringComparer.Ordinal)
            {
                ManageOrganization,
                ManageUsers,
                ManageDepartments,
                ViewFinancialRecords,
                ViewFinancialReports,
                ApproveTransactions,
                RejectTransactions,
                ReturnForCorrection,
                ViewAuditLogs,
                ManageBudgets,
                ManageApprovalPolicies,
                ConfirmFundTransfer
            },
            AppRoles.Cashier => new HashSet<string>(StringComparer.Ordinal)
            {
                RecordIncome,
                RecordExpense,
                EditFinancialRecords,
                ViewFinancialRecords,
                ViewFinancialReports,
                ManageBudgets,
                RecordInKindDonation,
                InitiateFundTransfer
            },
            AppRoles.Controller => new HashSet<string>(StringComparer.Ordinal)
            {
                ViewFinancialRecords,
                ViewFinancialReports,
                VerifyTransactions,
                ApproveTransactions,
                RejectTransactions,
                ReturnForCorrection,
                AuditFinances,
                ViewAuditLogs
            },
            AppRoles.Member => new HashSet<string>(StringComparer.Ordinal),
            _ => new HashSet<string>(StringComparer.Ordinal)
        };
}
