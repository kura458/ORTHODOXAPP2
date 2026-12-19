
using Microsoft.IdentityModel.JsonWebTokens;
using System.Security.Claims;
using System.Security.Cryptography;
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
    public record AccountCreationResult(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage, CreateAccountResponseDto? Response);
    public record AccountSetupResult(bool Succeeded, string? ErrorCode, string? ErrorMessage);

    public interface IAuthService
    {
        Task<AuthResponseDto?> LoginAsync(string email, string password);
        string GenerateJwtToken(User user);
        Task<AccountCreationResult> CreateManagedAccountAsync(CreateAccountDto dto, UserScope actorScope, CancellationToken ct = default);
        Task<AccountSetupResult> CompleteAccountSetupAsync(CompleteAccountSetupDto dto, CancellationToken ct = default);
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

            if (!user.IsActive || user.MustSetPassword || string.IsNullOrWhiteSpace(user.PasswordHash))
            {
                _context.AuditLogs.Add(new AuditLog
                {
                    UserId = user.Id,
                    Action = user.MustSetPassword ? "LOGIN_SETUP_PENDING" : "LOGIN_INACTIVE",
                    TableName = "Users",
                    RecordId = user.Id,
                    Details = $"Account login blocked (Active={user.IsActive}, MustSetPassword={user.MustSetPassword}); ChurchId={user.ChurchId}",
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

        public async Task<AccountCreationResult> CreateManagedAccountAsync(
            CreateAccountDto dto,
            UserScope actorScope,
            CancellationToken ct = default)
        {
            var normalizedEmail = dto.Email.Trim().ToLowerInvariant();
            var targetRole = AppRoles.FromRoleId(dto.RoleId);

            // Enforce role-creation hierarchy (prevent privilege escalation)
            var allowed = actorScope.Role switch
            {
                AppRoles.SynodAdmin => true,
                AppRoles.DioceseAdmin => targetRole is AppRoles.ChurchAdmin or AppRoles.Treasurer or AppRoles.Approver or AppRoles.Auditor or AppRoles.Member,
                AppRoles.ChurchAdmin => targetRole is AppRoles.Treasurer or AppRoles.Approver or AppRoles.Auditor or AppRoles.Member,
                _ => false
            };

            if (!allowed)
            {
                return new AccountCreationResult(false, 403, "ROLE_ASSIGNMENT_FORBIDDEN",
                    $"Role {actorScope.Role} is not permitted to create {targetRole} accounts.", null);
            }

            long? effectiveChurchId = dto.ChurchId;
            long? effectiveDioceseId = dto.DioceseId;

            if (actorScope.Role == AppRoles.ChurchAdmin)
            {
                if (!actorScope.ChurchId.HasValue || (dto.ChurchId.HasValue && dto.ChurchId.Value != actorScope.ChurchId.Value))
                {
                    return new AccountCreationResult(false, 403, "CHURCH_SCOPE_FORBIDDEN",
                        "You can only create accounts within your assigned church.", null);
                }
                effectiveChurchId = actorScope.ChurchId.Value;
                effectiveDioceseId = actorScope.DioceseId;
            }
            else if (actorScope.Role == AppRoles.DioceseAdmin)
            {
                if (!actorScope.DioceseId.HasValue || !dto.ChurchId.HasValue)
                {
                    return new AccountCreationResult(false, 400, "CHURCH_REQUIRED",
                        "Target ChurchId is required.", null);
                }
                var inDiocese = await _context.Churches.AnyAsync(
                    c => c.Id == dto.ChurchId.Value && c.DioceseId == actorScope.DioceseId.Value, ct);
                if (!inDiocese)
                {
                    return new AccountCreationResult(false, 403, "DIOCESE_SCOPE_FORBIDDEN",
                        "Target church is outside your assigned diocese.", null);
                }
                effectiveDioceseId = actorScope.DioceseId.Value;
            }

            if (await _context.Users.AnyAsync(u => u.Email.ToLower() == normalizedEmail, ct))
            {
                return new AccountCreationResult(false, 409, "EMAIL_ALREADY_EXISTS",
                    "An account with this email already exists.", null);
            }

            var rawTokenBytes = RandomNumberGenerator.GetBytes(24);
            var rawToken = Convert.ToBase64String(rawTokenBytes)
                .Replace("+", "-")
                .Replace("/", "_")
                .TrimEnd('=');
            var tokenHash = HashSetupToken(rawToken);
            var expiresAt = DateTime.UtcNow.AddHours(24);

            var user = new User
            {
                Name = dto.Name.Trim(),
                Email = normalizedEmail,
                PasswordHash = string.Empty,
                IsActive = false,
                MustSetPassword = true,
                PasswordSetupTokenHash = tokenHash,
                PasswordSetupExpiresAtUtc = expiresAt,
                RoleId = dto.RoleId,
                ChurchId = effectiveChurchId,
                DioceseId = effectiveDioceseId
            };

            _context.Users.Add(user);
            await _context.SaveChangesAsync(ct);

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = actorScope.UserId,
                Action = "ACCOUNT_CREATED",
                TableName = "Users",
                RecordId = user.Id,
                Details = $"ActorRole={actorScope.Role}; AssignedRole={targetRole}; ChurchId={user.ChurchId}; DioceseId={user.DioceseId}",
                Timestamp = DateTime.UtcNow
            });
            await _context.SaveChangesAsync(ct);

            return new AccountCreationResult(true, 200, null, null, new CreateAccountResponseDto
            {
                SetupToken = rawToken,
                SetupExpiresAtUtc = expiresAt,
                User = new UserDto
                {
                    Id = user.Id,
                    Name = user.Name,
                    Email = user.Email,
                    Phone = user.Phone,
                    IsActive = user.IsActive,
                    RoleId = user.RoleId,
                    RoleName = targetRole,
                    ChurchId = user.ChurchId,
                    DioceseId = user.DioceseId
                }
            });
        }

        public async Task<AccountSetupResult> CompleteAccountSetupAsync(
            CompleteAccountSetupDto dto,
            CancellationToken ct = default)
        {
            var normalizedEmail = dto.Email.Trim().ToLowerInvariant();
            var user = await _context.Users.FirstOrDefaultAsync(u => u.Email.ToLower() == normalizedEmail, ct);

            if (user == null || !user.MustSetPassword || string.IsNullOrWhiteSpace(user.PasswordSetupTokenHash))
            {
                return new AccountSetupResult(false, "INVALID_SETUP_TOKEN", "Setup token is invalid or already used.");
            }

            if (!user.PasswordSetupExpiresAtUtc.HasValue || user.PasswordSetupExpiresAtUtc.Value < DateTime.UtcNow)
            {
                return new AccountSetupResult(false, "SETUP_TOKEN_EXPIRED", "Setup token has expired.");
            }

            var providedHash = HashSetupToken(dto.SetupToken.Trim());
            var expectedBytes = Convert.FromHexString(user.PasswordSetupTokenHash);
            var actualBytes = Convert.FromHexString(providedHash);

            if (!CryptographicOperations.FixedTimeEquals(expectedBytes, actualBytes))
            {
                return new AccountSetupResult(false, "INVALID_SETUP_TOKEN", "Setup token is invalid or already used.");
            }

            user.PasswordHash = _passwordHasher.HashPassword(user, dto.NewPassword);
            user.MustSetPassword = false;
            user.IsActive = true;
            user.PasswordSetupTokenHash = null;
            user.PasswordSetupExpiresAtUtc = null;

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = user.Id,
                Action = "ACCOUNT_SETUP_COMPLETED",
                TableName = "Users",
                RecordId = user.Id,
                Details = $"Role={AppRoles.FromRoleId(user.RoleId)}; ChurchId={user.ChurchId}",
                Timestamp = DateTime.UtcNow
            });

            await _context.SaveChangesAsync(ct);
            return new AccountSetupResult(true, null, null);
        }

        private static string HashSetupToken(string rawToken)
        {
            var bytes = SHA256.HashData(Encoding.UTF8.GetBytes(rawToken));
            return Convert.ToHexString(bytes);
        }
    }
}
