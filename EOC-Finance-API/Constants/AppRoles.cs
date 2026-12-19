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

    public const string CreatorRoles = $"{Treasurer},{ChurchAdmin},{SynodAdmin}";
    public const string ApproverRoles = $"{Approver},{ChurchAdmin},{DioceseAdmin},{SynodAdmin}";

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
