using System.Security.Claims;
using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Services;

public interface IPermissionService
{
    Task<IReadOnlySet<string>> GetEffectivePermissionsAsync(long userId, string role, CancellationToken ct = default);
    Task<bool> HasPermissionAsync(ClaimsPrincipal user, string permission, CancellationToken ct = default);
    Task<bool> GrantPermissionAsync(long targetUserId, string permission, long actorUserId, CancellationToken ct = default);
    Task<bool> RevokePermissionAsync(long targetUserId, string permission, long actorUserId, CancellationToken ct = default);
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
