namespace EOC.Finance.API.Constants;

/// <summary>
/// Canonical 7-role ecclesiastical RBAC constants shared across API policies, JWT claims, and Android client.
/// </summary>
public static class AppRoles
{
    public const string SynodAdmin = "SYNOD_ADMIN";
    public const string DioceseAdmin = "DIOCESE_ADMIN";
    public const string IntermediateUnitAdmin = "INTERMEDIATE_UNIT_ADMIN";
    public const string ChurchAdmin = "CHURCH_ADMIN";
    public const string Treasurer = "TREASURER";
    public const string FinancialController = "FINANCIAL_CONTROLLER";
    public const string Member = "MEMBER";

    /// <summary>
    /// Roles permitted to read church-wide/scoped income, expenses, and financial totals.
    /// Excludes MEMBER so members cannot read other people's financial records.
    /// </summary>
    public const string FinancialReadRoles =
        $"{SynodAdmin},{DioceseAdmin},{IntermediateUnitAdmin},{ChurchAdmin},{Treasurer},{FinancialController}";

    /// <summary>
    /// Roles permitted to query contribution endpoints (members are further restricted to own records).
    /// </summary>
    public const string ContributionReadRoles = $"{FinancialReadRoles},{Member}";

    public const string CreatorRoles = $"{Treasurer},{ChurchAdmin},{SynodAdmin}";
    public const string ApproverRoles = $"{FinancialController},{ChurchAdmin},{IntermediateUnitAdmin},{DioceseAdmin},{SynodAdmin}";
    public const string AuditReadRoles = $"{FinancialController},{ChurchAdmin},{IntermediateUnitAdmin},{DioceseAdmin},{SynodAdmin}";

    public static bool IsFinancialStaff(string? role) => role is
        SynodAdmin or DioceseAdmin or IntermediateUnitAdmin or ChurchAdmin or Treasurer or FinancialController;

    public static bool IsCreatorRole(string? role) => role is
        Treasurer or ChurchAdmin or SynodAdmin;

    public static bool IsApproverRole(string? role) => role is
        FinancialController or ChurchAdmin or IntermediateUnitAdmin or DioceseAdmin or SynodAdmin;

    /// <summary>
    /// Resolves a canonical role ID to its role name, returning null for unknown IDs (fail-closed).
    /// </summary>
    public static string? FromRoleId(long roleId) => roleId switch
    {
        1 => SynodAdmin,
        2 => DioceseAdmin,
        3 => ChurchAdmin,
        4 => Treasurer,
        5 => FinancialController,
        7 => Member,
        8 => IntermediateUnitAdmin,
        _ => null
    };

    public static bool TryFromRoleId(long roleId, out string? role)
    {
        role = FromRoleId(roleId);
        return role != null;
    }

    public static bool IsKnownRole(string? role) => role is
        SynodAdmin or DioceseAdmin or IntermediateUnitAdmin or ChurchAdmin or Treasurer or FinancialController or Member;
}
