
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
    public record VerifyOtpResult(bool Succeeded, string? ErrorCode, string? ErrorMessage, VerifyPasswordResetOtpResponseDto? Response);
    public record PasswordResetConfirmResult(bool Succeeded, string? ErrorCode, string? ErrorMessage);
    public record AdminResetPasswordResult(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage, AdminResetPasswordResponseDto? Response);

    public interface IAuthService
    {
        Task<AuthResponseDto?> LoginAsync(string email, string password);
        string GenerateJwtToken(User user);
        Task<AccountCreationResult> CreateManagedAccountAsync(CreateAccountDto dto, UserScope actorScope, CancellationToken ct = default);
        Task<AccountSetupResult> CompleteAccountSetupAsync(CompleteAccountSetupDto dto, CancellationToken ct = default);
        Task RequestPasswordResetAsync(string email, CancellationToken ct = default);
        Task<VerifyOtpResult> VerifyPasswordResetOtpAsync(VerifyPasswordResetOtpDto dto, CancellationToken ct = default);
        Task<PasswordResetConfirmResult> ConfirmPasswordResetAsync(ConfirmPasswordResetDto dto, CancellationToken ct = default);
        Task<UserDto?> UpdateOwnProfileAsync(long userId, UpdateProfileDto dto, CancellationToken ct = default);
        Task<AdminResetPasswordResult> AdminResetPasswordAsync(long targetUserId, string? newPassword, UserScope actorScope, CancellationToken ct = default);
    }

    public class AuthService : IAuthService
    {
        private readonly AppDbContext _context;
        private readonly IConfiguration _config;
        private readonly IPasswordHasher<User> _passwordHasher;
        private readonly IEmailSender? _emailSender;
        private readonly IPermissionService? _permissionService;

        public AuthService(
            AppDbContext context,
            IConfiguration config,
            IPasswordHasher<User> passwordHasher,
            IEmailSender? emailSender = null,
            IPermissionService? permissionService = null)
        {
            _context = context;
            _config = config;
            _passwordHasher = passwordHasher;
            _emailSender = emailSender;
            _permissionService = permissionService;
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

            if (!AppRoles.TryFromRoleId(user.RoleId, out var roleName) || roleName == null)
            {
                _context.AuditLogs.Add(new AuditLog
                {
                    UserId = user.Id,
                    Action = "LOGIN_UNKNOWN_ROLE",
                    TableName = "Users",
                    RecordId = user.Id,
                    Details = $"Rejected login for unknown RoleId={user.RoleId}",
                    Timestamp = DateTime.UtcNow
                });
                await _context.SaveChangesAsync();
                return null;
            }

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = user.Id,
                Action = "LOGIN_SUCCESS",
                TableName = "Users",
                RecordId = user.Id,
                Details = $"Role={roleName}; ChurchId={user.ChurchId}",
                Timestamp = DateTime.UtcNow
            });
            await _context.SaveChangesAsync();

            var token = GenerateJwtToken(user);
            var permissions = _permissionService != null
                ? (await _permissionService.GetEffectivePermissionsAsync(user.Id, roleName)).OrderBy(p => p).ToList()
                : AppPermissions.GetDefaultPermissionsForRole(roleName).OrderBy(p => p).ToList();

            var userDto = new UserDto
            {
                Id = user.Id,
                Name = user.Name,
                Email = user.Email,
                Phone = user.Phone,
                IsActive = user.IsActive,
                RoleId = user.RoleId,
                RoleName = roleName,
                ChurchId = user.ChurchId,
                ChurchName = user.Church?.Name,
                DioceseId = user.DioceseId,
                DioceseName = user.Diocese?.Name,
                IntermediateUnitId = user.IntermediateUnitId,
                DepartmentId = user.DepartmentId,
                Permissions = permissions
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

            var roleName = AppRoles.FromRoleId(user.RoleId)
                ?? throw new InvalidOperationException($"Unknown role ID {user.RoleId}.");

            var claimsList = new List<Claim>
            {
                new Claim(ClaimTypes.NameIdentifier, user.Id.ToString()),
                new Claim(ClaimTypes.Email, user.Email),
                new Claim(ClaimTypes.Name, user.Name),
                new Claim(ClaimTypes.Role, roleName),
                new Claim("RoleId", user.RoleId.ToString()),
                new Claim("token_version", user.TokenVersion.ToString())
            };

            if (user.ChurchId.HasValue)
            {
                claimsList.Add(new Claim("ChurchId", user.ChurchId.Value.ToString()));
            }

            if (user.DioceseId.HasValue)
            {
                claimsList.Add(new Claim("DioceseId", user.DioceseId.Value.ToString()));
            }

            if (user.IntermediateUnitId.HasValue)
            {
                claimsList.Add(new Claim("IntermediateUnitId", user.IntermediateUnitId.Value.ToString()));
            }

            if (user.DepartmentId.HasValue)
            {
                claimsList.Add(new Claim("DepartmentId", user.DepartmentId.Value.ToString()));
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
            if (!AppRoles.TryFromRoleId(dto.RoleId, out var targetRole) || targetRole == null)
            {
                return new AccountCreationResult(false, 400, "INVALID_ROLE_ID",
                    $"Unknown RoleId '{dto.RoleId}'.", null);
            }

            // Enforce role-creation hierarchy (prevent privilege escalation)
            var allowed = actorScope.Role switch
            {
                AppRoles.SynodAdmin => true,
                AppRoles.DioceseAdmin => targetRole is AppRoles.IntermediateUnitAdmin or AppRoles.ChurchAdmin or AppRoles.Treasurer or AppRoles.FinancialController or AppRoles.Member,
                AppRoles.IntermediateUnitAdmin => targetRole is AppRoles.ChurchAdmin or AppRoles.Treasurer or AppRoles.FinancialController or AppRoles.Member,
                AppRoles.ChurchAdmin => targetRole is AppRoles.Treasurer or AppRoles.FinancialController or AppRoles.Member,
                _ => false
            };

            if (!allowed)
            {
                return new AccountCreationResult(false, 403, "ROLE_ASSIGNMENT_FORBIDDEN",
                    $"Role {actorScope.Role} is not permitted to create {targetRole} accounts.", null);
            }

            long? effectiveChurchId = dto.ChurchId;
            long? effectiveDioceseId = dto.DioceseId;
            long? effectiveIntermediateUnitId = dto.IntermediateUnitId;

            if (actorScope.Role == AppRoles.ChurchAdmin)
            {
                if (!actorScope.ChurchId.HasValue || (dto.ChurchId.HasValue && dto.ChurchId.Value != actorScope.ChurchId.Value))
                {
                    return new AccountCreationResult(false, 403, "CHURCH_SCOPE_FORBIDDEN",
                        "You can only create accounts within your assigned church.", null);
                }
                effectiveChurchId = actorScope.ChurchId.Value;
                effectiveDioceseId = actorScope.DioceseId;
                effectiveIntermediateUnitId = actorScope.IntermediateUnitId;
            }
            else if (actorScope.Role == AppRoles.IntermediateUnitAdmin)
            {
                if (!actorScope.IntermediateUnitId.HasValue || !dto.ChurchId.HasValue)
                {
                    return new AccountCreationResult(false, 400, "CHURCH_REQUIRED",
                        "Target ChurchId is required.", null);
                }
                var inUnit = await _context.Churches.AnyAsync(
                    c => c.Id == dto.ChurchId.Value && c.IntermediateUnitId == actorScope.IntermediateUnitId.Value, ct);
                if (!inUnit)
                {
                    return new AccountCreationResult(false, 403, "INTERMEDIATE_UNIT_SCOPE_FORBIDDEN",
                        "Target church is outside your assigned intermediate unit.", null);
                }
                effectiveIntermediateUnitId = actorScope.IntermediateUnitId.Value;
                effectiveDioceseId = actorScope.DioceseId;
            }
            else if (actorScope.Role == AppRoles.DioceseAdmin)
            {
                if (!actorScope.DioceseId.HasValue)
                {
                    return new AccountCreationResult(false, 403, "DIOCESE_SCOPE_FORBIDDEN",
                        "Diocese scope is required.", null);
                }

                if (targetRole == AppRoles.IntermediateUnitAdmin)
                {
                    if (!dto.IntermediateUnitId.HasValue)
                    {
                        return new AccountCreationResult(false, 400, "INTERMEDIATE_UNIT_REQUIRED",
                            "Target IntermediateUnitId is required for INTERMEDIATE_UNIT_ADMIN.", null);
                    }
                    var unitInDiocese = await _context.IntermediateUnits.AnyAsync(
                        u => u.Id == dto.IntermediateUnitId.Value && u.DioceseId == actorScope.DioceseId.Value, ct);
                    if (!unitInDiocese)
                    {
                        return new AccountCreationResult(false, 403, "DIOCESE_SCOPE_FORBIDDEN",
                            "Target intermediate unit is outside your assigned diocese.", null);
                    }
                    effectiveIntermediateUnitId = dto.IntermediateUnitId.Value;
                    effectiveChurchId = null;
                    effectiveDioceseId = actorScope.DioceseId.Value;
                }
                else
                {
                    if (!dto.ChurchId.HasValue)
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
            }

            if (effectiveDioceseId.HasValue)
            {
                var dioceseExists = await _context.Dioceses.AnyAsync(d => d.Id == effectiveDioceseId.Value, ct);
                if (!dioceseExists)
                {
                    return new AccountCreationResult(false, 400, "INVALID_DIOCESE_ID",
                        "Target diocese does not exist.", null);
                }
            }

            if (effectiveIntermediateUnitId.HasValue)
            {
                var unitExists = await _context.IntermediateUnits.AnyAsync(u => u.Id == effectiveIntermediateUnitId.Value, ct);
                if (!unitExists)
                {
                    return new AccountCreationResult(false, 400, "INVALID_INTERMEDIATE_UNIT_ID",
                        "Target intermediate unit does not exist.", null);
                }
            }

            if (effectiveChurchId.HasValue)
            {
                var churchExists = await _context.Churches.AnyAsync(c => c.Id == effectiveChurchId.Value, ct);
                if (!churchExists)
                {
                    return new AccountCreationResult(false, 400, "INVALID_CHURCH_ID",
                        "Target church does not exist.", null);
                }
            }

            if (dto.DepartmentId.HasValue)
            {
                var dept = await _context.ChurchDepartments
                    .AsNoTracking()
                    .FirstOrDefaultAsync(d => d.Id == dto.DepartmentId.Value, ct);
                if (dept == null || (effectiveChurchId.HasValue && dept.ChurchId != effectiveChurchId.Value))
                {
                    return new AccountCreationResult(false, 400, "INVALID_DEPARTMENT_ID",
                        "Department does not exist or does not belong to the assigned church.", null);
                }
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
                DioceseId = effectiveDioceseId,
                IntermediateUnitId = effectiveIntermediateUnitId,
                DepartmentId = dto.DepartmentId
            };

            _context.Users.Add(user);
            await _context.SaveChangesAsync(ct);

            if (dto.InitialPermissions != null && dto.InitialPermissions.Count > 0 && _permissionService != null)
            {
                foreach (var perm in dto.InitialPermissions.Distinct(StringComparer.Ordinal))
                {
                    if (AppPermissions.IsKnownPermission(perm))
                    {
                        await _permissionService.GrantPermissionAsync(user.Id, perm, actorScope.UserId, ct);
                    }
                }
            }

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
                    DioceseId = user.DioceseId,
                    IntermediateUnitId = user.IntermediateUnitId,
                    DepartmentId = user.DepartmentId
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

        public async Task RequestPasswordResetAsync(string email, CancellationToken ct = default)
        {
            if (string.IsNullOrWhiteSpace(email))
            {
                return;
            }

            var normalizedEmail = email.Trim().ToLowerInvariant();
            var user = await _context.Users.FirstOrDefaultAsync(u => u.Email.ToLower() == normalizedEmail, ct);
            if (user == null || !user.IsActive || user.MustSetPassword)
            {
                return;
            }

            // Invalidate any prior unused reset challenges for this user
            var existingChallenges = await _context.PasswordResetChallenges
                .Where(c => c.UserId == user.Id && !c.IsUsed)
                .ToListAsync(ct);
            foreach (var existing in existingChallenges)
            {
                existing.IsUsed = true;
            }

            var otp = RandomNumberGenerator.GetInt32(100000, 1000000).ToString("D6");
            var salt = Convert.ToHexString(RandomNumberGenerator.GetBytes(16));
            var otpHash = HashChallengeOtp(salt, otp);
            var expiresAt = DateTime.UtcNow.AddMinutes(10);

            _context.PasswordResetChallenges.Add(new PasswordResetChallenge
            {
                UserId = user.Id,
                Email = normalizedEmail,
                OtpHash = otpHash,
                Salt = salt,
                ExpiresAtUtc = expiresAt,
                FailedAttempts = 0,
                MaxAttempts = 5,
                IsVerified = false,
                IsUsed = false,
                CreatedAtUtc = DateTime.UtcNow
            });

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = user.Id,
                Action = "PASSWORD_RESET_REQUESTED",
                TableName = "Users",
                RecordId = user.Id,
                Details = $"ChallengeExpiresAtUtc={expiresAt:O}",
                Timestamp = DateTime.UtcNow
            });

            await _context.SaveChangesAsync(ct);

            if (_emailSender != null)
            {
                await _emailSender.SendPasswordResetOtpAsync(user.Email, user.Name, otp, expiresAt, ct);
            }
        }

        public async Task<VerifyOtpResult> VerifyPasswordResetOtpAsync(
            VerifyPasswordResetOtpDto dto,
            CancellationToken ct = default)
        {
            var normalizedEmail = dto.Email.Trim().ToLowerInvariant();
            var challenge = await _context.PasswordResetChallenges
                .Where(c => c.Email == normalizedEmail && !c.IsUsed)
                .OrderByDescending(c => c.CreatedAtUtc)
                .FirstOrDefaultAsync(ct);

            if (challenge == null)
            {
                return new VerifyOtpResult(false, "INVALID_OTP", "Verification code is invalid or expired.", null);
            }

            if (challenge.ExpiresAtUtc < DateTime.UtcNow)
            {
                challenge.IsUsed = true;
                await _context.SaveChangesAsync(ct);
                return new VerifyOtpResult(false, "OTP_EXPIRED", "Verification code has expired. Please request a new one.", null);
            }

            if (challenge.FailedAttempts >= challenge.MaxAttempts)
            {
                challenge.IsUsed = true;
                await _context.SaveChangesAsync(ct);
                return new VerifyOtpResult(false, "OTP_MAX_ATTEMPTS_EXCEEDED", "Too many failed attempts. Please request a new code.", null);
            }

            var providedHash = HashChallengeOtp(challenge.Salt, dto.Otp.Trim());
            var expectedBytes = Convert.FromHexString(challenge.OtpHash);
            var actualBytes = Convert.FromHexString(providedHash);

            if (!CryptographicOperations.FixedTimeEquals(expectedBytes, actualBytes))
            {
                challenge.FailedAttempts += 1;
                if (challenge.FailedAttempts >= challenge.MaxAttempts)
                {
                    challenge.IsUsed = true;
                }

                _context.AuditLogs.Add(new AuditLog
                {
                    UserId = challenge.UserId,
                    Action = "PASSWORD_RESET_OTP_FAILED",
                    TableName = "Users",
                    RecordId = challenge.UserId,
                    Details = $"Attempts={challenge.FailedAttempts}/{challenge.MaxAttempts}",
                    Timestamp = DateTime.UtcNow
                });
                await _context.SaveChangesAsync(ct);

                var msg = challenge.IsUsed
                    ? "Too many failed attempts. Please request a new code."
                    : "Invalid verification code.";
                var code = challenge.IsUsed ? "OTP_MAX_ATTEMPTS_EXCEEDED" : "INVALID_OTP";
                return new VerifyOtpResult(false, code, msg, null);
            }

            var rawResetToken = Convert.ToBase64String(RandomNumberGenerator.GetBytes(32))
                .Replace("+", "-")
                .Replace("/", "_")
                .TrimEnd('=');
            var resetExpiresAt = DateTime.UtcNow.AddMinutes(10);

            challenge.IsVerified = true;
            challenge.ResetTokenHash = HashSetupToken(rawResetToken);
            challenge.ResetTokenExpiresAtUtc = resetExpiresAt;

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = challenge.UserId,
                Action = "PASSWORD_RESET_OTP_VERIFIED",
                TableName = "Users",
                RecordId = challenge.UserId,
                Details = $"ResetTokenExpiresAtUtc={resetExpiresAt:O}",
                Timestamp = DateTime.UtcNow
            });

            await _context.SaveChangesAsync(ct);

            return new VerifyOtpResult(
                true,
                null,
                null,
                new VerifyPasswordResetOtpResponseDto
                {
                    ResetToken = rawResetToken,
                    ExpiresAtUtc = resetExpiresAt
                });
        }

        public async Task<PasswordResetConfirmResult> ConfirmPasswordResetAsync(
            ConfirmPasswordResetDto dto,
            CancellationToken ct = default)
        {
            var normalizedEmail = dto.Email.Trim().ToLowerInvariant();
            var challenge = await _context.PasswordResetChallenges
                .Where(c => c.Email == normalizedEmail && !c.IsUsed && c.IsVerified && c.ResetTokenHash != null)
                .OrderByDescending(c => c.CreatedAtUtc)
                .FirstOrDefaultAsync(ct);

            if (challenge == null)
            {
                return new PasswordResetConfirmResult(false, "INVALID_RESET_TOKEN", "Password reset challenge is invalid or already used.");
            }

            if (!challenge.ResetTokenExpiresAtUtc.HasValue || challenge.ResetTokenExpiresAtUtc.Value < DateTime.UtcNow)
            {
                challenge.IsUsed = true;
                await _context.SaveChangesAsync(ct);
                return new PasswordResetConfirmResult(false, "RESET_TOKEN_EXPIRED", "Password reset session has expired. Please request a new code.");
            }

            var providedHash = HashSetupToken(dto.ResetToken.Trim());
            var expectedBytes = Convert.FromHexString(challenge.ResetTokenHash!);
            var actualBytes = Convert.FromHexString(providedHash);

            if (!CryptographicOperations.FixedTimeEquals(expectedBytes, actualBytes))
            {
                return new PasswordResetConfirmResult(false, "INVALID_RESET_TOKEN", "Password reset challenge is invalid or already used.");
            }

            var user = await _context.Users.FirstOrDefaultAsync(u => u.Id == challenge.UserId && u.IsActive, ct);
            if (user == null)
            {
                return new PasswordResetConfirmResult(false, "USER_NOT_ACTIVE", "Account is not eligible for password reset.");
            }

            user.PasswordHash = _passwordHasher.HashPassword(user, dto.NewPassword);
            user.TokenVersion += 1;
            challenge.IsUsed = true;

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = user.Id,
                Action = "PASSWORD_RESET_COMPLETED",
                TableName = "Users",
                RecordId = user.Id,
                Details = $"TokenVersion={user.TokenVersion}",
                Timestamp = DateTime.UtcNow
            });

            await _context.SaveChangesAsync(ct);
            return new PasswordResetConfirmResult(true, null, null);
        }

        public async Task<UserDto?> UpdateOwnProfileAsync(long userId, UpdateProfileDto dto, CancellationToken ct = default)
        {
            var user = await _context.Users
                .Include(u => u.Church)
                .Include(u => u.Diocese)
                .FirstOrDefaultAsync(u => u.Id == userId && u.IsActive, ct);

            if (user == null) return null;

            user.Name = dto.Name.Trim();
            user.Phone = string.IsNullOrWhiteSpace(dto.Phone) ? null : dto.Phone.Trim();

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = user.Id,
                Action = "PROFILE_UPDATED",
                TableName = "Users",
                RecordId = user.Id,
                Details = $"Name={user.Name}",
                Timestamp = DateTime.UtcNow
            });

            await _context.SaveChangesAsync(ct);

            return new UserDto
            {
                Id = user.Id,
                Name = user.Name,
                Email = user.Email,
                Phone = user.Phone,
                IsActive = user.IsActive,
                RoleId = user.RoleId,
                RoleName = AppRoles.FromRoleId(user.RoleId) ?? string.Empty,
                ChurchId = user.ChurchId,
                ChurchName = user.Church?.Name,
                DioceseId = user.DioceseId,
                DioceseName = user.Diocese?.Name,
                IntermediateUnitId = user.IntermediateUnitId,
                DepartmentId = user.DepartmentId
            };
        }

        private static string HashChallengeOtp(string salt, string otp)
        {
            var bytes = SHA256.HashData(Encoding.UTF8.GetBytes($"{salt}:{otp}"));
            return Convert.ToHexString(bytes);
        }

        private static string HashSetupToken(string rawToken)
        {
            var bytes = SHA256.HashData(Encoding.UTF8.GetBytes(rawToken));
            return Convert.ToHexString(bytes);
        }

        public async Task<AdminResetPasswordResult> AdminResetPasswordAsync(
            long targetUserId,
            string? newPassword,
            UserScope actorScope,
            CancellationToken ct = default)
        {
            var user = await _context.Users.FirstOrDefaultAsync(u => u.Id == targetUserId, ct);
            if (user == null)
            {
                return new AdminResetPasswordResult(false, 404, "USER_NOT_FOUND", "User account not found.", null);
            }

            var targetRole = AppRoles.FromRoleId(user.RoleId);
            var inScope = actorScope.Role switch
            {
                AppRoles.SynodAdmin => true,
                AppRoles.DioceseAdmin => actorScope.DioceseId.HasValue &&
                                         user.DioceseId == actorScope.DioceseId.Value &&
                                         targetRole != AppRoles.SynodAdmin,
                AppRoles.IntermediateUnitAdmin => actorScope.IntermediateUnitId.HasValue &&
                                                    user.IntermediateUnitId == actorScope.IntermediateUnitId.Value &&
                                                    targetRole is not AppRoles.SynodAdmin and not AppRoles.DioceseAdmin,
                AppRoles.ChurchAdmin => actorScope.ChurchId.HasValue &&
                                        user.ChurchId == actorScope.ChurchId.Value &&
                                        targetRole is AppRoles.Treasurer or AppRoles.FinancialController or AppRoles.Member,
                _ => false
            };

            if (!inScope)
            {
                return new AdminResetPasswordResult(false, 403, "SCOPE_FORBIDDEN",
                    "You are not permitted to reset the password for this user.", null);
            }

            var tempPassword = string.IsNullOrWhiteSpace(newPassword) ? "123456" : newPassword.Trim();
            if (tempPassword.Length < 6)
            {
                return new AdminResetPasswordResult(false, 400, "PASSWORD_TOO_SHORT",
                    "Password must be at least 6 characters.", null);
            }

            user.PasswordHash = _passwordHasher.HashPassword(user, tempPassword);
            user.IsActive = true;
            user.MustSetPassword = false;
            user.PasswordSetupTokenHash = null;
            user.PasswordSetupExpiresAtUtc = null;
            user.TokenVersion += 1;

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = actorScope.UserId,
                Action = "ADMIN_PASSWORD_RESET",
                TableName = "Users",
                RecordId = user.Id,
                Details = $"Admin {actorScope.Role} reset password for UserId={user.Id}",
                Timestamp = DateTime.UtcNow
            });

            await _context.SaveChangesAsync(ct);

            return new AdminResetPasswordResult(true, 200, null, null, new AdminResetPasswordResponseDto
            {
                UserId = user.Id,
                Name = user.Name,
                Email = user.Email,
                TemporaryPassword = tempPassword
            });
        }
    }
}
