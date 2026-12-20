namespace EOC.Finance.API.Constants;

/// <summary>
/// Canonical ecclesiastical role names shared across API policies, JWT claims, and Android client.
/// </summary>
public static class AppRoles
{
    public const string SynodAdmin = "SYNOD_ADMIN";
    public const string DioceseAdmin = "DIOCESE_ADMIN";
    public const string IntermediateUnitAdmin = "INTERMEDIATE_UNIT_ADMIN";
    public const string ChurchAdmin = "CHURCH_ADMIN";
    public const string DepartmentManager = "DEPARTMENT_MANAGER";
    public const string Treasurer = "TREASURER";
    public const string Approver = "APPROVER";
    public const string Auditor = "AUDITOR";
    public const string Member = "MEMBER";

    /// <summary>
    /// Roles permitted to read church-wide/scoped income, expenses, and financial totals.
    /// Excludes MEMBER so members cannot read other people's financial records.
    /// </summary>
    public const string FinancialReadRoles =
        $"{SynodAdmin},{DioceseAdmin},{IntermediateUnitAdmin},{ChurchAdmin},{DepartmentManager},{Treasurer},{Approver},{Auditor}";

    /// <summary>
    /// Roles permitted to query contribution endpoints (members are further restricted to own records).
    /// </summary>
    public const string ContributionReadRoles = $"{FinancialReadRoles},{Member}";

    public const string CreatorRoles = $"{Treasurer},{ChurchAdmin},{DepartmentManager},{SynodAdmin}";
    public const string ApproverRoles = $"{Approver},{ChurchAdmin},{IntermediateUnitAdmin},{DioceseAdmin},{SynodAdmin}";

    public static bool IsFinancialStaff(string? role) => role is
        SynodAdmin or DioceseAdmin or IntermediateUnitAdmin or ChurchAdmin or DepartmentManager or Treasurer or Approver or Auditor;

    public static bool IsCreatorRole(string? role) => role is
        Treasurer or ChurchAdmin or DepartmentManager or SynodAdmin;

    public static bool IsApproverRole(string? role) => role is
        Approver or ChurchAdmin or IntermediateUnitAdmin or DioceseAdmin or SynodAdmin;

    public static string FromRoleId(long roleId) => roleId switch
    {
        1 => SynodAdmin,
        2 => DioceseAdmin,
        3 => ChurchAdmin,
        4 => Treasurer,
        5 => Approver,
        6 => Auditor,
        8 => IntermediateUnitAdmin,
        9 => DepartmentManager,
        _ => Member
    };

    public static bool IsKnownRole(string? role) => role is
        SynodAdmin or DioceseAdmin or IntermediateUnitAdmin or ChurchAdmin or DepartmentManager or Treasurer or Approver or Auditor or Member;
}
