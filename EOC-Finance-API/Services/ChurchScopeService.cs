using System.Security.Claims;
using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Services;

public sealed record UserScope(
    long UserId,
    string Role,
    long? ChurchId,
    long? DioceseId,
    long? IntermediateUnitId = null,
    long? DepartmentId = null);

public interface IChurchScopeService
{
    UserScope? GetUserScope(ClaimsPrincipal user);
    Task<bool> CanAccessChurchAsync(ClaimsPrincipal user, long targetChurchId, CancellationToken ct = default);
    Task<bool> CanAccessIntermediateUnitAsync(ClaimsPrincipal user, long targetIntermediateUnitId, CancellationToken ct = default);
    Task<bool> CanAccessDepartmentAsync(ClaimsPrincipal user, long targetDepartmentId, CancellationToken ct = default);
    Task<bool> CanReadChurchFinancialsAsync(ClaimsPrincipal user, long targetChurchId, CancellationToken ct = default);
    Task<IReadOnlyList<long>?> GetScopedChurchIdsAsync(ClaimsPrincipal user, CancellationToken ct = default);
}

/// <summary>
/// Enforces server-side 5-level ecclesiastical hierarchy ownership (Synod -> Diocese ->
/// IntermediateUnit -> Church -> ChurchDepartment) using authenticated JWT claims.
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
        var role = user.FindFirst(ClaimTypes.Role)?.Value;

        if (!long.TryParse(userIdStr, out var userId) || string.IsNullOrWhiteSpace(role) || !AppRoles.IsKnownRole(role))
        {
            return null;
        }

        long? churchId = long.TryParse(user.FindFirst("ChurchId")?.Value, out var cid) ? cid : null;
        long? dioceseId = long.TryParse(user.FindFirst("DioceseId")?.Value, out var did) ? did : null;
        long? intermediateUnitId = long.TryParse(user.FindFirst("IntermediateUnitId")?.Value, out var iuid) ? iuid : null;
        long? departmentId = long.TryParse(user.FindFirst("DepartmentId")?.Value, out var deptId) ? deptId : null;

        return new UserScope(userId, role, churchId, dioceseId, intermediateUnitId, departmentId);
    }

    public async Task<bool> CanAccessChurchAsync(ClaimsPrincipal user, long targetChurchId, CancellationToken ct = default)
    {
        var scope = GetUserScope(user);
        if (scope == null || targetChurchId <= 0)
        {
            return false;
        }

        if (scope.Role == AppRoles.SynodAdmin)
        {
            return await _context.Churches.AnyAsync(c => c.Id == targetChurchId, ct);
        }

        if (scope.Role == AppRoles.DioceseAdmin)
        {
            return scope.DioceseId.HasValue && await _context.Churches.AnyAsync(
                c => c.Id == targetChurchId && c.DioceseId == scope.DioceseId.Value, ct);
        }

        if (scope.Role == AppRoles.IntermediateUnitAdmin)
        {
            return scope.IntermediateUnitId.HasValue && await _context.Churches.AnyAsync(
                c => c.Id == targetChurchId && c.IntermediateUnitId == scope.IntermediateUnitId.Value, ct);
        }

        if (scope.Role == AppRoles.FinancialController)
        {
            return await CanFinancialControllerAccessChurchAsync(scope, targetChurchId, ct);
        }

        if (scope.Role is AppRoles.ChurchAdmin or AppRoles.Treasurer or AppRoles.Member)
        {
            return scope.ChurchId.HasValue && scope.ChurchId.Value == targetChurchId;
        }

        return false;
    }

    private async Task<bool> CanFinancialControllerAccessChurchAsync(UserScope scope, long targetChurchId, CancellationToken ct)
    {
        if (scope.DepartmentId.HasValue)
        {
            return await _context.ChurchDepartments.AsNoTracking().AnyAsync(
                d => d.Id == scope.DepartmentId.Value && d.ChurchId == targetChurchId, ct);
        }

        if (scope.ChurchId.HasValue)
        {
            return scope.ChurchId.Value == targetChurchId;
        }

        if (scope.IntermediateUnitId.HasValue)
        {
            return await _context.Churches.AsNoTracking().AnyAsync(
                c => c.Id == targetChurchId && c.IntermediateUnitId == scope.IntermediateUnitId.Value, ct);
        }

        if (scope.DioceseId.HasValue)
        {
            return await _context.Churches.AsNoTracking().AnyAsync(
                c => c.Id == targetChurchId && c.DioceseId == scope.DioceseId.Value, ct);
        }

        return false;
    }

    public async Task<bool> CanAccessIntermediateUnitAsync(ClaimsPrincipal user, long targetIntermediateUnitId, CancellationToken ct = default)
    {
        var scope = GetUserScope(user);
        if (scope == null || targetIntermediateUnitId <= 0)
        {
            return false;
        }

        if (scope.Role == AppRoles.SynodAdmin)
        {
            return await _context.IntermediateUnits.AnyAsync(u => u.Id == targetIntermediateUnitId, ct);
        }

        if (scope.Role == AppRoles.DioceseAdmin)
        {
            return scope.DioceseId.HasValue && await _context.IntermediateUnits.AnyAsync(
                u => u.Id == targetIntermediateUnitId && u.DioceseId == scope.DioceseId.Value, ct);
        }

        if (scope.Role == AppRoles.IntermediateUnitAdmin ||
            (scope.Role == AppRoles.FinancialController && scope.IntermediateUnitId.HasValue && !scope.ChurchId.HasValue && !scope.DepartmentId.HasValue))
        {
            return scope.IntermediateUnitId.HasValue && scope.IntermediateUnitId.Value == targetIntermediateUnitId;
        }

        if (scope.Role == AppRoles.FinancialController && scope.DioceseId.HasValue && !scope.IntermediateUnitId.HasValue && !scope.ChurchId.HasValue && !scope.DepartmentId.HasValue)
        {
            return await _context.IntermediateUnits.AsNoTracking().AnyAsync(
                u => u.Id == targetIntermediateUnitId && u.DioceseId == scope.DioceseId.Value, ct);
        }

        return false;
    }

    public async Task<bool> CanAccessDepartmentAsync(ClaimsPrincipal user, long targetDepartmentId, CancellationToken ct = default)
    {
        var scope = GetUserScope(user);
        if (scope == null || targetDepartmentId <= 0)
        {
            return false;
        }

        var departmentChurchId = await _context.ChurchDepartments
            .AsNoTracking()
            .Where(d => d.Id == targetDepartmentId)
            .Select(d => (long?)d.ChurchId)
            .FirstOrDefaultAsync(ct);

        if (!departmentChurchId.HasValue)
        {
            return false;
        }

        if (scope.DepartmentId.HasValue)
        {
            return scope.DepartmentId.Value == targetDepartmentId &&
                   (!scope.ChurchId.HasValue || departmentChurchId.Value == scope.ChurchId.Value);
        }

        return await CanAccessChurchAsync(user, departmentChurchId.Value, ct);
    }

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
    /// Returns null for SYNOD_ADMIN (unrestricted), or the list of accessible ChurchIds for scoped roles.
    /// </summary>
    public async Task<IReadOnlyList<long>?> GetScopedChurchIdsAsync(ClaimsPrincipal user, CancellationToken ct = default)
    {
        var scope = GetUserScope(user);
        if (scope == null)
        {
            return Array.Empty<long>();
        }

        if (scope.Role == AppRoles.SynodAdmin)
        {
            return null;
        }

        if (scope.Role == AppRoles.DioceseAdmin)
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

        if (scope.Role == AppRoles.IntermediateUnitAdmin)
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

        if (scope.Role == AppRoles.FinancialController)
        {
            if (scope.DepartmentId.HasValue)
            {
                return await _context.ChurchDepartments
                    .Where(d => d.Id == scope.DepartmentId.Value)
                    .Select(d => d.ChurchId)
                    .Distinct()
                    .ToListAsync(ct);
            }

            if (scope.ChurchId.HasValue)
            {
                return new[] { scope.ChurchId.Value };
            }

            if (scope.IntermediateUnitId.HasValue)
            {
                return await _context.Churches
                    .Where(c => c.IntermediateUnitId == scope.IntermediateUnitId.Value)
                    .Select(c => c.Id)
                    .ToListAsync(ct);
            }

            if (scope.DioceseId.HasValue)
            {
                return await _context.Churches
                    .Where(c => c.DioceseId == scope.DioceseId.Value)
                    .Select(c => c.Id)
                    .ToListAsync(ct);
            }

            return Array.Empty<long>();
        }

        return scope.ChurchId.HasValue
            ? new[] { scope.ChurchId.Value }
            : Array.Empty<long>();
    }
}
