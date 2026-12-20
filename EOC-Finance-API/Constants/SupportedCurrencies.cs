namespace EOC.Finance.API.Constants;

/// <summary>
/// Canonical currency codes supported by the EOTC financial platform.
/// </summary>
public static class SupportedCurrencies
{
    public const string Etb = "ETB";
    public const string Usd = "USD";
    public const string Eur = "EUR";
    public const string Gbp = "GBP";

    public static bool IsSupported(string? currencyCode) =>
        Normalize(currencyCode) is Etb or Usd or Eur or Gbp;

    public static string Normalize(string? currencyCode) =>
        (currencyCode ?? string.Empty).Trim().ToUpperInvariant();
}
