using System.ComponentModel.DataAnnotations;

namespace EOC.Finance.API.DTOs
{
    public class CreateIncomeRequest
    {
        public long? ChurchId { get; set; }

        public long? OrganizationId { get; set; }

        public long? DepartmentId { get; set; }

        [Required]
        [Range(0.01, double.MaxValue, ErrorMessage = "Amount must be a positive number.")]
        public decimal Amount { get; set; }

        [Required]
        public string Currency { get; set; } = "ETB";

        public decimal? OriginalAmount { get; set; }
        public string? OriginalCurrency { get; set; } = "ETB";

        [Required]
        public string Source { get; set; } = string.Empty;

        [Required]
        public string Category { get; set; } = "Tithe";

        public string? Status { get; set; }
        public string? Description { get; set; }
        public string? PaymentMethod { get; set; } = "Cash";
        public string? ReferenceNumber { get; set; }

        [MaxLength(64)]
        public string? ClientTransactionId { get; set; }
    }

    public class CreateExpenseRequest
    {
        public long? ChurchId { get; set; }

        public long? OrganizationId { get; set; }

        public long? DepartmentId { get; set; }

        [Required]
        [Range(0.01, double.MaxValue, ErrorMessage = "Amount must be a positive number.")]
        public decimal Amount { get; set; }

        [Required]
        public string Currency { get; set; } = "ETB";

        [Required]
        public string Recipient { get; set; } = string.Empty;

        [Required]
        public string Category { get; set; } = "Maintenance";

        public string? Status { get; set; }
        public string? Description { get; set; }
        public string? PaymentMethod { get; set; } = "Cash";
        public string? ReferenceNumber { get; set; }

        [MaxLength(64)]
        public string? ClientTransactionId { get; set; }
    }

    public class AuditTransactionRequest
    {
        [MaxLength(500)]
        public string? Notes { get; set; }
    }

    public class UpdateIncomeRequest
    {
        [Range(0.01, double.MaxValue, ErrorMessage = "Amount must be a positive number.")]
        public decimal Amount { get; set; }

        [Required]
        public string Source { get; set; } = string.Empty;

        [Required]
        public string Category { get; set; } = string.Empty;

        public string? Description { get; set; }

        public long? DepartmentId { get; set; }
    }

    public class UpdateExpenseRequest
    {
        [Range(0.01, double.MaxValue, ErrorMessage = "Amount must be a positive number.")]
        public decimal Amount { get; set; }

        [Required]
        public string Recipient { get; set; } = string.Empty;

        [Required]
        public string Category { get; set; } = string.Empty;

        public string? Description { get; set; }

        public long? DepartmentId { get; set; }
    }

    public class CreateContributionRequest
    {
        [Required]
        public long ChurchId { get; set; }

        [Required]
        public long MemberId { get; set; }

        [Required]
        [Range(0.01, double.MaxValue, ErrorMessage = "Amount must be a positive number.")]
        public decimal Amount { get; set; }

        [Required]
        public string Currency { get; set; } = "ETB";

        [Required]
        public string Category { get; set; } = "Tithe";

        public string? Status { get; set; }
        public string? ReferenceNumber { get; set; }
        public string? Notes { get; set; }

        [MaxLength(64)]
        public string? ClientTransactionId { get; set; }
    }

    public class IncomeDto
    {
        public long Id { get; set; }
        public decimal Amount { get; set; }
        public string Source { get; set; } = string.Empty;
        public string Category { get; set; } = "Tithe"; // አስራት
        public long Date { get; set; }
        public string Status { get; set; } = "PENDING";
        public long ChurchId { get; set; }
        public string? ChurchName { get; set; }
    }

    public class ExpenseDto
    {
        public long Id { get; set; }
        public decimal Amount { get; set; }
        public string Recipient { get; set; } = string.Empty;
        public string Category { get; set; } = string.Empty;
        public long Date { get; set; }
        public string Status { get; set; } = "PENDING";
        public long ChurchId { get; set; }
        public string? ChurchName { get; set; }
    }
}
