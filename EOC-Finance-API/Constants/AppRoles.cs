namespace EOC.Finance.API.Constants;

/// <summary>
/// Canonical ecclesiastical role names shared across API policies, JWT claims, and Android client.
/// </summary>
public static class AppRoles
{
    public const string SynodAdmin = "SYNOD_ADMIN";
    public const string DioceseAdmin = "DIOCESE_ADMIN";
    public const string ChurchAdmin = "CHURCH_ADMIN";
    public const string Treasurer = "TREASURER";
    public const string Approver = "APPROVER";
    public const string Auditor = "AUDITOR";
    public const string Member = "MEMBER";

    /// <summary>
    /// Roles permitted to read church-wide/scoped income, expenses, and financial totals.
    /// Excludes MEMBER so members cannot read other people's financial records.
    /// </summary>
    public const string FinancialReadRoles = $"{SynodAdmin},{DioceseAdmin},{ChurchAdmin},{Treasurer},{Approver},{Auditor}";

    /// <summary>
    /// Roles permitted to query contribution endpoints (members are further restricted to own records).
    /// </summary>
    public const string ContributionReadRoles = $"{FinancialReadRoles},{Member}";

    public const string CreatorRoles = $"{Treasurer},{ChurchAdmin},{SynodAdmin}";
    public const string ApproverRoles = $"{Approver},{ChurchAdmin},{DioceseAdmin},{SynodAdmin}";

    public static bool IsFinancialStaff(string? role) => role is
        SynodAdmin or DioceseAdmin or ChurchAdmin or Treasurer or Approver or Auditor;

    public static bool IsCreatorRole(string? role) => role is
        Treasurer or ChurchAdmin or SynodAdmin;

    public static bool IsApproverRole(string? role) => role is
        Approver or ChurchAdmin or DioceseAdmin or SynodAdmin;

    public static string FromRoleId(long roleId) => roleId switch
    {
        1 => SynodAdmin,
        2 => DioceseAdmin,
        3 => ChurchAdmin,
        4 => Treasurer,
        5 => Approver,
        6 => Auditor,
        _ => Member
    };

    public static bool IsKnownRole(string? role) => role is
        SynodAdmin or DioceseAdmin or ChurchAdmin or Treasurer or Approver or Auditor or Member;
}
