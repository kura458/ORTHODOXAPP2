namespace EOC.Finance.API.Constants;

/// <summary>
/// Centralized permission identifiers for fine-grained RBAC and separation of duties.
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
    public const string ApproveTransactions = "APPROVE_TRANSACTIONS";
    public const string RejectTransactions = "REJECT_TRANSACTIONS";
    public const string AuditFinances = "AUDIT_FINANCES";
    public const string ViewAuditLogs = "VIEW_AUDIT_LOGS";
    public const string ManageBudgets = "MANAGE_BUDGETS";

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
        ApproveTransactions,
        RejectTransactions,
        AuditFinances,
        ViewAuditLogs,
        ManageBudgets
    };

    public static bool IsKnownPermission(string? permission) =>
        !string.IsNullOrWhiteSpace(permission) && All.Contains(permission);

    /// <summary>
    /// Baseline permissions per canonical role.
    /// Important rules:
    /// - No role automatically grants every possible permission.
    /// - Approval and auditing remain separate permissions.
    /// - FINANCIAL_CONTROLLER receives neither APPROVE_TRANSACTIONS nor AUDIT_FINANCES by default;
    ///   each must be explicitly assigned to preserve separation of duties.
    /// </summary>
    public static IReadOnlySet<string> GetDefaultPermissionsForRole(string? role) => role switch
    {
        AppRoles.SynodAdmin => new HashSet<string>(StringComparer.Ordinal)
        {
            ManageOrganization,
            ManageUsers,
            ManageDepartments,
            ViewFinancialRecords,
            ViewFinancialReports,
            ViewAuditLogs,
            ManageBudgets
        },
        AppRoles.DioceseAdmin => new HashSet<string>(StringComparer.Ordinal)
        {
            ManageOrganization,
            ManageUsers,
            ManageDepartments,
            ViewFinancialRecords,
            ViewFinancialReports,
            ApproveTransactions,
            RejectTransactions,
            ViewAuditLogs,
            ManageBudgets
        },
        AppRoles.IntermediateUnitAdmin => new HashSet<string>(StringComparer.Ordinal)
        {
            ManageOrganization,
            ManageUsers,
            ManageDepartments,
            ViewFinancialRecords,
            ViewFinancialReports,
            ApproveTransactions,
            RejectTransactions,
            ViewAuditLogs
        },
        AppRoles.ChurchAdmin => new HashSet<string>(StringComparer.Ordinal)
        {
            ManageUsers,
            ManageDepartments,
            ViewFinancialRecords,
            ViewFinancialReports,
            ApproveTransactions,
            RejectTransactions,
            ViewAuditLogs,
            ManageBudgets
        },
        AppRoles.Treasurer => new HashSet<string>(StringComparer.Ordinal)
        {
            RecordIncome,
            RecordExpense,
            EditFinancialRecords,
            ViewFinancialRecords,
            ViewFinancialReports,
            ManageBudgets
        },
        AppRoles.FinancialController => new HashSet<string>(StringComparer.Ordinal)
        {
            ViewFinancialRecords,
            ViewFinancialReports,
            ApproveTransactions,
            RejectTransactions,
            ViewAuditLogs
        },
        AppRoles.Member => new HashSet<string>(StringComparer.Ordinal),
        _ => new HashSet<string>(StringComparer.Ordinal)
    };
}
