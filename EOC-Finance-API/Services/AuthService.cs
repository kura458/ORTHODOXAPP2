
using Microsoft.IdentityModel.JsonWebTokens;
using System.Security.Claims;
using System.Text;
using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;
using Microsoft.IdentityModel.Tokens;
using EOC.Finance.API.Constants;
using EOC.Finance.API.Models;
using EOC.Finance.API.Data;
using EOC.Finance.API.DTOs;

namespace EOC.Finance.API.Services
{
    public interface IAuthService
    {
        Task<AuthResponseDto?> LoginAsync(string email, string password);
        string GenerateJwtToken(User user);
    }

    public class AuthService : IAuthService
    {
        private readonly AppDbContext _context;
        private readonly IConfiguration _config;
        private readonly IPasswordHasher<User> _passwordHasher;

        public AuthService(
            AppDbContext context,
            IConfiguration config,
            IPasswordHasher<User> passwordHasher)
        {
            _context = context;
            _config = config;
            _passwordHasher = passwordHasher;
        }

        public async Task<AuthResponseDto?> LoginAsync(
            string email,
            string password)
        {
            if (string.IsNullOrWhiteSpace(email) ||
                string.IsNullOrWhiteSpace(password))
            {
                return null;
            }

            var normalizedEmail = email.Trim().ToLowerInvariant();

            var user = await _context.Users
                .Include(u => u.Church)
                .Include(u => u.Diocese)
                .FirstOrDefaultAsync(
                    u => u.Email.ToLower() == normalizedEmail);

            if (user == null)
            {
                _context.AuditLogs.Add(new AuditLog
                {
                    UserId = null,
                    Action = "LOGIN_FAILED",
                    TableName = "Users",
                    Details = $"Failed login attempt for unknown account",
                    Timestamp = DateTime.UtcNow
                });
                await _context.SaveChangesAsync();
                return null;
            }

            if (!user.IsActive)
            {
                _context.AuditLogs.Add(new AuditLog
                {
                    UserId = user.Id,
                    Action = "LOGIN_INACTIVE",
                    TableName = "Users",
                    RecordId = user.Id,
                    Details = $"Inactive account login blocked; ChurchId={user.ChurchId}",
                    Timestamp = DateTime.UtcNow
                });
                await _context.SaveChangesAsync();
                return null;
            }

            var verificationResult =
                _passwordHasher.VerifyHashedPassword(
                    user,
                    user.PasswordHash,
                    password);

            if (verificationResult == PasswordVerificationResult.Failed)
            {
                _context.AuditLogs.Add(new AuditLog
                {
                    UserId = user.Id,
                    Action = "LOGIN_FAILED",
                    TableName = "Users",
                    RecordId = user.Id,
                    Details = $"Invalid password; ChurchId={user.ChurchId}",
                    Timestamp = DateTime.UtcNow
                });
                await _context.SaveChangesAsync();
                return null;
            }

            // Upgrade an older password hash when required.
            if (verificationResult ==
                PasswordVerificationResult.SuccessRehashNeeded)
            {
                user.PasswordHash =
                    _passwordHasher.HashPassword(user, password);
            }

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = user.Id,
                Action = "LOGIN_SUCCESS",
                TableName = "Users",
                RecordId = user.Id,
                Details = $"Role={AppRoles.FromRoleId(user.RoleId)}; ChurchId={user.ChurchId}",
                Timestamp = DateTime.UtcNow
            });
            await _context.SaveChangesAsync();

            var token = GenerateJwtToken(user);

            var userDto = new UserDto
            {
                Id = user.Id,
                Name = user.Name,
                Email = user.Email,
                Phone = user.Phone,
                IsActive = user.IsActive,
                RoleId = user.RoleId,
                ChurchId = user.ChurchId,
                ChurchName = user.Church?.Name,
                DioceseId = user.DioceseId,
                DioceseName = user.Diocese?.Name
            };

            return new AuthResponseDto
            {
                Token = token,
                User = userDto
            };
        }

        public string GenerateJwtToken(User user)
        {
            var jwtKey = _config["Jwt:Key"];
            var issuer = _config["Jwt:Issuer"];
            var audience = _config["Jwt:Audience"];

            if (string.IsNullOrWhiteSpace(jwtKey) ||
                string.IsNullOrWhiteSpace(issuer) ||
                string.IsNullOrWhiteSpace(audience))
            {
                throw new InvalidOperationException(
                    "JWT Key, Issuer, and Audience must be configured.");
            }

            var key = Encoding.UTF8.GetBytes(jwtKey);

            if (key.Length < 32)
            {
                throw new InvalidOperationException(
                    "JWT signing key must contain at least 32 bytes.");
            }

            var roleName = AppRoles.FromRoleId(user.RoleId);

            var claimsList = new List<Claim>
            {
                new Claim(ClaimTypes.NameIdentifier, user.Id.ToString()),
                new Claim(ClaimTypes.Email, user.Email),
                new Claim(ClaimTypes.Name, user.Name),
                new Claim(ClaimTypes.Role, roleName),
                new Claim("RoleId", user.RoleId.ToString())
            };

            if (user.ChurchId.HasValue)
            {
                claimsList.Add(new Claim("ChurchId", user.ChurchId.Value.ToString()));
            }

            if (user.DioceseId.HasValue)
            {
                claimsList.Add(new Claim("DioceseId", user.DioceseId.Value.ToString()));
            }

            var tokenDescriptor = new SecurityTokenDescriptor
            {
                Subject = new ClaimsIdentity(claimsList),

                Expires = DateTime.UtcNow.AddHours(1),

                Issuer = issuer,
                Audience = audience,

                SigningCredentials = new SigningCredentials(
                    new SymmetricSecurityKey(key),
                    SecurityAlgorithms.HmacSha256)
            };

            var tokenHandler = new JsonWebTokenHandler();
            return tokenHandler.CreateToken(tokenDescriptor);
        }
    }
}
