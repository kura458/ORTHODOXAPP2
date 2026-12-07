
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
}
