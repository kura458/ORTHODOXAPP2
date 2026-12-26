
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

    public record MemberRegisterResult(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage, MemberRegisterResponseDto? Response);
    public record MemberActionResult(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage);
    public record LoginDetailedResult(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage, AuthResponseDto? Response);

    public interface IAuthService
    {
        Task<AuthResponseDto?> LoginAsync(string email, string password);
        Task<LoginDetailedResult> LoginDetailedAsync(string emailOrPhone, string password, CancellationToken ct = default);
        Task<MemberRegisterResult> RegisterMemberAsync(MemberRegisterDto dto, bool isDevelopment, CancellationToken ct = default);
        Task<List<UserDto>> GetPendingMembersAsync(UserScope actorScope, CancellationToken ct = default);
        Task<MemberActionResult> ApproveMemberAsync(long targetUserId, UserScope actorScope, CancellationToken ct = default);
        Task<MemberActionResult> RejectMemberAsync(long targetUserId, string reason, UserScope actorScope, CancellationToken ct = default);
        string GenerateJwtToken(User user);
        Task<AccountCreationResult> CreateManagedAccountAsync(CreateAccountDto dto, UserScope actorScope, CancellationToken ct = default);
        Task<AccountSetupResult> CompleteAccountSetupAsync(CompleteAccountSetupDto dto, CancellationToken ct = default);
        Task RequestPasswordResetAsync(string email, CancellationToken ct = default);
        Task<VerifyOtpResult> VerifyPasswordResetOtpAsync(VerifyPasswordResetOtpDto dto, CancellationToken ct = default);
        Task<PasswordResetConfirmResult> ConfirmPasswordResetAsync(ConfirmPasswordResetDto dto, CancellationToken ct = default);
        Task<UserDto?> UpdateOwnProfileAsync(long userId, UpdateProfileDto dto, CancellationToken ct = default);
        Task<(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage)> ChangeOwnPasswordAsync(long userId, ChangePasswordDto dto, CancellationToken ct = default);
        Task<(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage, UserDto? User)> SetUserActiveStatusAsync(long targetUserId, bool isActive, UserScope actorScope, CancellationToken ct = default);
        Task<List<UserDto>> GetScopedUsersAsync(UserScope actorScope, CancellationToken ct = default);
        Task<(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage, UserDto? User)> UpdateSubordinateUserAsync(long targetUserId, UpdateSubordinateUserDto dto, UserScope actorScope, CancellationToken ct = default);
        Task<(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage)> DeleteSubordinateUserAsync(long targetUserId, UserScope actorScope, CancellationToken ct = default);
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
            var res = await LoginDetailedAsync(email, password);
            return res.Response;
        }

        public async Task<LoginDetailedResult> LoginDetailedAsync(
            string emailOrPhone,
            string password,
            CancellationToken ct = default)
        {
            if (string.IsNullOrWhiteSpace(emailOrPhone) ||
                string.IsNullOrWhiteSpace(password))
            {
                return new LoginDetailedResult(false, 401, "INVALID_CREDENTIALS", "Invalid email or password", null);
            }

            var trimmed = emailOrPhone.Trim();
            var normalizedEmail = trimmed.ToLowerInvariant();

            var user = await _context.Users
                .Include(u => u.Organization)
                .Include(u => u.Church)
                .Include(u => u.Diocese)
                .FirstOrDefaultAsync(
                    u => u.Email.ToLower() == normalizedEmail ||
                         (u.Phone != null && u.Phone == trimmed), ct);

            if (user == null)
            {
                _context.AuditLogs.Add(new AuditLog
                {
                    UserId = null,
                    Action = "LOGIN_FAILED",
                    TableName = "Users",
                    Details = "Failed login attempt for unknown account",
                    Timestamp = DateTime.UtcNow
                });
                await _context.SaveChangesAsync(ct);
                return new LoginDetailedResult(false, 401, "INVALID_CREDENTIALS", "Invalid email or password", null);
            }

            if (user.VerificationStatus == "PENDING_VERIFICATION")
            {
                return new LoginDetailedResult(false, 403, "PENDING_VERIFICATION", "Your account is pending Local Church verification.", null);
            }

            if (user.VerificationStatus == "REJECTED")
            {
                var msg = string.IsNullOrWhiteSpace(user.RejectionReason)
                    ? "Your registration was rejected by the Local Church."
                    : $"Your registration was rejected: {user.RejectionReason}";
                return new LoginDetailedResult(false, 403, "REGISTRATION_REJECTED", msg, null);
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
                await _context.SaveChangesAsync(ct);
                return new LoginDetailedResult(false, 403, "ACCOUNT_INACTIVE", "Account is inactive or pending password setup.", null);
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
                await _context.SaveChangesAsync(ct);
                return new LoginDetailedResult(false, 401, "INVALID_CREDENTIALS", "Invalid email or password", null);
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
                await _context.SaveChangesAsync(ct);
                return new LoginDetailedResult(false, 403, "UNKNOWN_ROLE", "Account role is invalid.", null);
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
            await _context.SaveChangesAsync(ct);

            var token = GenerateJwtToken(user);
            var permissions = _permissionService != null
                ? (await _permissionService.GetEffectivePermissionsAsync(user.Id, roleName)).OrderBy(p => p).ToList()
                : AppPermissions.GetDefaultPermissionsForRole(roleName).OrderBy(p => p).ToList();

            var orgType = user.Organization?.OrganizationType ?? InferOrgTypeFromUser(user);
            var orgName = user.Organization?.Name ?? user.Church?.Name ?? user.Diocese?.Name;

            var userDto = new UserDto
            {
                Id = user.Id,
                Name = user.Name,
                Email = user.Email,
                Phone = user.Phone,
                Address = user.Address,
                MemberCode = user.MemberCode,
                VerificationStatus = user.VerificationStatus,
                IsActive = user.IsActive,
                RoleId = AppRoles.ToRoleId(roleName),
                RoleName = roleName,
                OrganizationId = user.OrganizationId,
                OrganizationName = orgName,
                OrganizationType = orgType,
                ChurchId = user.ChurchId,
                ChurchName = user.Church?.Name,
                DioceseId = user.DioceseId,
                DioceseName = user.Diocese?.Name,
                IntermediateUnitId = user.IntermediateUnitId,
                DepartmentId = user.DepartmentId,
                Permissions = permissions
            };

            return new LoginDetailedResult(true, 200, null, null, new AuthResponseDto
            {
                Token = token,
                User = userDto
            });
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

            if (user.OrganizationId.HasValue)
            {
                claimsList.Add(new Claim("OrganizationId", user.OrganizationId.Value.ToString()));
            }

            var orgType = user.Organization?.OrganizationType ?? InferOrgTypeFromUser(user);
            claimsList.Add(new Claim("OrganizationType", orgType));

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

            if (actorScope.Role != AppRoles.Admin)
            {
                return new AccountCreationResult(false, 403, "ROLE_ASSIGNMENT_FORBIDDEN",
                    $"Role {actorScope.Role} is not permitted to create accounts.", null);
            }

            long? effectiveChurchId = dto.ChurchId;
            long? effectiveDioceseId = dto.DioceseId;
            long? effectiveIntermediateUnitId = dto.IntermediateUnitId;
            long? effectiveOrganizationId = dto.OrganizationId;

            if (actorScope.OrganizationType == OrganizationTypes.Patriarchate)
            {
                if (dto.ChurchId.HasValue || targetRole == AppRoles.Member)
                {
                    return new AccountCreationResult(false, 403, "LOCAL_CHURCH_SCOPE_FORBIDDEN",
                        "Patriarchate admins cannot directly manage Local Church accounts or Members; delegate via Diocese or Woreda admins.", null);
                }
            }
            else if (actorScope.OrganizationType == OrganizationTypes.LocalChurch)
            {
                if (targetRole == AppRoles.Admin)
                {
                    return new AccountCreationResult(false, 403, "ROLE_ASSIGNMENT_FORBIDDEN",
                        "Local church admins can only create CASHIER, CONTROLLER, or MEMBER accounts.", null);
                }
                if (!actorScope.ChurchId.HasValue || (dto.ChurchId.HasValue && dto.ChurchId.Value != actorScope.ChurchId.Value))
                {
                    return new AccountCreationResult(false, 403, "CHURCH_SCOPE_FORBIDDEN",
                        "You can only create accounts within your assigned church.", null);
                }
                effectiveChurchId = actorScope.ChurchId.Value;
                effectiveDioceseId = actorScope.DioceseId;
                effectiveIntermediateUnitId = actorScope.IntermediateUnitId;
                effectiveOrganizationId ??= actorScope.OrganizationId;
            }
            else if (actorScope.OrganizationType == OrganizationTypes.Woreda)
            {
                if (dto.ChurchId.HasValue)
                {
                    if (!actorScope.IntermediateUnitId.HasValue)
                    {
                        return new AccountCreationResult(false, 403, "INTERMEDIATE_UNIT_SCOPE_FORBIDDEN",
                            "Woreda scope is required.", null);
                    }
                    var inUnit = await _context.Churches.AnyAsync(
                        c => c.Id == dto.ChurchId.Value && c.IntermediateUnitId == actorScope.IntermediateUnitId.Value, ct);
                    if (!inUnit)
                    {
                        return new AccountCreationResult(false, 403, "INTERMEDIATE_UNIT_SCOPE_FORBIDDEN",
                            "Target church is outside your assigned woreda.", null);
                    }
                    effectiveIntermediateUnitId = actorScope.IntermediateUnitId.Value;
                    effectiveDioceseId = actorScope.DioceseId;
                }
                else
                {
                    if (targetRole is not (AppRoles.Cashier or AppRoles.Controller))
                    {
                        return new AccountCreationResult(false, 403, "ROLE_ASSIGNMENT_FORBIDDEN",
                            "Woreda admins can only create CASHIER or CONTROLLER at the Woreda level; select a Local Church for ADMIN or MEMBER.", null);
                    }
                    effectiveOrganizationId = actorScope.OrganizationId;
                    effectiveIntermediateUnitId = actorScope.IntermediateUnitId;
                    effectiveDioceseId = actorScope.DioceseId;
                    effectiveChurchId = null;
                }
            }
            else if (actorScope.OrganizationType == OrganizationTypes.Diocese)
            {
                if (!actorScope.DioceseId.HasValue)
                {
                    return new AccountCreationResult(false, 403, "DIOCESE_SCOPE_FORBIDDEN",
                        "Diocese scope is required.", null);
                }

                if (dto.OrganizationId.HasValue && !dto.ChurchId.HasValue)
                {
                    var targetOrg = await _context.Organizations
                        .AsNoTracking()
                        .Include(o => o.ParentOrganization)
                        .FirstOrDefaultAsync(o => o.Id == dto.OrganizationId.Value && o.Status != "INACTIVE", ct);
                    if (targetOrg == null || targetOrg.OrganizationType is not (OrganizationTypes.Woreda or OrganizationTypes.Diocese))
                    {
                        return new AccountCreationResult(false, 400, "INVALID_ORGANIZATION_ID",
                            "Target woreda or diocese organization does not exist.", null);
                    }

                    if (targetOrg.OrganizationType == OrganizationTypes.Diocese)
                    {
                        if (targetOrg.LegacyDioceseId != actorScope.DioceseId.Value &&
                            targetOrg.Id != actorScope.OrganizationId)
                        {
                            return new AccountCreationResult(false, 403, "DIOCESE_SCOPE_FORBIDDEN",
                                "Target diocese is outside your assigned scope.", null);
                        }
                        if (targetRole is not (AppRoles.Cashier or AppRoles.Controller))
                        {
                            return new AccountCreationResult(false, 403, "ROLE_ASSIGNMENT_FORBIDDEN",
                                "Diocese admins can only create CASHIER or CONTROLLER at the Diocese level.", null);
                        }
                        effectiveOrganizationId = targetOrg.Id;
                        effectiveDioceseId = actorScope.DioceseId.Value;
                        effectiveIntermediateUnitId = null;
                        effectiveChurchId = null;
                    }
                    else
                    {
                        var inDiocese = targetOrg.LegacyDioceseId == actorScope.DioceseId.Value ||
                                        (actorScope.OrganizationId.HasValue && targetOrg.ParentOrganizationId == actorScope.OrganizationId.Value) ||
                                        targetOrg.ParentOrganization?.LegacyDioceseId == actorScope.DioceseId.Value;
                        if (!inDiocese)
                        {
                            return new AccountCreationResult(false, 403, "DIOCESE_SCOPE_FORBIDDEN",
                                "Target woreda is outside your assigned diocese.", null);
                        }

                        effectiveOrganizationId = targetOrg.Id;
                        effectiveIntermediateUnitId = dto.IntermediateUnitId ?? targetOrg.LegacyIntermediateUnitId;
                        effectiveChurchId = null;
                        effectiveDioceseId = actorScope.DioceseId.Value;
                    }
                }
                else if (dto.IntermediateUnitId.HasValue && !dto.ChurchId.HasValue)
                {
                    var unitInDiocese = await _context.IntermediateUnits.AnyAsync(
                        u => u.Id == dto.IntermediateUnitId.Value && u.DioceseId == actorScope.DioceseId.Value, ct);
                    if (!unitInDiocese)
                    {
                        return new AccountCreationResult(false, 403, "DIOCESE_SCOPE_FORBIDDEN",
                            "Target woreda is outside your assigned diocese.", null);
                    }
                    effectiveIntermediateUnitId = dto.IntermediateUnitId.Value;
                    effectiveChurchId = null;
                    effectiveDioceseId = actorScope.DioceseId.Value;
                }
                else if (dto.ChurchId.HasValue)
                {
                    var inDiocese = await _context.Churches.AnyAsync(
                        c => c.Id == dto.ChurchId.Value && c.DioceseId == actorScope.DioceseId.Value, ct);
                    if (!inDiocese)
                    {
                        return new AccountCreationResult(false, 403, "DIOCESE_SCOPE_FORBIDDEN",
                            "Target church is outside your assigned diocese.", null);
                    }
                    effectiveDioceseId = actorScope.DioceseId.Value;
                }
                else
                {
                    if (targetRole is not (AppRoles.Cashier or AppRoles.Controller))
                    {
                        return new AccountCreationResult(false, 403, "ROLE_ASSIGNMENT_FORBIDDEN",
                            "Diocese admins can only create CASHIER or CONTROLLER at the Diocese level.", null);
                    }
                    effectiveOrganizationId = actorScope.OrganizationId;
                    effectiveDioceseId = actorScope.DioceseId.Value;
                    effectiveIntermediateUnitId = null;
                    effectiveChurchId = null;
                }
            }

            if (effectiveOrganizationId.HasValue)
            {
                var targetOrg = await _context.Organizations
                    .AsNoTracking()
                    .Include(o => o.ParentOrganization)
                    .FirstOrDefaultAsync(o => o.Id == effectiveOrganizationId.Value && o.Status != "INACTIVE", ct);
                if (targetOrg == null)
                {
                    return new AccountCreationResult(false, 400, "INVALID_ORGANIZATION_ID",
                        "Target organization does not exist.", null);
                }

                effectiveDioceseId ??= targetOrg.LegacyDioceseId ?? targetOrg.ParentOrganization?.LegacyDioceseId;
                effectiveIntermediateUnitId ??= targetOrg.LegacyIntermediateUnitId;
                effectiveChurchId ??= targetOrg.LegacyChurchId;
            }
            else if (effectiveDioceseId.HasValue && !effectiveIntermediateUnitId.HasValue && !effectiveChurchId.HasValue)
            {
                effectiveOrganizationId = await _context.Organizations
                    .AsNoTracking()
                    .Where(o => o.OrganizationType == OrganizationTypes.Diocese &&
                                o.LegacyDioceseId == effectiveDioceseId.Value &&
                                o.Status != "INACTIVE")
                    .Select(o => (long?)o.Id)
                    .FirstOrDefaultAsync(ct);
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

            if (targetRole == AppRoles.Member && !effectiveChurchId.HasValue)
            {
                return new AccountCreationResult(false, 400, "CHURCH_REQUIRED",
                    "Members must belong to a primary Local Church.", null);
            }

            if (await _context.Users.AnyAsync(u => u.Email.ToLower() == normalizedEmail, ct))
            {
                return new AccountCreationResult(false, 409, "EMAIL_ALREADY_EXISTS",
                    "An account with this email already exists.", null);
            }

            var cleanPhone = dto.Phone?.Trim();
            if (!string.IsNullOrWhiteSpace(cleanPhone) &&
                await _context.Users.AnyAsync(u => u.Phone == cleanPhone, ct))
            {
                return new AccountCreationResult(false, 409, "PHONE_ALREADY_EXISTS",
                    "An account with this phone number already exists.", null);
            }

            if (targetRole == AppRoles.Member && string.IsNullOrWhiteSpace(dto.Phone))
            {
                return new AccountCreationResult(false, 400, "PHONE_REQUIRED",
                    "Phone number is required when adding a member.", null);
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
                Phone = dto.Phone?.Trim(),
                PasswordHash = string.Empty,
                IsActive = targetRole == AppRoles.Member ? dto.IsActive : false,
                MustSetPassword = targetRole != AppRoles.Member,
                VerificationStatus = "APPROVED",
                PasswordSetupTokenHash = tokenHash,
                PasswordSetupExpiresAtUtc = expiresAt,
                RoleId = AppRoles.ToRoleId(targetRole),
                OrganizationId = effectiveOrganizationId,
                ChurchId = effectiveChurchId,
                DioceseId = effectiveDioceseId,
                IntermediateUnitId = effectiveIntermediateUnitId,
                DepartmentId = null
            };

            if (targetRole == AppRoles.Member)
            {
                user.PasswordHash = _passwordHasher.HashPassword(user, "111111");
            }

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

        public async Task<(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage)> ChangeOwnPasswordAsync(
            long userId, ChangePasswordDto dto, CancellationToken ct = default)
        {
            var user = await _context.Users.FirstOrDefaultAsync(u => u.Id == userId && u.IsActive, ct);
            if (user == null)
                return (false, StatusCodes.Status404NotFound, "USER_NOT_FOUND", "Active user account not found.");

            var verification = _passwordHasher.VerifyHashedPassword(user, user.PasswordHash, dto.CurrentPassword);
            if (verification == PasswordVerificationResult.Failed)
                return (false, StatusCodes.Status400BadRequest, "INVALID_CURRENT_PASSWORD", "Current password is incorrect.");

            user.PasswordHash = _passwordHasher.HashPassword(user, dto.NewPassword);
            user.MustSetPassword = false;

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = user.Id,
                Action = "PASSWORD_CHANGED",
                TableName = "Users",
                RecordId = user.Id,
                Details = "User changed own password",
                Timestamp = DateTime.UtcNow
            });

            await _context.SaveChangesAsync(ct);
            return (true, StatusCodes.Status200OK, null, null);
        }

        public async Task<(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage, UserDto? User)> SetUserActiveStatusAsync(
            long targetUserId, bool isActive, UserScope actorScope, CancellationToken ct = default)
        {
            if (actorScope.Role != AppRoles.Admin)
                return (false, StatusCodes.Status403Forbidden, "ROLE_FORBIDDEN", "Only administrators can change account status.", null);

            if (targetUserId == actorScope.UserId)
                return (false, StatusCodes.Status400BadRequest, "SELF_STATUS_FORBIDDEN", "You cannot deactivate your own account.", null);

            var target = await _context.Users
                .Include(u => u.Church)
                .Include(u => u.Diocese)
                .FirstOrDefaultAsync(u => u.Id == targetUserId, ct);

            if (target == null)
                return (false, StatusCodes.Status404NotFound, "USER_NOT_FOUND", "User not found.", null);

            if (actorScope.OrganizationType != OrganizationTypes.Patriarchate)
            {
                var targetRole = AppRoles.FromRoleId(target.RoleId);
                var roleAllowed = actorScope.OrganizationType switch
                {
                    OrganizationTypes.Diocese => targetRole is AppRoles.Admin or AppRoles.Cashier or AppRoles.Controller or AppRoles.Member,
                    OrganizationTypes.Woreda => targetRole is AppRoles.Admin or AppRoles.Cashier or AppRoles.Controller or AppRoles.Member,
                    OrganizationTypes.LocalChurch => targetRole is AppRoles.Cashier or AppRoles.Controller or AppRoles.Member,
                    _ => false
                };

                if (!roleAllowed)
                    return (false, StatusCodes.Status403Forbidden, "ROLE_HIERARCHY_FORBIDDEN",
                        $"Admin at {actorScope.OrganizationType} cannot change status for {targetRole ?? "this role"}.", null);

                var inScope = actorScope.OrganizationType switch
                {
                    OrganizationTypes.LocalChurch => actorScope.ChurchId.HasValue && target.ChurchId == actorScope.ChurchId.Value,
                    OrganizationTypes.Woreda => actorScope.IntermediateUnitId.HasValue &&
                        (target.IntermediateUnitId == actorScope.IntermediateUnitId.Value ||
                         (target.ChurchId.HasValue && await _context.Churches.AsNoTracking().AnyAsync(
                             c => c.Id == target.ChurchId.Value && c.IntermediateUnitId == actorScope.IntermediateUnitId.Value, ct))),
                    OrganizationTypes.Diocese => actorScope.DioceseId.HasValue &&
                        (target.DioceseId == actorScope.DioceseId.Value ||
                         (target.ChurchId.HasValue && await _context.Churches.AsNoTracking().AnyAsync(
                             c => c.Id == target.ChurchId.Value && c.DioceseId == actorScope.DioceseId.Value, ct))),
                    _ => false
                };

                if (!inScope)
                    return (false, StatusCodes.Status403Forbidden, "ORG_SCOPE_FORBIDDEN",
                        "Target user is outside your assigned organizational scope.", null);
            }

            target.IsActive = isActive;
            if (isActive && target.VerificationStatus == "PENDING_VERIFICATION")
            {
                target.VerificationStatus = "APPROVED";
                target.ReviewedByUserId = actorScope.UserId;
                target.ReviewedAtUtc = DateTime.UtcNow;
            }

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = actorScope.UserId,
                Action = isActive ? "USER_ACTIVATED" : "USER_DEACTIVATED",
                TableName = "Users",
                RecordId = target.Id,
                Details = $"TargetUserId={target.Id}; Email={target.Email}; IsActive={isActive}",
                Timestamp = DateTime.UtcNow
            });

            await _context.SaveChangesAsync(ct);

            var dto = new UserDto
            {
                Id = target.Id,
                Name = target.Name,
                Email = target.Email,
                Phone = target.Phone,
                Address = target.Address,
                MemberCode = target.MemberCode,
                VerificationStatus = target.VerificationStatus,
                IsActive = target.IsActive,
                RoleId = target.RoleId,
                RoleName = AppRoles.FromRoleId(target.RoleId) ?? string.Empty,
                OrganizationId = target.OrganizationId,
                ChurchId = target.ChurchId,
                ChurchName = target.Church?.Name,
                DioceseId = target.DioceseId,
                DioceseName = target.Diocese?.Name,
                IntermediateUnitId = target.IntermediateUnitId,
                DepartmentId = target.DepartmentId
            };
            return (true, StatusCodes.Status200OK, null, null, dto);
        }

        private async Task<(bool Allowed, int StatusCode, string? ErrorCode, string? ErrorMessage)> ValidateSubordinateManageAccessAsync(
            User target, UserScope actorScope, CancellationToken ct)
        {
            if (actorScope.Role != AppRoles.Admin)
                return (false, StatusCodes.Status403Forbidden, "ROLE_FORBIDDEN", "Only administrators can manage users.");

            if (target.Id == actorScope.UserId)
                return (false, StatusCodes.Status400BadRequest, "SELF_ACTION_FORBIDDEN", "Administrators cannot modify or delete their own account here.");

            var targetRole = AppRoles.FromRoleId(target.RoleId);
            var targetOrgType = target.Organization?.OrganizationType ?? InferOrgTypeFromUser(target);

            if (actorScope.OrganizationType != OrganizationTypes.Patriarchate)
            {
                var roleAllowed = actorScope.OrganizationType switch
                {
                    OrganizationTypes.Diocese => targetRole is AppRoles.Admin or AppRoles.Cashier or AppRoles.Controller or AppRoles.Member &&
                                                 targetOrgType != OrganizationTypes.Patriarchate &&
                                                 !(targetRole == AppRoles.Admin && targetOrgType == OrganizationTypes.Diocese),
                    OrganizationTypes.Woreda => targetRole is AppRoles.Admin or AppRoles.Cashier or AppRoles.Controller or AppRoles.Member &&
                                                targetOrgType != OrganizationTypes.Patriarchate &&
                                                targetOrgType != OrganizationTypes.Diocese &&
                                                !(targetRole == AppRoles.Admin && targetOrgType == OrganizationTypes.Woreda),
                    OrganizationTypes.LocalChurch => targetRole is AppRoles.Cashier or AppRoles.Controller or AppRoles.Member,
                    _ => false
                };

                if (!roleAllowed)
                    return (false, StatusCodes.Status403Forbidden, "ROLE_HIERARCHY_FORBIDDEN",
                        $"Admin at {actorScope.OrganizationType} cannot manage {targetRole ?? "this role"} at {targetOrgType}.");

                var inScope = actorScope.OrganizationType switch
                {
                    OrganizationTypes.LocalChurch => actorScope.ChurchId.HasValue && target.ChurchId == actorScope.ChurchId.Value,
                    OrganizationTypes.Woreda => actorScope.IntermediateUnitId.HasValue &&
                        (target.IntermediateUnitId == actorScope.IntermediateUnitId.Value ||
                         (target.ChurchId.HasValue && await _context.Churches.AsNoTracking().AnyAsync(
                             c => c.Id == target.ChurchId.Value && c.IntermediateUnitId == actorScope.IntermediateUnitId.Value, ct))),
                    OrganizationTypes.Diocese => actorScope.DioceseId.HasValue &&
                        (target.DioceseId == actorScope.DioceseId.Value ||
                         (target.ChurchId.HasValue && await _context.Churches.AsNoTracking().AnyAsync(
                             c => c.Id == target.ChurchId.Value && c.DioceseId == actorScope.DioceseId.Value, ct))),
                    _ => false
                };

                if (!inScope)
                    return (false, StatusCodes.Status403Forbidden, "ORG_SCOPE_FORBIDDEN",
                        "Target user is outside your assigned organizational scope.");
            }
            else if (targetRole == AppRoles.Admin && targetOrgType == OrganizationTypes.Patriarchate)
            {
                return (false, StatusCodes.Status403Forbidden, "SAME_LEVEL_ADMIN_FORBIDDEN",
                    "Patriarchate Admin cannot modify another Patriarchate Admin.");
            }

            return (true, StatusCodes.Status200OK, null, null);
        }

        public async Task<List<UserDto>> GetScopedUsersAsync(UserScope actorScope, CancellationToken ct = default)
        {
            var query = _context.Users
                .AsNoTracking()
                .Include(u => u.Organization)
                .Include(u => u.Church)
                .Include(u => u.Diocese)
                .AsQueryable();

            if (actorScope.OrganizationType == OrganizationTypes.Diocese && actorScope.DioceseId.HasValue)
            {
                var dioceseChurchIds = _context.Churches.AsNoTracking()
                    .Where(c => c.DioceseId == actorScope.DioceseId.Value)
                    .Select(c => c.Id);
                query = query.Where(u => u.DioceseId == actorScope.DioceseId.Value ||
                                         (u.ChurchId.HasValue && dioceseChurchIds.Contains(u.ChurchId.Value)));
            }
            else if (actorScope.OrganizationType == OrganizationTypes.Woreda && actorScope.IntermediateUnitId.HasValue)
            {
                var woredaChurchIds = _context.Churches.AsNoTracking()
                    .Where(c => c.IntermediateUnitId == actorScope.IntermediateUnitId.Value)
                    .Select(c => c.Id);
                query = query.Where(u => u.IntermediateUnitId == actorScope.IntermediateUnitId.Value ||
                                         (u.ChurchId.HasValue && woredaChurchIds.Contains(u.ChurchId.Value)));
            }
            else if (actorScope.OrganizationType == OrganizationTypes.LocalChurch && actorScope.ChurchId.HasValue)
            {
                query = query.Where(u => u.ChurchId == actorScope.ChurchId.Value);
            }

            var users = await query.OrderBy(u => u.RoleId).ThenBy(u => u.Name).ToListAsync(ct);
            return users.Select(u => new UserDto
            {
                Id = u.Id,
                Name = u.Name,
                Email = u.Email,
                Phone = u.Phone,
                Address = u.Address,
                MemberCode = u.MemberCode,
                VerificationStatus = u.VerificationStatus,
                IsActive = u.IsActive,
                RoleId = u.RoleId,
                RoleName = AppRoles.FromRoleId(u.RoleId) ?? string.Empty,
                OrganizationId = u.OrganizationId,
                OrganizationName = u.Organization?.Name,
                OrganizationType = u.Organization?.OrganizationType ?? InferOrgTypeFromUser(u),
                ChurchId = u.ChurchId,
                ChurchName = u.Church?.Name,
                DioceseId = u.DioceseId,
                DioceseName = u.Diocese?.Name,
                IntermediateUnitId = u.IntermediateUnitId,
                DepartmentId = u.DepartmentId
            }).ToList();
        }

        public async Task<(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage, UserDto? User)> UpdateSubordinateUserAsync(
            long targetUserId, UpdateSubordinateUserDto dto, UserScope actorScope, CancellationToken ct = default)
        {
            var target = await _context.Users
                .Include(u => u.Organization)
                .Include(u => u.Church)
                .Include(u => u.Diocese)
                .FirstOrDefaultAsync(u => u.Id == targetUserId, ct);

            if (target == null)
                return (false, StatusCodes.Status404NotFound, "USER_NOT_FOUND", "User not found.", null);

            var access = await ValidateSubordinateManageAccessAsync(target, actorScope, ct);
            if (!access.Allowed)
                return (false, access.StatusCode, access.ErrorCode, access.ErrorMessage, null);

            target.Name = dto.Name.Trim();
            if (!string.IsNullOrWhiteSpace(dto.Email))
            {
                var normalizedEmail = dto.Email.Trim().ToLowerInvariant();
                if (normalizedEmail != target.Email.ToLowerInvariant() &&
                    await _context.Users.AnyAsync(u => u.Id != target.Id && u.Email.ToLower() == normalizedEmail, ct))
                {
                    return (false, StatusCodes.Status409Conflict, "EMAIL_ALREADY_EXISTS", "Email is already in use.", null);
                }
                target.Email = normalizedEmail;
            }
            if (dto.Phone != null)
            {
                var cleanPhone = string.IsNullOrWhiteSpace(dto.Phone) ? null : dto.Phone.Trim();
                if (cleanPhone != null && await _context.Users.AnyAsync(u => u.Id != target.Id && u.Phone == cleanPhone, ct))
                {
                    return (false, StatusCodes.Status409Conflict, "PHONE_ALREADY_EXISTS", "Phone number is already in use.", null);
                }
                target.Phone = cleanPhone;
            }
            if (dto.RoleId.HasValue && AppRoles.TryFromRoleId(dto.RoleId.Value, out var newRole) && newRole != null)
            {
                if (actorScope.OrganizationType == OrganizationTypes.LocalChurch && newRole == AppRoles.Admin)
                    return (false, StatusCodes.Status403Forbidden, "ROLE_ASSIGNMENT_FORBIDDEN",
                        "Local church admin cannot assign Admin role.", null);
                target.RoleId = dto.RoleId.Value;
            }

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = actorScope.UserId,
                Action = "USER_UPDATED",
                TableName = "Users",
                RecordId = target.Id,
                Details = $"TargetUserId={target.Id}; Name={target.Name}; RoleId={target.RoleId}",
                Timestamp = DateTime.UtcNow
            });

            await _context.SaveChangesAsync(ct);

            var updatedDto = new UserDto
            {
                Id = target.Id,
                Name = target.Name,
                Email = target.Email,
                Phone = target.Phone,
                Address = target.Address,
                MemberCode = target.MemberCode,
                VerificationStatus = target.VerificationStatus,
                IsActive = target.IsActive,
                RoleId = target.RoleId,
                RoleName = AppRoles.FromRoleId(target.RoleId) ?? string.Empty,
                OrganizationId = target.OrganizationId,
                OrganizationName = target.Organization?.Name,
                OrganizationType = target.Organization?.OrganizationType ?? InferOrgTypeFromUser(target),
                ChurchId = target.ChurchId,
                ChurchName = target.Church?.Name,
                DioceseId = target.DioceseId,
                DioceseName = target.Diocese?.Name,
                IntermediateUnitId = target.IntermediateUnitId,
                DepartmentId = target.DepartmentId
            };
            return (true, StatusCodes.Status200OK, null, null, updatedDto);
        }

        public async Task<(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage)> DeleteSubordinateUserAsync(
            long targetUserId, UserScope actorScope, CancellationToken ct = default)
        {
            var target = await _context.Users
                .Include(u => u.Organization)
                .FirstOrDefaultAsync(u => u.Id == targetUserId, ct);

            if (target == null)
                return (false, StatusCodes.Status404NotFound, "USER_NOT_FOUND", "User not found.");

            var access = await ValidateSubordinateManageAccessAsync(target, actorScope, ct);
            if (!access.Allowed)
                return (false, access.StatusCode, access.ErrorCode, access.ErrorMessage);

            var hasFinancialRefs = await _context.IncomeRecords.AnyAsync(i => i.CreatedBy == target.Id || i.ApprovedBy == target.Id, ct) ||
                                   await _context.Expenses.AnyAsync(e => e.RequestedBy == target.Id || e.ApprovedBy == target.Id, ct) ||
                                   await _context.MemberContributions.AnyAsync(c => c.MemberId == target.Id || c.CreatedBy == target.Id, ct);

            if (hasFinancialRefs)
            {
                target.IsActive = false;
                _context.AuditLogs.Add(new AuditLog
                {
                    UserId = actorScope.UserId,
                    Action = "USER_ARCHIVED",
                    TableName = "Users",
                    RecordId = target.Id,
                    Details = $"Deactivated instead of hard-delete due to historical financial records: {target.Email}",
                    Timestamp = DateTime.UtcNow
                });
            }
            else
            {
                _context.AuditLogs.Add(new AuditLog
                {
                    UserId = actorScope.UserId,
                    Action = "USER_DELETED",
                    TableName = "Users",
                    RecordId = target.Id,
                    Details = $"Deleted user {target.Email} (RoleId={target.RoleId})",
                    Timestamp = DateTime.UtcNow
                });
                _context.Users.Remove(target);
            }

            await _context.SaveChangesAsync(ct);
            return (true, StatusCodes.Status200OK, null, null);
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
            var user = await _context.Users
                .Include(u => u.Organization)
                .FirstOrDefaultAsync(u => u.Id == targetUserId, ct);
            if (user == null)
            {
                return new AdminResetPasswordResult(false, 404, "USER_NOT_FOUND", "User account not found.", null);
            }

            var targetRole = AppRoles.FromRoleId(user.RoleId);
            var targetOrgType = user.Organization?.OrganizationType ?? InferOrgTypeFromUser(user);

            if (user.Id == actorScope.UserId)
            {
                return new AdminResetPasswordResult(false, 403, "SELF_RESET_FORBIDDEN",
                    "Administrators cannot reset their own password. A higher-level administrator must reset it.", null);
            }

            if (targetRole == AppRoles.Admin &&
                string.Equals(targetOrgType, actorScope.OrganizationType, StringComparison.OrdinalIgnoreCase))
            {
                return new AdminResetPasswordResult(false, 403, "SAME_LEVEL_ADMIN_FORBIDDEN",
                    "An administrator cannot reset another administrator at the same organizational level.", null);
            }

            bool inScope = false;
            if (actorScope.Role == AppRoles.Admin)
            {
                inScope = actorScope.OrganizationType switch
                {
                    OrganizationTypes.Patriarchate => !(targetRole == AppRoles.Admin && targetOrgType == OrganizationTypes.Patriarchate),
                    OrganizationTypes.Diocese => actorScope.DioceseId.HasValue &&
                                                 user.DioceseId == actorScope.DioceseId.Value &&
                                                 targetOrgType != OrganizationTypes.Patriarchate &&
                                                 !(targetRole == AppRoles.Admin && targetOrgType == OrganizationTypes.Diocese),
                    OrganizationTypes.Woreda => await IsUserInWoredaScopeAsync(actorScope, user, targetRole, targetOrgType, ct) &&
                                                !(targetRole == AppRoles.Admin && targetOrgType == OrganizationTypes.Woreda),
                    OrganizationTypes.LocalChurch => actorScope.ChurchId.HasValue &&
                                                     user.ChurchId == actorScope.ChurchId.Value &&
                                                     targetRole is AppRoles.Cashier or AppRoles.Controller or AppRoles.Member,
                    _ => false
                };
            }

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
        private async Task<bool> IsUserInWoredaScopeAsync(
            UserScope actorScope,
            User targetUser,
            string? targetRole,
            string targetOrgType,
            CancellationToken ct)
        {
            // Woreda Admin cannot reset Patriarchate or Diocese level users
            if (targetOrgType is OrganizationTypes.Patriarchate or OrganizationTypes.Diocese)
            {
                return false;
            }

            // Cannot reset another Woreda Admin unless it's strictly a subordinate Local Church / Woreda staff
            if (targetOrgType == OrganizationTypes.Woreda && targetRole == AppRoles.Admin)
            {
                return false;
            }

            // Check unified Organizations tree first
            if (actorScope.OrganizationId.HasValue && targetUser.OrganizationId.HasValue)
            {
                if (targetUser.OrganizationId.Value == actorScope.OrganizationId.Value)
                {
                    return true;
                }

                var isChildLocalChurch = await _context.Organizations.AsNoTracking().AnyAsync(
                    o => o.Id == targetUser.OrganizationId.Value &&
                         o.OrganizationType == OrganizationTypes.LocalChurch &&
                         o.ParentOrganizationId == actorScope.OrganizationId.Value,
                    ct);
                if (isChildLocalChurch)
                {
                    return true;
                }
            }

            // Legacy bridge fallback (IntermediateUnitId -> Woreda)
            if (!actorScope.IntermediateUnitId.HasValue)
            {
                return false;
            }

            if (targetUser.IntermediateUnitId == actorScope.IntermediateUnitId.Value &&
                targetOrgType is OrganizationTypes.Woreda or OrganizationTypes.LocalChurch)
            {
                return true;
            }

            if (targetUser.ChurchId.HasValue)
            {
                return await _context.Churches.AsNoTracking().AnyAsync(
                    c => c.Id == targetUser.ChurchId.Value &&
                         c.IntermediateUnitId == actorScope.IntermediateUnitId.Value,
                    ct);
            }

            return false;
        }

        public async Task<MemberRegisterResult> RegisterMemberAsync(
            MemberRegisterDto dto,
            bool isDevelopment,
            CancellationToken ct = default)
        {
            if (string.IsNullOrWhiteSpace(dto.FullName) ||
                string.IsNullOrWhiteSpace(dto.Phone) ||
                string.IsNullOrWhiteSpace(dto.Address) ||
                dto.ChurchId <= 0)
            {
                return new MemberRegisterResult(false, 400, "INVALID_INPUT",
                    "Full name, phone number, address, and Local Church are required.", null);
            }

            if (dto.Password != dto.ConfirmPassword)
            {
                return new MemberRegisterResult(false, 400, "PASSWORD_MISMATCH",
                    "Password and confirmation password do not match.", null);
            }

            var phone = dto.Phone.Trim();
            var email = string.IsNullOrWhiteSpace(dto.Email)
                ? $"member.{new string(phone.Where(char.IsLetterOrDigit).ToArray())}@eoc.et"
                : dto.Email.Trim().ToLowerInvariant();

            if (await _context.Users.AnyAsync(u => u.Phone == phone, ct))
            {
                return new MemberRegisterResult(false, 409, "DUPLICATE_PHONE",
                    "A member with this phone number already exists.", null);
            }

            if (await _context.Users.AnyAsync(u => u.Email.ToLower() == email, ct))
            {
                return new MemberRegisterResult(false, 409, "DUPLICATE_EMAIL",
                    "An account with this email already exists.", null);
            }

            // Derive Diocese & Woreda strictly from server-side Local Church hierarchy (never trust client org IDs)
            var church = await _context.Churches.AsNoTracking()
                .FirstOrDefaultAsync(c => c.Id == dto.ChurchId && c.Status == "ACTIVE", ct);
            if (church == null)
            {
                return new MemberRegisterResult(false, 400, "INVALID_CHURCH",
                    "Selected Local Church was not found or is inactive.", null);
            }

            var localChurchOrg = await _context.Organizations.AsNoTracking()
                .FirstOrDefaultAsync(o => o.LegacyChurchId == church.Id ||
                                          (o.Id == dto.ChurchId && o.OrganizationType == OrganizationTypes.LocalChurch), ct);

            var memberCode = string.IsNullOrWhiteSpace(dto.MemberCode)
                ? $"MEM-{RandomNumberGenerator.GetInt32(100000, 999999)}"
                : dto.MemberCode.Trim();

            var user = new User
            {
                Name = dto.FullName.Trim(),
                Email = email,
                Phone = phone,
                Address = dto.Address.Trim(),
                MemberCode = memberCode,
                RoleId = AppRoles.ToRoleId(AppRoles.Member), // Strictly MEMBER only
                OrganizationId = localChurchOrg?.Id,
                ChurchId = church.Id,
                DioceseId = church.DioceseId,
                IntermediateUnitId = church.IntermediateUnitId,
                IsActive = false,
                MustSetPassword = false,
                VerificationStatus = "PENDING_VERIFICATION"
            };
            user.PasswordHash = _passwordHasher.HashPassword(user, dto.Password);

            _context.Users.Add(user);
            await _context.SaveChangesAsync(ct);

            var churchAdmins = await _context.Users.AsNoTracking()
                .Where(u => u.IsActive && u.ChurchId == church.Id && u.RoleId == 1)
                .Select(u => new { u.Id, u.Name, u.Phone })
                .ToListAsync(ct);

            foreach (var admin in churchAdmins)
            {
                _context.Notifications.Add(new Notification
                {
                    UserId = admin.Id,
                    Title = "Member Registration Pending Verification",
                    Message = $"{user.Name} ({user.Phone}) registered for {church.Name} and is awaiting your verification.",
                    Type = "MEMBER_VERIFICATION",
                    IsRead = false,
                    CreatedAt = DateTime.UtcNow
                });
            }

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = user.Id,
                Action = "MEMBER_SELF_REGISTERED",
                TableName = "Users",
                RecordId = user.Id,
                Details = $"Member registered for ChurchId={church.Id}; Status=PENDING_VERIFICATION",
                Timestamp = DateTime.UtcNow
            });
            await _context.SaveChangesAsync(ct);

            var primaryAdmin = churchAdmins.FirstOrDefault();

            return new MemberRegisterResult(true, 200, null, null, new MemberRegisterResponseDto
            {
                UserId = user.Id,
                MemberCode = memberCode,
                VerificationStatus = "PENDING_VERIFICATION",
                Message = "Registration submitted. Please call your Local Church Admin for verification.",
                LocalChurchAdminName = primaryAdmin?.Name,
                LocalChurchAdminPhone = primaryAdmin?.Phone
            });
        }

        public async Task<List<UserDto>> GetPendingMembersAsync(UserScope actorScope, CancellationToken ct = default)
        {
            if (actorScope.Role != AppRoles.Admin)
            {
                return new List<UserDto>();
            }

            var query = _context.Users.AsNoTracking()
                .Include(u => u.Church)
                .Include(u => u.Diocese)
                .Include(u => u.Organization)
                .Where(u => u.RoleId == 4 && u.VerificationStatus == "PENDING_VERIFICATION");

            query = actorScope.OrganizationType switch
            {
                OrganizationTypes.Patriarchate => query.Where(_ => false),
                OrganizationTypes.Diocese when actorScope.DioceseId.HasValue =>
                    query.Where(u => u.DioceseId == actorScope.DioceseId.Value),
                OrganizationTypes.Woreda when actorScope.IntermediateUnitId.HasValue =>
                    query.Where(u => u.IntermediateUnitId == actorScope.IntermediateUnitId.Value),
                OrganizationTypes.LocalChurch when actorScope.ChurchId.HasValue =>
                    query.Where(u => u.ChurchId == actorScope.ChurchId.Value),
                _ => query.Where(_ => false)
            };

            return await query
                .OrderByDescending(u => u.Id)
                .Select(u => new UserDto
                {
                    Id = u.Id,
                    Name = u.Name,
                    Email = u.Email,
                    Phone = u.Phone,
                    Address = u.Address,
                    MemberCode = u.MemberCode,
                    VerificationStatus = u.VerificationStatus,
                    IsActive = u.IsActive,
                    RoleId = u.RoleId,
                    RoleName = AppRoles.Member,
                    OrganizationId = u.OrganizationId,
                    OrganizationName = u.Organization != null ? u.Organization.Name : (u.Church != null ? u.Church.Name : null),
                    OrganizationType = OrganizationTypes.LocalChurch,
                    ChurchId = u.ChurchId,
                    ChurchName = u.Church != null ? u.Church.Name : null,
                    DioceseId = u.DioceseId,
                    DioceseName = u.Diocese != null ? u.Diocese.Name : null
                })
                .ToListAsync(ct);
        }

        public async Task<MemberActionResult> ApproveMemberAsync(
            long targetUserId,
            UserScope actorScope,
            CancellationToken ct = default)
        {
            if (actorScope.Role != AppRoles.Admin)
            {
                return new MemberActionResult(false, 403, "FORBIDDEN", "Only authorized staff admins can approve members.");
            }

            var user = await _context.Users.FirstOrDefaultAsync(u => u.Id == targetUserId && u.RoleId == 4, ct);
            if (user == null)
            {
                return new MemberActionResult(false, 404, "MEMBER_NOT_FOUND", "Member account not found.");
            }

            if (!IsMemberInActorScope(actorScope, user))
            {
                return new MemberActionResult(false, 403, "ORG_SCOPE_FORBIDDEN", "Member is outside your organization scope.");
            }

            if (user.VerificationStatus != "PENDING_VERIFICATION")
            {
                return new MemberActionResult(false, 400, "INVALID_STATE", "Only PENDING_VERIFICATION members can be approved.");
            }

            user.VerificationStatus = "APPROVED";
            user.IsActive = true;
            user.ReviewedByUserId = actorScope.UserId;
            user.ReviewedAtUtc = DateTime.UtcNow;
            user.RejectionReason = null;

            _context.Notifications.Add(new Notification
            {
                UserId = user.Id,
                Title = "Membership Approved",
                Message = "Your Local Church membership has been verified and activated. You can now sign in.",
                Type = "MEMBER_APPROVED",
                IsRead = false,
                CreatedAt = DateTime.UtcNow
            });

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = actorScope.UserId,
                Action = "MEMBER_APPROVED",
                TableName = "Users",
                RecordId = user.Id,
                Details = $"Approved Member UserId={user.Id} ChurchId={user.ChurchId}",
                Timestamp = DateTime.UtcNow
            });

            await _context.SaveChangesAsync(ct);
            return new MemberActionResult(true, 200, null, null);
        }

        public async Task<MemberActionResult> RejectMemberAsync(
            long targetUserId,
            string reason,
            UserScope actorScope,
            CancellationToken ct = default)
        {
            if (actorScope.Role != AppRoles.Admin)
            {
                return new MemberActionResult(false, 403, "FORBIDDEN", "Only authorized staff admins can reject members.");
            }

            if (string.IsNullOrWhiteSpace(reason))
            {
                return new MemberActionResult(false, 400, "REASON_REQUIRED", "Rejection reason is required.");
            }

            var user = await _context.Users.FirstOrDefaultAsync(u => u.Id == targetUserId && u.RoleId == 4, ct);
            if (user == null)
            {
                return new MemberActionResult(false, 404, "MEMBER_NOT_FOUND", "Member account not found.");
            }

            if (!IsMemberInActorScope(actorScope, user))
            {
                return new MemberActionResult(false, 403, "ORG_SCOPE_FORBIDDEN", "Member is outside your organization scope.");
            }

            if (user.VerificationStatus != "PENDING_VERIFICATION")
            {
                return new MemberActionResult(false, 400, "INVALID_STATE", "Only PENDING_VERIFICATION members can be rejected.");
            }

            user.VerificationStatus = "REJECTED";
            user.IsActive = false;
            user.RejectionReason = reason.Trim();
            user.ReviewedByUserId = actorScope.UserId;
            user.ReviewedAtUtc = DateTime.UtcNow;

            _context.AuditLogs.Add(new AuditLog
            {
                UserId = actorScope.UserId,
                Action = "MEMBER_REJECTED",
                TableName = "Users",
                RecordId = user.Id,
                Details = $"Rejected Member UserId={user.Id}; Reason={user.RejectionReason}",
                Timestamp = DateTime.UtcNow
            });

            await _context.SaveChangesAsync(ct);
            return new MemberActionResult(true, 200, null, null);
        }

        private static bool IsMemberInActorScope(UserScope actorScope, User member) =>
            actorScope.OrganizationType switch
            {
                OrganizationTypes.Patriarchate => false,
                OrganizationTypes.Diocese => actorScope.DioceseId.HasValue && member.DioceseId == actorScope.DioceseId.Value,
                OrganizationTypes.Woreda => actorScope.IntermediateUnitId.HasValue && member.IntermediateUnitId == actorScope.IntermediateUnitId.Value,
                OrganizationTypes.LocalChurch => actorScope.ChurchId.HasValue && member.ChurchId == actorScope.ChurchId.Value,
                _ => false
            };

        private static string InferOrgTypeFromUser(User user)
        {
            if (user.ChurchId.HasValue) return OrganizationTypes.LocalChurch;
            if (user.IntermediateUnitId.HasValue) return OrganizationTypes.Woreda;
            if (user.DioceseId.HasValue) return OrganizationTypes.Diocese;
            return OrganizationTypes.Patriarchate;
        }
    }
}
