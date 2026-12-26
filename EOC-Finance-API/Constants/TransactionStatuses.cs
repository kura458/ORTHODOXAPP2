namespace EOC.Finance.API.Constants;

/// <summary>
/// Canonical transaction workflow status values shared across controllers, models, and queries.
/// </summary>
public static class TransactionStatuses
{
    public const string Draft = "DRAFT";
    public const string Submitted = "SUBMITTED";
    public const string Pending = "PENDING";
    public const string Verified = "VERIFIED";
    public const string Approved = "APPROVED";
    public const string Rejected = "REJECTED";
    public const string Returned = "RETURNED";
    public const string Paid = "PAID";
    public const string Cancelled = "CANCELLED";

    public static bool IsReviewable(string? status) =>
        string.Equals(status, Submitted, StringComparison.OrdinalIgnoreCase) ||
        string.Equals(status, Pending, StringComparison.OrdinalIgnoreCase) ||
        string.Equals(status, Verified, StringComparison.OrdinalIgnoreCase);
}
