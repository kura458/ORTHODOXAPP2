using System.Security.Claims;
using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Services;

public sealed record UserScope(
    long UserId,
    string Role,
    long? ChurchId,
    long? DioceseId,
    long? IntermediateUnitId = null,
    long? DepartmentId = null,
    long? OrganizationId = null,
    string? OrganizationType = null);

public interface IChurchScopeService
{
    UserScope? GetUserScope(ClaimsPrincipal user);
    bool IsPatriarchateStaff(ClaimsPrincipal user);
    bool IsDioceseOrPatriarchateStaff(ClaimsPrincipal user);
    Task<bool> CanAccessOrganizationAsync(ClaimsPrincipal user, long targetOrganizationId, CancellationToken ct = default);
    Task<IReadOnlyList<long>?> GetScopedOrganizationIdsAsync(ClaimsPrincipal user, CancellationToken ct = default);
    Task<bool> CanAccessChurchAsync(ClaimsPrincipal user, long targetChurchId, CancellationToken ct = default);
    Task<bool> CanAccessIntermediateUnitAsync(ClaimsPrincipal user, long targetIntermediateUnitId, CancellationToken ct = default);
    Task<bool> CanAccessDepartmentAsync(ClaimsPrincipal user, long targetDepartmentId, CancellationToken ct = default);
    Task<bool> CanReadChurchFinancialsAsync(ClaimsPrincipal user, long targetChurchId, CancellationToken ct = default);
    Task<IReadOnlyList<long>?> GetScopedChurchIdsAsync(ClaimsPrincipal user, CancellationToken ct = default);
}

/// <summary>
/// Enforces server-side 4-level ecclesiastical hierarchy ownership (SRS Sec 2 & 3):
/// PATRIARCHATE -> DIOCESE -> WOREDA -> LOCAL_CHURCH
/// using Role + Organization Scope (OrganizationId / OrganizationType) + Permission.
/// </summary>
public sealed class ChurchScopeService : IChurchScopeService
{
    private readonly AppDbContext _context;

    public ChurchScopeService(AppDbContext context)
    {
        _context = context;
    }

    public UserScope? GetUserScope(ClaimsPrincipal user)
    {
        var userIdStr = user.FindFirst(ClaimTypes.NameIdentifier)?.Value;
        var rawRole = user.FindFirst(ClaimTypes.Role)?.Value;
        var role = AppRoles.NormalizeRole(rawRole);

        if (!long.TryParse(userIdStr, out var userId) || role == null)
        {
            return null;
        }

        long? churchId = long.TryParse(user.FindFirst("ChurchId")?.Value, out var cid) ? cid : null;
        long? dioceseId = long.TryParse(user.FindFirst("DioceseId")?.Value, out var did) ? did : null;
        long? intermediateUnitId = long.TryParse(user.FindFirst("IntermediateUnitId")?.Value, out var iuid) ? iuid : null;
        long? departmentId = null; // ChurchDepartment removed from hierarchy and RBAC
        long? organizationId = long.TryParse(user.FindFirst("OrganizationId")?.Value, out var oid) ? oid : null;
        var organizationType = user.FindFirst("OrganizationType")?.Value;

        if (string.IsNullOrWhiteSpace(organizationType))
        {
            organizationType = InferOrganizationType(churchId, intermediateUnitId, dioceseId, rawRole);
        }

        return new UserScope(userId, role, churchId, dioceseId, intermediateUnitId, departmentId, organizationId, organizationType);
    }

    private static string InferOrganizationType(long? churchId, long? intermediateUnitId, long? dioceseId, string? rawRole)
    {
        if (churchId.HasValue) return OrganizationTypes.LocalChurch;
        if (intermediateUnitId.HasValue) return OrganizationTypes.Woreda;
        if (dioceseId.HasValue) return OrganizationTypes.Diocese;
        if (string.Equals(rawRole, AppRoles.LegacySynodAdmin, StringComparison.OrdinalIgnoreCase))
            return OrganizationTypes.Patriarchate;
        return OrganizationTypes.Patriarchate;
    }

    public bool IsPatriarchateStaff(ClaimsPrincipal user)
    {
        var scope = GetUserScope(user);
        return scope != null &&
               scope.Role != AppRoles.Member &&
               scope.OrganizationType == OrganizationTypes.Patriarchate;
    }

    public bool IsDioceseOrPatriarchateStaff(ClaimsPrincipal user)
    {
        var scope = GetUserScope(user);
        return scope != null &&
               scope.Role != AppRoles.Member &&
               scope.OrganizationType is OrganizationTypes.Patriarchate or OrganizationTypes.Diocese;
    }

    public async Task<bool> CanAccessOrganizationAsync(ClaimsPrincipal user, long targetOrganizationId, CancellationToken ct = default)
    {
        var scope = GetUserScope(user);
        if (scope == null || targetOrganizationId <= 0)
        {
            return false;
        }

        if (scope.OrganizationType == OrganizationTypes.Patriarchate && scope.Role != AppRoles.Member)
        {
            return await _context.Organizations.AsNoTracking().AnyAsync(o => o.Id == targetOrganizationId, ct);
        }

        if (!scope.OrganizationId.HasValue)
        {
            return false;
        }

        var scopedIds = await GetScopedOrganizationIdsAsync(user, ct);
        return scopedIds == null || scopedIds.Contains(targetOrganizationId);
    }

    public async Task<IReadOnlyList<long>?> GetScopedOrganizationIdsAsync(ClaimsPrincipal user, CancellationToken ct = default)
    {
        var scope = GetUserScope(user);
        if (scope == null)
        {
            return Array.Empty<long>();
        }

        if (scope.Role == AppRoles.Cashier)
        {
            return scope.OrganizationId.HasValue
                ? new[] { scope.OrganizationId.Value }
                : Array.Empty<long>();
        }

        if (scope.OrganizationType == OrganizationTypes.Patriarchate && scope.Role != AppRoles.Member)
        {
            return null; // Unrestricted national Patriarchate scope
        }

        if (!scope.OrganizationId.HasValue)
        {
            return Array.Empty<long>();
        }

        var allOrgs = await _context.Organizations.AsNoTracking()
            .Select(o => new { o.Id, o.ParentOrganizationId })
            .ToListAsync(ct);

        var childrenByParent = allOrgs
            .Where(o => o.ParentOrganizationId.HasValue)
            .GroupBy(o => o.ParentOrganizationId!.Value)
            .ToDictionary(g => g.Key, g => g.Select(x => x.Id).ToList());

        var result = new HashSet<long>();
        var queue = new Queue<long>();
        if (allOrgs.Any(o => o.Id == scope.OrganizationId.Value))
        {
            result.Add(scope.OrganizationId.Value);
            queue.Enqueue(scope.OrganizationId.Value);
        }

        while (queue.Count > 0)
        {
            var current = queue.Dequeue();
            if (childrenByParent.TryGetValue(current, out var kids))
            {
                foreach (var kid in kids)
                {
                    if (result.Add(kid))
                    {
                        queue.Enqueue(kid);
                    }
                }
            }
        }

        return result.ToList();
    }

    public async Task<bool> CanAccessChurchAsync(ClaimsPrincipal user, long targetChurchId, CancellationToken ct = default)
    {
        var scope = GetUserScope(user);
        if (scope == null || targetChurchId <= 0)
        {
            return false;
        }

        if (scope.OrganizationType == OrganizationTypes.Patriarchate && scope.Role != AppRoles.Member)
        {
            return await _context.Churches.AnyAsync(c => c.Id == targetChurchId, ct);
        }

        if (scope.Role == AppRoles.Member || scope.OrganizationType == OrganizationTypes.LocalChurch)
        {
            return scope.ChurchId.HasValue && scope.ChurchId.Value == targetChurchId;
        }

        if (scope.OrganizationType == OrganizationTypes.Woreda)
        {
            return scope.IntermediateUnitId.HasValue && await _context.Churches.AsNoTracking().AnyAsync(
                c => c.Id == targetChurchId && c.IntermediateUnitId == scope.IntermediateUnitId.Value, ct);
        }

        if (scope.OrganizationType == OrganizationTypes.Diocese)
        {
            return scope.DioceseId.HasValue && await _context.Churches.AsNoTracking().AnyAsync(
                c => c.Id == targetChurchId && c.DioceseId == scope.DioceseId.Value, ct);
        }

        return scope.ChurchId.HasValue && scope.ChurchId.Value == targetChurchId;
    }

    public async Task<bool> CanAccessIntermediateUnitAsync(ClaimsPrincipal user, long targetIntermediateUnitId, CancellationToken ct = default)
    {
        var scope = GetUserScope(user);
        if (scope == null || targetIntermediateUnitId <= 0 || scope.Role == AppRoles.Member)
        {
            return false;
        }

        if (scope.Role == AppRoles.Cashier)
        {
            return scope.IntermediateUnitId.HasValue && scope.IntermediateUnitId.Value == targetIntermediateUnitId;
        }

        if (scope.OrganizationType == OrganizationTypes.Patriarchate)
        {
            return await _context.IntermediateUnits.AnyAsync(u => u.Id == targetIntermediateUnitId, ct);
        }

        if (scope.OrganizationType == OrganizationTypes.Diocese)
        {
            return scope.DioceseId.HasValue && await _context.IntermediateUnits.AnyAsync(
                u => u.Id == targetIntermediateUnitId && u.DioceseId == scope.DioceseId.Value, ct);
        }

        if (scope.OrganizationType == OrganizationTypes.Woreda)
        {
            return scope.IntermediateUnitId.HasValue && scope.IntermediateUnitId.Value == targetIntermediateUnitId;
        }

        return false;
    }

    public Task<bool> CanAccessDepartmentAsync(ClaimsPrincipal user, long targetDepartmentId, CancellationToken ct = default)
        => Task.FromResult(false);

    /// <summary>
    /// Checks church scope AND confirms the caller holds a financial/administrative role.
    /// Church membership alone (MEMBER) does not grant church-wide financial read access.
    /// </summary>
    public async Task<bool> CanReadChurchFinancialsAsync(ClaimsPrincipal user, long targetChurchId, CancellationToken ct = default)
    {
        var scope = GetUserScope(user);
        if (scope == null || !AppRoles.IsFinancialStaff(scope.Role))
        {
            return false;
        }

        return await CanAccessChurchAsync(user, targetChurchId, ct);
    }

    /// <summary>
    /// Returns null for PATRIARCHATE staff (unrestricted), or the list of accessible ChurchIds for scoped roles.
    /// </summary>
    public async Task<IReadOnlyList<long>?> GetScopedChurchIdsAsync(ClaimsPrincipal user, CancellationToken ct = default)
    {
        var scope = GetUserScope(user);
        if (scope == null)
        {
            return Array.Empty<long>();
        }

        if (scope.Role == AppRoles.Cashier)
        {
            return scope.OrganizationId.HasValue
                ? new[] { scope.OrganizationId.Value }
                : Array.Empty<long>();
        }

        if (scope.OrganizationType == OrganizationTypes.Patriarchate && scope.Role != AppRoles.Member)
        {
            return null;
        }

        if (scope.Role == AppRoles.Member || scope.OrganizationType == OrganizationTypes.LocalChurch)
        {
            return scope.ChurchId.HasValue
                ? new[] { scope.ChurchId.Value }
                : Array.Empty<long>();
        }

        if (scope.Role == AppRoles.Cashier)
        {
            // 4.2 CASHIER scope: Own organization only; no subordinate church access by default.
            return scope.ChurchId.HasValue
                ? new[] { scope.ChurchId.Value }
                : Array.Empty<long>();
        }

        if (scope.OrganizationType == OrganizationTypes.Woreda)
        {
            if (!scope.IntermediateUnitId.HasValue)
            {
                return Array.Empty<long>();
            }

            return await _context.Churches
                .Where(c => c.IntermediateUnitId == scope.IntermediateUnitId.Value)
                .Select(c => c.Id)
                .ToListAsync(ct);
        }

        if (scope.OrganizationType == OrganizationTypes.Diocese)
        {
            if (!scope.DioceseId.HasValue)
            {
                return Array.Empty<long>();
            }

            return await _context.Churches
                .Where(c => c.DioceseId == scope.DioceseId.Value)
                .Select(c => c.Id)
                .ToListAsync(ct);
        }

        return scope.ChurchId.HasValue
            ? new[] { scope.ChurchId.Value }
            : Array.Empty<long>();
    }
}
