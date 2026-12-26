using System.ComponentModel.DataAnnotations;
using System.ComponentModel.DataAnnotations.Schema;

namespace EOC.Finance.API.Models;

public class MemberContribution
{
    [Key]
    public long Id { get; set; }

    [Required]
    public long ChurchId { get; set; }

    [ForeignKey("ChurchId")]
    public Church? Church { get; set; }

    public long? OrganizationId { get; set; }

    [ForeignKey("OrganizationId")]
    public Organization? Organization { get; set; }

    [Required]
    public long MemberId { get; set; }

    [ForeignKey("MemberId")]
    public User? Member { get; set; }

    [Required]
    [Column(TypeName = "decimal(18,2)")]
    [Range(0.01, double.MaxValue, ErrorMessage = "Amount must be a positive number.")]
    public decimal Amount { get; set; }

    [Required]
    public string Currency { get; set; } = "ETB";

    [Required]
    public string Category { get; set; } = "Tithe";

    [Required]
    public DateTime Date { get; set; } = DateTime.UtcNow;

    [Required]
    public string Status { get; set; } = "SUBMITTED";

    public long CreatedBy { get; set; }

    [ForeignKey("CreatedBy")]
    public User? Creator { get; set; }

    public long? VerifiedBy { get; set; }

    [ForeignKey("VerifiedBy")]
    public User? Verifier { get; set; }

    public DateTime? VerifiedAtUtc { get; set; }

    public long? ApprovedBy { get; set; }

    [ForeignKey("ApprovedBy")]
    public User? Approver { get; set; }

    public string? ReferenceNumber { get; set; }

    public string? Notes { get; set; }

    public string? RejectionReason { get; set; }

    [MaxLength(64)]
    public string? ClientTransactionId { get; set; }

    [Timestamp]
    public byte[]? RowVersion { get; set; }
}
