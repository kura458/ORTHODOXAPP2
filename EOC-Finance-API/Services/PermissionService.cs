using System.Security.Claims;
using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Services;

public sealed record PermissionOperationResult(bool Succeeded, int StatusCode, string? ErrorCode, string? ErrorMessage);

public interface IPermissionService
{
    Task<IReadOnlySet<string>> GetEffectivePermissionsAsync(long userId, string role, CancellationToken ct = default);
    Task<bool> HasPermissionAsync(ClaimsPrincipal user, string permission, CancellationToken ct = default);
    Task<bool> GrantPermissionAsync(long targetUserId, string permission, long actorUserId, CancellationToken ct = default);
    Task<bool> RevokePermissionAsync(long targetUserId, string permission, long actorUserId, CancellationToken ct = default);
    Task<PermissionOperationResult> SetUserPermissionAsync(ClaimsPrincipal actor, UserScope actorScope, long targetUserId, string permission, bool isGranted, CancellationToken ct = default);
}

/// <summary>
/// Evaluates effective permissions from baseline role permissions plus per-user DB grants/revocations.
/// Querying UserPermissions on each check ensures permission revocations take effect immediately.
/// </summary>
public sealed class PermissionService : IPermissionService
{
    private readonly AppDbContext _context;

    public PermissionService(AppDbContext context)
    {
        _context = context;
    }

    public async Task<IReadOnlySet<string>> GetEffectivePermissionsAsync(long userId, string role, CancellationToken ct = default)
    {
        if (userId <= 0 || !AppRoles.IsKnownRole(role))
        {
            return new HashSet<string>(StringComparer.Ordinal);
        }

        var effective = new HashSet<string>(AppPermissions.GetDefaultPermissionsForRole(role), StringComparer.Ordinal);

        var overrides = await _context.UserPermissions
            .AsNoTracking()
            .Where(p => p.UserId == userId)
            .ToListAsync(ct);

        foreach (var item in overrides)
        {
            if (!AppPermissions.IsKnownPermission(item.Permission))
            {
                continue;
            }

            if (item.IsGranted)
            {
                effective.Add(item.Permission);
            }
            else
            {
                effective.Remove(item.Permission);
            }
        }

        return effective;
    }

    public async Task<bool> HasPermissionAsync(ClaimsPrincipal user, string permission, CancellationToken ct = default)
    {
        if (!AppPermissions.IsKnownPermission(permission))
        {
            return false;
        }

        var userIdStr = user.FindFirstValue(ClaimTypes.NameIdentifier);
        var role = user.FindFirstValue(ClaimTypes.Role);

        if (!long.TryParse(userIdStr, out var userId) || !AppRoles.IsKnownRole(role))
        {
            return false;
        }

        var isActiveAndKnown = await _context.Users
            .AsNoTracking()
            .Where(u => u.Id == userId && u.IsActive)
            .Select(u => (long?)u.RoleId)
            .FirstOrDefaultAsync(ct);

        if (!isActiveAndKnown.HasValue || !AppRoles.TryFromRoleId(isActiveAndKnown.Value, out var dbRole) || dbRole != role)
        {
            return false;
        }

        var effective = await GetEffectivePermissionsAsync(userId, dbRole!, ct);
        return effective.Contains(permission);
    }

    public async Task<bool> GrantPermissionAsync(long targetUserId, string permission, long actorUserId, CancellationToken ct = default)
    {
        return await UpsertOverrideAsync(targetUserId, permission, isGranted: true, actorUserId, "PERMISSION_GRANTED", ct);
    }

    public async Task<bool> RevokePermissionAsync(long targetUserId, string permission, long actorUserId, CancellationToken ct = default)
    {
        return await UpsertOverrideAsync(targetUserId, permission, isGranted: false, actorUserId, "PERMISSION_REVOKED", ct);
    }

    public async Task<PermissionOperationResult> SetUserPermissionAsync(
        ClaimsPrincipal actor,
        UserScope actorScope,
        long targetUserId,
        string permission,
        bool isGranted,
        CancellationToken ct = default)
    {
        if (!await HasPermissionAsync(actor, AppPermissions.ManageUsers, ct))
        {
            return new PermissionOperationResult(false, 403, "PERMISSION_DENIED", "MANAGE_USERS permission is required.");
        }

        if (actorScope.UserId == targetUserId)
        {
            return new PermissionOperationResult(false, 403, "SELF_PERMISSION_CHANGE_FORBIDDEN",
                "Users cannot grant or revoke permissions for their own account.");
        }

        if (!AppPermissions.IsKnownPermission(permission))
        {
            return new PermissionOperationResult(false, 400, "INVALID_PERMISSION", $"Unknown permission '{permission}'.");
        }

        var target = await _context.Users.AsNoTracking().FirstOrDefaultAsync(u => u.Id == targetUserId, ct);
        if (target == null)
        {
            return new PermissionOperationResult(false, 404, "USER_NOT_FOUND", "User not found.");
        }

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
            {
                return new PermissionOperationResult(false, 403, "ROLE_HIERARCHY_FORBIDDEN",
                    $"Role {actorScope.Role} at {actorScope.OrganizationType} cannot modify permissions for {targetRole ?? "unknown role"}.");
            }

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
            {
                return new PermissionOperationResult(false, 403, "ORG_SCOPE_FORBIDDEN",
                    "Target user is outside your assigned organizational scope.");
            }

            if (permission == AppPermissions.ManageOrganization)
            {
                return new PermissionOperationResult(false, 403, "PRIVILEGE_ESCALATION_FORBIDDEN",
                    "Only Patriarchate ADMIN can grant or revoke MANAGE_ORGANIZATION.");
            }

            var actorPermissions = await GetEffectivePermissionsAsync(actorScope.UserId, actorScope.Role, ct);
            if (!actorPermissions.Contains(permission))
            {
                return new PermissionOperationResult(false, 403, "PRIVILEGE_ESCALATION_FORBIDDEN",
                    $"You cannot grant or revoke '{permission}' because you do not hold that permission.");
            }
        }

        var ok = await UpsertOverrideAsync(
            targetUserId,
            permission,
            isGranted,
            actorScope.UserId,
            isGranted ? "PERMISSION_GRANTED" : "PERMISSION_REVOKED",
            ct);

        return ok
            ? new PermissionOperationResult(true, 200, null, null)
            : new PermissionOperationResult(false, 404, "USER_NOT_FOUND", "User not found.");
    }

    private async Task<bool> UpsertOverrideAsync(
        long targetUserId,
        string permission,
        bool isGranted,
        long actorUserId,
        string auditAction,
        CancellationToken ct)
    {
        if (!AppPermissions.IsKnownPermission(permission))
        {
            return false;
        }

        var userExists = await _context.Users.AnyAsync(u => u.Id == targetUserId, ct);
        if (!userExists)
        {
            return false;
        }

        var existing = await _context.UserPermissions
            .FirstOrDefaultAsync(p => p.UserId == targetUserId && p.Permission == permission, ct);

        if (existing == null)
        {
            _context.UserPermissions.Add(new UserPermission
            {
                UserId = targetUserId,
                Permission = permission,
                IsGranted = isGranted,
                GrantedByUserId = actorUserId,
                UpdatedAtUtc = DateTime.UtcNow
            });
        }
        else
        {
            existing.IsGranted = isGranted;
            existing.GrantedByUserId = actorUserId;
            existing.UpdatedAtUtc = DateTime.UtcNow;
        }

        _context.AuditLogs.Add(new AuditLog
        {
            UserId = actorUserId,
            Action = auditAction,
            TableName = "UserPermissions",
            RecordId = targetUserId,
            Details = $"TargetUserId={targetUserId}; Permission={permission}; IsGranted={isGranted}",
            Timestamp = DateTime.UtcNow
        });

        await _context.SaveChangesAsync(ct);
        return true;
    }
}
