using System.ComponentModel.DataAnnotations;
using System.ComponentModel.DataAnnotations.Schema;

namespace EOC.Finance.API.Models
{
    public class User
    {
        [Key]
        public long Id { get; set; }
        
        [Required]
        public string Name { get; set; } = string.Empty;
        
        [Required]
        public string Email { get; set; } = string.Empty;
        
        [Required]
        public string PasswordHash { get; set; } = string.Empty;
        
        public string? Phone { get; set; }
        public bool IsActive { get; set; } = true;
        
        public long RoleId { get; set; }

        public long? OrganizationId { get; set; }
        [ForeignKey(nameof(OrganizationId))]
        public Organization? Organization { get; set; }

        public long? ChurchId { get; set; }
        [ForeignKey("ChurchId")]
        public Church? Church { get; set; }
        
        public long? DioceseId { get; set; }
        [ForeignKey("DioceseId")]
        public Diocese? Diocese { get; set; }

        public long? IntermediateUnitId { get; set; }
        [ForeignKey("IntermediateUnitId")]
        public IntermediateUnit? IntermediateUnit { get; set; }

        public long? DepartmentId { get; set; }
        [ForeignKey("DepartmentId")]
        public ChurchDepartment? Department { get; set; }

        public bool MustSetPassword { get; set; } = false;
        public string? PasswordSetupTokenHash { get; set; }
        public DateTime? PasswordSetupExpiresAtUtc { get; set; }
        public int TokenVersion { get; set; } = 0;

        // Member self-registration & verification fields (SRS Sec 4)
        [MaxLength(250)]
        public string? Address { get; set; }

        [MaxLength(50)]
        public string? MemberCode { get; set; }

        [Required]
        [MaxLength(30)]
        public string VerificationStatus { get; set; } = "APPROVED";

        public DateTime? PhoneVerifiedAtUtc { get; set; }

        [MaxLength(500)]
        public string? RejectionReason { get; set; }
        public long? ReviewedByUserId { get; set; }
        public DateTime? ReviewedAtUtc { get; set; }
    }
}
