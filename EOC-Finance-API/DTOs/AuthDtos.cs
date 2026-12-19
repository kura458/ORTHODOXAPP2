
using System.ComponentModel.DataAnnotations;

namespace EOC.Finance.API.DTOs
{
    public class LoginDto
    {
        [Required]
        [EmailAddress]
        public string Email { get; set; } = string.Empty;

        [Required]
        public string Password { get; set; } = string.Empty;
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
        [Range(1, 7)]
        public long RoleId { get; set; }

        public long? ChurchId { get; set; }
        public long? DioceseId { get; set; }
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
}
