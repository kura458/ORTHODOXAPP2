namespace EOC.Finance.API.Constants;

/// <summary>
/// Canonical transaction workflow status values shared across controllers, models, and queries.
/// </summary>
public static class TransactionStatuses
{
    public const string Draft = "DRAFT";
    public const string Submitted = "SUBMITTED";
    public const string Approved = "APPROVED";
    public const string Rejected = "REJECTED";
}
