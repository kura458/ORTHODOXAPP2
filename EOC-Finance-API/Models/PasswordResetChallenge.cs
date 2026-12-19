using System.ComponentModel.DataAnnotations;
using System.ComponentModel.DataAnnotations.Schema;

namespace EOC.Finance.API.Models
{
    public class PasswordResetChallenge
    {
        [Key]
        public long Id { get; set; }

        [Required]
        public long UserId { get; set; }

        [ForeignKey("UserId")]
        public User? User { get; set; }

        [Required]
        public string Email { get; set; } = string.Empty;

        [Required]
        public string OtpHash { get; set; } = string.Empty;

        [Required]
        public string Salt { get; set; } = string.Empty;

        public DateTime ExpiresAtUtc { get; set; }
        public int FailedAttempts { get; set; } = 0;
        public int MaxAttempts { get; set; } = 5;

        public bool IsVerified { get; set; } = false;
        public string? ResetTokenHash { get; set; }
        public DateTime? ResetTokenExpiresAtUtc { get; set; }

        public bool IsUsed { get; set; } = false;
        public DateTime CreatedAtUtc { get; set; } = DateTime.UtcNow;
    }
}
