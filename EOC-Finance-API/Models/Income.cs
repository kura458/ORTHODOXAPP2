using System;
using System.ComponentModel.DataAnnotations;
using System.ComponentModel.DataAnnotations.Schema;

namespace EOC.Finance.API.Models
{
    public class Income
    {
        [Key]
        public long Id { get; set; }

        [Required]
        [Column(TypeName = "decimal(18,2)")]
        [Range(0.01, double.MaxValue, ErrorMessage = "Amount must be a positive number.")]
        public decimal Amount { get; set; }

        [Required]
        public string Currency { get; set; } = "ETB";

        [Column(TypeName = "decimal(18,2)")]
        public decimal? OriginalAmount { get; set; }

        public string? OriginalCurrency { get; set; } = "ETB";

        [Required]
        public string Source { get; set; } = string.Empty;

        [Required]
        public string Category { get; set; } = "Tithe"; // Tithe, Donation, Offering, Asset Sale

        [Required]
        public DateTime Date { get; set; } = DateTime.UtcNow;

        [Required]
        public string Status { get; set; } = "SUBMITTED"; // Draft, Submitted, Approved, Rejected

        public long? ChurchId { get; set; }

        [ForeignKey("ChurchId")]
        public Church? Church { get; set; }

        public long? OrganizationId { get; set; }

        [ForeignKey("OrganizationId")]
        public Organization? Organization { get; set; }

        public long? DepartmentId { get; set; }

        [ForeignKey("DepartmentId")]
        public ChurchDepartment? Department { get; set; }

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

        public string? Description { get; set; }

        public string? PaymentMethod { get; set; } = "Cash";

        public string? ReferenceNumber { get; set; }

        [MaxLength(64)]
        public string? ClientTransactionId { get; set; }

        [Timestamp]
        public byte[]? RowVersion { get; set; }
    }
}
