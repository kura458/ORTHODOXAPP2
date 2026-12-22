using System.ComponentModel.DataAnnotations;
using System.ComponentModel.DataAnnotations.Schema;

namespace EOC.Finance.API.Models;

/// <summary>
/// Explicit per-user permission grant or revocation override.
/// Evaluated on each protected operation so permission revocations take effect immediately.
/// </summary>
public class UserPermission
{
    [Key]
    public long Id { get; set; }

    public long UserId { get; set; }
    [ForeignKey(nameof(UserId))]
    public User? User { get; set; }

    [Required]
    [MaxLength(64)]
    public string Permission { get; set; } = string.Empty;

    public bool IsGranted { get; set; }

    public long? GrantedByUserId { get; set; }

    public DateTime UpdatedAtUtc { get; set; } = DateTime.UtcNow;
}
