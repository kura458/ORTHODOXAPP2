namespace EOC.Finance.API.Constants;

/// <summary>
/// Canonical SRS RBAC roles (Sec 3):
/// 3 staff roles (ADMIN, CASHIER, CONTROLLER) scoped by OrganizationId/OrganizationType across
/// the 4 hierarchy levels (PATRIARCHATE, DIOCESE, WOREDA, LOCAL_CHURCH), plus MEMBER.
/// </summary>
public static class AppRoles
{
    public const string Admin = "ADMIN";
    public const string Cashier = "CASHIER";
    public const string Controller = "CONTROLLER";
    public const string Member = "MEMBER";

    // Legacy role constants kept as internal aliases for migration/normalization only.
    public const string LegacySynodAdmin = "SYNOD_ADMIN";
    public const string LegacyDioceseAdmin = "DIOCESE_ADMIN";
    public const string LegacyIntermediateUnitAdmin = "INTERMEDIATE_UNIT_ADMIN";
    public const string LegacyChurchAdmin = "CHURCH_ADMIN";
    public const string LegacyTreasurer = "TREASURER";
    public const string LegacyFinancialController = "FINANCIAL_CONTROLLER";

    // Backward-compatible aliases pointing to canonical SRS roles where controllers/policies reference them.
    public const string SynodAdmin = Admin;
    public const string DioceseAdmin = Admin;
    public const string IntermediateUnitAdmin = Admin;
    public const string ChurchAdmin = Admin;
    public const string Treasurer = Cashier;
    public const string FinancialController = Controller;

    /// <summary>
    /// Roles permitted to read scoped income, expenses, and financial totals.
    /// Excludes MEMBER so members cannot read other people's financial records.
    /// </summary>
    public const string FinancialReadRoles = $"{Admin},{Cashier},{Controller}";

    /// <summary>
    /// Roles permitted to query contribution endpoints (members are further restricted to own records).
    /// </summary>
    public const string ContributionReadRoles = $"{FinancialReadRoles},{Member}";

    public const string CreatorRoles = $"{Cashier},{Admin}";
    public const string VerifierRoles = $"{Controller},{Admin}";
    public const string ApproverRoles = $"{Admin},{Controller}";
    public const string AuditReadRoles = $"{Controller},{Admin}";

    public static string? NormalizeRole(string? role) => role?.Trim().ToUpperInvariant() switch
    {
        Admin or LegacySynodAdmin or LegacyDioceseAdmin or LegacyIntermediateUnitAdmin or LegacyChurchAdmin => Admin,
        Cashier or LegacyTreasurer => Cashier,
        Controller or LegacyFinancialController or "AUDITOR" => Controller,
        Member => Member,
        _ => null
    };

    public static bool IsFinancialStaff(string? role) => NormalizeRole(role) is Admin or Cashier or Controller;

    public static bool IsCreatorRole(string? role) => NormalizeRole(role) is Cashier or Admin;

    public static bool IsVerifierRole(string? role) => NormalizeRole(role) is Controller or Admin;

    public static bool IsApproverRole(string? role) => NormalizeRole(role) is Admin or Controller;

    /// <summary>
    /// Resolves a canonical role ID to its SRS role name, returning null for unknown IDs (fail-closed).
    /// 1=ADMIN, 2=CASHIER, 3=CONTROLLER, 4=MEMBER. Legacy IDs (5,7,8) map during migration.
    /// </summary>
    public static string? FromRoleId(long roleId) => roleId switch
    {
        1 => Admin,
        2 => Cashier,
        3 => Controller,
        4 => Member,
        5 => Controller,
        7 => Member,
        8 => Admin,
        _ => null
    };

    public static long ToRoleId(string? role) => NormalizeRole(role) switch
    {
        Admin => 1,
        Cashier => 2,
        Controller => 3,
        Member => 4,
        _ => 4
    };

    public static bool TryFromRoleId(long roleId, out string? role)
    {
        role = FromRoleId(roleId);
        return role != null;
    }

    public static bool IsKnownRole(string? role) => NormalizeRole(role) != null;
}
