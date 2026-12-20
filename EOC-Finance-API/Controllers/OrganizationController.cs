using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Controllers
{
    [Authorize]
    [ApiController]
    [Route("api/[controller]")]
    [Route("api/v1/[controller]")]
    public class OrganizationController : ControllerBase
    {
        private readonly AppDbContext _context;
        private readonly IChurchScopeService _scopeService;

        public OrganizationController(AppDbContext context, IChurchScopeService scopeService)
        {
            _context = context;
            _scopeService = scopeService;
        }

        [HttpGet("churches")]
        public async Task<IActionResult> GetChurches(CancellationToken ct = default)
        {
            var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
            var query = _context.Churches.AsNoTracking();

            if (scopedChurchIds != null)
            {
                if (scopedChurchIds.Count == 0) return Ok(Array.Empty<object>());
                query = query.Where(c => scopedChurchIds.Contains(c.Id));
            }

            var churches = await query.OrderBy(c => c.Name).ToListAsync(ct);
            return Ok(churches);
        }

        [HttpGet("dioceses")]
        public async Task<IActionResult> GetDioceses(CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();

            if (scope.Role == AppRoles.SynodAdmin)
            {
                return Ok(await _context.Dioceses.AsNoTracking().OrderBy(d => d.Name).ToListAsync(ct));
            }

            if (scope.Role == AppRoles.DioceseAdmin)
            {
                if (!scope.DioceseId.HasValue) return Ok(Array.Empty<object>());
                var dioceses = await _context.Dioceses.AsNoTracking()
                    .Where(d => d.Id == scope.DioceseId.Value)
                    .ToListAsync(ct);
                return Ok(dioceses);
            }

            // Church-level roles see only the diocese of their assigned church
            if (!scope.ChurchId.HasValue) return Ok(Array.Empty<object>());
            var churchDioceseId = await _context.Churches.AsNoTracking()
                .Where(c => c.Id == scope.ChurchId.Value)
                .Select(c => (long?)c.DioceseId)
                .FirstOrDefaultAsync(ct);

            if (!churchDioceseId.HasValue) return Ok(Array.Empty<object>());
            var assignedDiocese = await _context.Dioceses.AsNoTracking()
                .Where(d => d.Id == churchDioceseId.Value)
                .ToListAsync(ct);
            return Ok(assignedDiocese);
        }
    }
}
