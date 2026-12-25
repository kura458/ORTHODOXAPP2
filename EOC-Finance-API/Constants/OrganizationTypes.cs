using System.ComponentModel.DataAnnotations;
using System.ComponentModel.DataAnnotations.Schema;

namespace EOC.Finance.API.Constants;

public static class OrganizationTypes
{
    public const string Patriarchate = "PATRIARCHATE";
    public const string Diocese = "DIOCESE";
    public const string Woreda = "WOREDA";
    public const string LocalChurch = "LOCAL_CHURCH";

    public static readonly IReadOnlyList<string> OrderedLevels = new[]
    {
        Patriarchate,
        Diocese,
        Woreda,
        LocalChurch
    };

    public static bool IsValid(string? type) => type is
        Patriarchate or Diocese or Woreda or LocalChurch;

    public static int LevelRank(string? type) => type switch
    {
        Patriarchate => 1,
        Diocese => 2,
        Woreda => 3,
        LocalChurch => 4,
        _ => 99
    };

    public static string? ExpectedParentType(string? type) => type switch
    {
        Patriarchate => null,
        Diocese => Patriarchate,
        Woreda => Diocese,
        LocalChurch => Woreda,
        _ => null
    };
}
