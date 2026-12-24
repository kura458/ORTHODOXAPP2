using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.DTOs;
using EOC.Finance.API.Models;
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

        [HttpGet("intermediate-units")]
        public async Task<IActionResult> GetIntermediateUnits(CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();

            var query = _context.IntermediateUnits.AsNoTracking();
            if (scope.Role == AppRoles.SynodAdmin)
            {
                return Ok(await query.OrderBy(u => u.Name).ToListAsync(ct));
            }
            if (scope.Role == AppRoles.DioceseAdmin)
            {
                if (!scope.DioceseId.HasValue) return Ok(Array.Empty<object>());
                return Ok(await query.Where(u => u.DioceseId == scope.DioceseId.Value).OrderBy(u => u.Name).ToListAsync(ct));
            }
            if (scope.Role == AppRoles.IntermediateUnitAdmin)
            {
                if (!scope.IntermediateUnitId.HasValue) return Ok(Array.Empty<object>());
                return Ok(await query.Where(u => u.Id == scope.IntermediateUnitId.Value).ToListAsync(ct));
            }

            if (!scope.ChurchId.HasValue) return Ok(Array.Empty<object>());
            var churchUnitId = await _context.Churches.AsNoTracking()
                .Where(c => c.Id == scope.ChurchId.Value)
                .Select(c => c.IntermediateUnitId)
                .FirstOrDefaultAsync(ct);

            if (!churchUnitId.HasValue) return Ok(Array.Empty<object>());
            return Ok(await query.Where(u => u.Id == churchUnitId.Value).ToListAsync(ct));
        }

        [HttpGet("departments")]
        public async Task<IActionResult> GetDepartments(CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();

            var query = _context.ChurchDepartments.AsNoTracking();
            if (scope.DepartmentId.HasValue)
            {
                return Ok(await query.Where(d => d.Id == scope.DepartmentId.Value).OrderBy(d => d.Name).ToListAsync(ct));
            }

            var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
            if (scopedChurchIds != null)
            {
                if (scopedChurchIds.Count == 0) return Ok(Array.Empty<object>());
                query = query.Where(d => scopedChurchIds.Contains(d.ChurchId));
            }

            return Ok(await query.OrderBy(d => d.Name).ToListAsync(ct));
        }

        [Authorize(Roles = AppRoles.SynodAdmin)]
        [HttpPost("dioceses")]
        public async Task<IActionResult> CreateDiocese([FromBody] DioceseDto dto, CancellationToken ct = default)
        {
            if (string.IsNullOrWhiteSpace(dto.Name))
                return BadRequest(new { message = "Diocese name is required." });

            var diocese = new Diocese
            {
                Name = dto.Name.Trim(),
                BishopName = dto.BishopName?.Trim(),
                Description = dto.Description?.Trim()
            };
            _context.Dioceses.Add(diocese);
            await _context.SaveChangesAsync(ct);
            return Ok(diocese);
        }

        [Authorize(Roles = AppRoles.SynodAdmin)]
        [HttpPut("dioceses/{id:long}")]
        public async Task<IActionResult> UpdateDiocese(long id, [FromBody] DioceseDto dto, CancellationToken ct = default)
        {
            var diocese = await _context.Dioceses.FirstOrDefaultAsync(d => d.Id == id, ct);
            if (diocese == null)
                return NotFound(new { message = "Diocese not found." });

            if (!string.IsNullOrWhiteSpace(dto.Name))
                diocese.Name = dto.Name.Trim();
            if (dto.BishopName != null)
                diocese.BishopName = dto.BishopName.Trim();
            if (dto.Description != null)
                diocese.Description = dto.Description.Trim();

            await _context.SaveChangesAsync(ct);
            return Ok(diocese);
        }

        [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin}")]
        [HttpPost("churches")]
        public async Task<IActionResult> CreateChurch([FromBody] ChurchDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (string.IsNullOrWhiteSpace(dto.Name))
                return BadRequest(new { message = "Church name is required." });

            var targetDioceseId = scope.Role == AppRoles.DioceseAdmin
                ? scope.DioceseId ?? dto.DioceseId
                : dto.DioceseId;

            if (scope.Role == AppRoles.DioceseAdmin && scope.DioceseId.HasValue && dto.DioceseId != scope.DioceseId.Value)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "You can only create churches in your assigned diocese." });

            if (!await _context.Dioceses.AnyAsync(d => d.Id == targetDioceseId, ct))
                return BadRequest(new { message = "Target diocese does not exist." });

            var church = new Church
            {
                Name = dto.Name.Trim(),
                Location = dto.Location?.Trim(),
                Latitude = dto.Latitude,
                Longitude = dto.Longitude,
                DioceseId = targetDioceseId,
                IntermediateUnitId = dto.IntermediateUnitId,
                Status = string.IsNullOrWhiteSpace(dto.Status) ? "ACTIVE" : dto.Status.Trim()
            };
            _context.Churches.Add(church);
            await _context.SaveChangesAsync(ct);
            return Ok(church);
        }

        [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin}")]
        [HttpPut("churches/{id:long}")]
        public async Task<IActionResult> UpdateChurch(long id, [FromBody] ChurchDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();

            var church = await _context.Churches.FirstOrDefaultAsync(c => c.Id == id, ct);
            if (church == null)
                return NotFound(new { message = "Church not found." });

            if (scope.Role == AppRoles.DioceseAdmin && (!scope.DioceseId.HasValue || church.DioceseId != scope.DioceseId.Value))
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "You can only update churches in your assigned diocese." });

            if (!string.IsNullOrWhiteSpace(dto.Name))
                church.Name = dto.Name.Trim();
            if (dto.Location != null)
                church.Location = dto.Location.Trim();
            if (dto.DioceseId > 0 && scope.Role == AppRoles.SynodAdmin)
            {
                if (!await _context.Dioceses.AnyAsync(d => d.Id == dto.DioceseId, ct))
                    return BadRequest(new { message = "Target diocese does not exist." });
                church.DioceseId = dto.DioceseId;
            }
            if (dto.IntermediateUnitId.HasValue)
                church.IntermediateUnitId = dto.IntermediateUnitId;

            await _context.SaveChangesAsync(ct);
            return Ok(church);
        }

        [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin}")]
        [HttpPost("intermediate-units")]
        public async Task<IActionResult> CreateIntermediateUnit([FromBody] IntermediateUnitDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (string.IsNullOrWhiteSpace(dto.Name))
                return BadRequest(new { message = "Intermediate unit name is required." });

            var targetDioceseId = scope.Role == AppRoles.DioceseAdmin
                ? scope.DioceseId ?? dto.DioceseId
                : dto.DioceseId;

            if (scope.Role == AppRoles.DioceseAdmin && scope.DioceseId.HasValue && dto.DioceseId != scope.DioceseId.Value)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "You can only create intermediate units in your assigned diocese." });

            if (!await _context.Dioceses.AnyAsync(d => d.Id == targetDioceseId, ct))
                return BadRequest(new { message = "Target diocese does not exist." });

            var unit = new IntermediateUnit
            {
                Name = dto.Name.Trim(),
                DioceseId = targetDioceseId,
                AdministratorName = dto.AdministratorName?.Trim(),
                Description = dto.Description?.Trim(),
                Status = string.IsNullOrWhiteSpace(dto.Status) ? "ACTIVE" : dto.Status.Trim()
            };
            _context.IntermediateUnits.Add(unit);
            await _context.SaveChangesAsync(ct);
            return Ok(unit);
        }

        [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin},{AppRoles.IntermediateUnitAdmin},{AppRoles.ChurchAdmin}")]
        [HttpPost("departments")]
        public async Task<IActionResult> CreateDepartment([FromBody] ChurchDepartmentDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (string.IsNullOrWhiteSpace(dto.Name))
                return BadRequest(new { message = "Department name is required." });

            var targetChurchId = scope.Role == AppRoles.ChurchAdmin
                ? scope.ChurchId ?? dto.ChurchId
                : dto.ChurchId;

            if (scope.Role == AppRoles.ChurchAdmin && scope.ChurchId.HasValue && dto.ChurchId != scope.ChurchId.Value)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "You can only create departments in your assigned church." });

            if (!await _context.Churches.AnyAsync(c => c.Id == targetChurchId, ct))
                return BadRequest(new { message = "Target church does not exist." });

            var dept = new ChurchDepartment
            {
                Name = dto.Name.Trim(),
                ChurchId = targetChurchId,
                ManagerName = dto.ManagerName?.Trim(),
                Description = dto.Description?.Trim(),
                Status = string.IsNullOrWhiteSpace(dto.Status) ? "ACTIVE" : dto.Status.Trim()
            };
            _context.ChurchDepartments.Add(dept);
            await _context.SaveChangesAsync(ct);
            return Ok(dept);
        }
    }
}
