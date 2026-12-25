
using System.ComponentModel.DataAnnotations;

namespace EOC.Finance.API.DTOs
{
    public class LoginDto
    {
        [Required]
        public string Email { get; set; } = string.Empty;

        [Required]
        public string Password { get; set; } = string.Empty;
    }

    public class MemberRegisterDto
    {
        [Required]
        [MaxLength(150)]
        public string FullName { get; set; } = string.Empty;

        [Required]
        [MaxLength(30)]
        public string Phone { get; set; } = string.Empty;

        [EmailAddress]
        public string? Email { get; set; }

        [Required]
        [MaxLength(250)]
        public string Address { get; set; } = string.Empty;

        [Required]
        public long ChurchId { get; set; }

        [MaxLength(50)]
        public string? MemberCode { get; set; }

        [Required]
        [MinLength(6)]
        public string Password { get; set; } = string.Empty;

        [Required]
        public string ConfirmPassword { get; set; } = string.Empty;
    }

    public class MemberRegisterResponseDto
    {
        public long UserId { get; set; }
        public string MemberCode { get; set; } = string.Empty;
        public string VerificationStatus { get; set; } = "PENDING_VERIFICATION";
        public string Message { get; set; } = string.Empty;
        public string? LocalChurchAdminName { get; set; }
        public string? LocalChurchAdminPhone { get; set; }
    }

    public class RejectMemberDto
    {
        [Required]
        [MaxLength(500)]
        public string Reason { get; set; } = string.Empty;
    }

    public class AuthResponseDto
    {
        public string Token { get; set; } = string.Empty;

        public UserDto User { get; set; } = null!;
    }

    public class CreateAccountDto
    {
        [Required]
        public string Name { get; set; } = string.Empty;

        [Required]
        [EmailAddress]
        public string Email { get; set; } = string.Empty;

        [Required]
        public long RoleId { get; set; }

        public string? Phone { get; set; }
        public bool IsActive { get; set; } = true;
        public long? OrganizationId { get; set; }
        public long? ChurchId { get; set; }
        public long? DioceseId { get; set; }
        public long? IntermediateUnitId { get; set; }
        public long? DepartmentId { get; set; }
        public List<string>? InitialPermissions { get; set; }
    }

    public class PermissionChangeDto
    {
        [Required]
        public string Permission { get; set; } = string.Empty;
    }

    public class CreateAccountResponseDto
    {
        public UserDto User { get; set; } = null!;
        public string SetupToken { get; set; } = string.Empty;
        public DateTime SetupExpiresAtUtc { get; set; }
    }

    public class CompleteAccountSetupDto
    {
        [Required]
        [EmailAddress]
        public string Email { get; set; } = string.Empty;

        [Required]
        public string SetupToken { get; set; } = string.Empty;

        [Required]
        [MinLength(8)]
        public string NewPassword { get; set; } = string.Empty;
    }

    public class PasswordResetRequestDto
    {
        [Required]
        [EmailAddress]
        public string Email { get; set; } = string.Empty;
    }

    public class VerifyPasswordResetOtpDto
    {
        [Required]
        [EmailAddress]
        public string Email { get; set; } = string.Empty;

        [Required]
        [RegularExpression(@"^\d{6}$", ErrorMessage = "OTP must be a 6-digit code.")]
        public string Otp { get; set; } = string.Empty;
    }

    public class VerifyPasswordResetOtpResponseDto
    {
        public string ResetToken { get; set; } = string.Empty;
        public DateTime ExpiresAtUtc { get; set; }
    }

    public class ConfirmPasswordResetDto
    {
        [Required]
        [EmailAddress]
        public string Email { get; set; } = string.Empty;

        [Required]
        public string ResetToken { get; set; } = string.Empty;

        [Required]
        [MinLength(8)]
        public string NewPassword { get; set; } = string.Empty;
    }

    public class UpdateProfileDto
    {
        [Required]
        [MinLength(2)]
        public string Name { get; set; } = string.Empty;

        public string? Phone { get; set; }
    }

    public class ChangePasswordDto
    {
        [Required]
        public string CurrentPassword { get; set; } = string.Empty;

        [Required]
        [MinLength(6)]
        public string NewPassword { get; set; } = string.Empty;
    }

    public class SetUserStatusDto
    {
        public bool IsActive { get; set; }
    }

    public class UpdateSubordinateUserDto
    {
        [Required]
        [MinLength(2)]
        public string Name { get; set; } = string.Empty;

        [EmailAddress]
        public string? Email { get; set; }

        public string? Phone { get; set; }

        public long? RoleId { get; set; }
    }

    public class AdminResetPasswordDto
    {
        [MinLength(6)]
        public string? NewPassword { get; set; }
    }

    public class AdminResetPasswordResponseDto
    {
        public long UserId { get; set; }
        public string Name { get; set; } = string.Empty;
        public string Email { get; set; } = string.Empty;
        public string TemporaryPassword { get; set; } = string.Empty;
    }
}
