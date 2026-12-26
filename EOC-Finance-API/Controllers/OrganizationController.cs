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

        [HttpGet("organizations")]
        public async Task<IActionResult> GetOrganizations(
            [FromQuery] string? type = null,
            [FromQuery] long? parentId = null,
            CancellationToken ct = default)
        {
            var scopedIds = await _scopeService.GetScopedOrganizationIdsAsync(User, ct);
            var query = _context.Organizations
                .AsNoTracking()
                .Include(o => o.ParentOrganization)
                .Where(o => o.Status != "INACTIVE")
                .AsQueryable();

            if (scopedIds != null)
            {
                if (scopedIds.Count == 0) return Ok(Array.Empty<OrganizationDto>());
                query = query.Where(o => scopedIds.Contains(o.Id));
            }

            if (!string.IsNullOrWhiteSpace(type))
            {
                var normalizedType = type.Trim().ToUpperInvariant();
                query = query.Where(o => o.OrganizationType == normalizedType);
            }

            if (parentId.HasValue)
            {
                query = query.Where(o => o.ParentOrganizationId == parentId.Value);
            }

            var items = await query
                .OrderBy(o => o.OrganizationType)
                .ThenBy(o => o.Name)
                .Select(o => new OrganizationDto
                {
                    Id = o.Id,
                    Name = o.Name,
                    OrganizationType = o.OrganizationType,
                    ParentOrganizationId = o.ParentOrganizationId,
                    ParentOrganizationName = o.ParentOrganization != null ? o.ParentOrganization.Name : null,
                    Location = o.Location,
                    ContactInformation = o.ContactInformation,
                    LeaderName = o.LeaderName,
                    Status = o.Status,
                    CreatedDate = o.CreatedDate,
                    CreatedBy = o.CreatedBy,
                    LegacyDioceseId = o.LegacyDioceseId,
                    LegacyIntermediateUnitId = o.LegacyIntermediateUnitId,
                    LegacyChurchId = o.LegacyChurchId
                })
                .ToListAsync(ct);

            return Ok(items);
        }

        [Authorize(Roles = AppRoles.Admin)]
        [HttpPost("organizations")]
        public async Task<IActionResult> CreateOrganization([FromBody] CreateOrganizationDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (string.IsNullOrWhiteSpace(dto.Name))
                return BadRequest(new { message = "Organization name is required." });

            var orgType = dto.OrganizationType.Trim().ToUpperInvariant();
            if (!OrganizationTypes.IsValid(orgType))
                return BadRequest(new { message = "Invalid OrganizationType. Allowed: PATRIARCHATE, DIOCESE, WOREDA, LOCAL_CHURCH." });

            if (scope.OrganizationType == OrganizationTypes.Patriarchate && orgType == OrganizationTypes.LocalChurch)
                return StatusCode(StatusCodes.Status403Forbidden, new { code = "LOCAL_CHURCH_SCOPE_FORBIDDEN", message = "Patriarchate admins cannot directly create Local Churches; delegate via Diocese or Woreda admins." });

            if (scope.OrganizationType == OrganizationTypes.LocalChurch)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "Local church admins cannot create child organizations." });

            if (scope.OrganizationType == OrganizationTypes.Diocese && orgType is OrganizationTypes.Patriarchate or OrganizationTypes.Diocese)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "Diocese admins can only create WOREDA or LOCAL_CHURCH." });

            if (scope.OrganizationType == OrganizationTypes.Woreda && orgType != OrganizationTypes.LocalChurch)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "Woreda admins can only create LOCAL_CHURCH." });

            if (dto.ParentOrganizationId.HasValue && !await _scopeService.CanAccessOrganizationAsync(User, dto.ParentOrganizationId.Value, ct))
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "Parent organization is outside your scope." });

            var effectiveParentId = orgType == OrganizationTypes.Patriarchate
                ? null
                : (dto.ParentOrganizationId ?? scope.OrganizationId);

            if (effectiveParentId.HasValue)
            {
                var parentOrg = await _context.Organizations.AsNoTracking()
                    .FirstOrDefaultAsync(o => o.Id == effectiveParentId.Value && o.Status != "INACTIVE", ct);
                if (parentOrg == null)
                    return BadRequest(new { code = "INVALID_PARENT_ORGANIZATION", message = "Parent organization does not exist." });

                var expectedParentType = orgType switch
                {
                    OrganizationTypes.Diocese => OrganizationTypes.Patriarchate,
                    OrganizationTypes.Woreda => OrganizationTypes.Diocese,
                    OrganizationTypes.LocalChurch => OrganizationTypes.Woreda,
                    _ => null
                };
                if (expectedParentType != null && parentOrg.OrganizationType != expectedParentType)
                {
                    return BadRequest(new
                    {
                        code = "INVALID_HIERARCHY_RELATIONSHIP",
                        message = $"{orgType} must belong to a {expectedParentType} parent organization."
                    });
                }
            }

            var org = new Organization
            {
                Name = dto.Name.Trim(),
                OrganizationType = orgType,
                ParentOrganizationId = effectiveParentId,
                Location = dto.Location?.Trim(),
                ContactInformation = dto.ContactInformation?.Trim(),
                LeaderName = dto.LeaderName?.Trim(),
                Status = string.IsNullOrWhiteSpace(dto.Status) ? "ACTIVE" : dto.Status.Trim(),
                CreatedDate = DateTime.UtcNow,
                CreatedBy = scope.UserId
            };

            _context.Organizations.Add(org);
            await _context.SaveChangesAsync(ct);

            return Ok(new OrganizationDto
            {
                Id = org.Id,
                Name = org.Name,
                OrganizationType = org.OrganizationType,
                ParentOrganizationId = org.ParentOrganizationId,
                Location = org.Location,
                ContactInformation = org.ContactInformation,
                LeaderName = org.LeaderName,
                Status = org.Status,
                CreatedDate = org.CreatedDate,
                CreatedBy = org.CreatedBy
            });
        }

        [HttpGet("churches")]
        public async Task<IActionResult> GetChurches(CancellationToken ct = default)
        {
            var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
            var query = _context.Churches.AsNoTracking().Where(c => c.Status != "INACTIVE");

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

            if (scope.OrganizationType == OrganizationTypes.Patriarchate && scope.Role != AppRoles.Member)
            {
                var inactiveDioceseIds = await _context.Organizations.AsNoTracking()
                    .Where(o => o.LegacyDioceseId.HasValue && o.Status == "INACTIVE")
                    .Select(o => o.LegacyDioceseId!.Value)
                    .ToListAsync(ct);
                return Ok(await _context.Dioceses.AsNoTracking()
                    .Where(d => !inactiveDioceseIds.Contains(d.Id))
                    .OrderBy(d => d.Name)
                    .ToListAsync(ct));
            }

            if (scope.DioceseId.HasValue)
            {
                var dioceses = await _context.Dioceses.AsNoTracking()
                    .Where(d => d.Id == scope.DioceseId.Value)
                    .ToListAsync(ct);
                return Ok(dioceses);
            }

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

            if (scope.OrganizationType == OrganizationTypes.Patriarchate && scope.Role != AppRoles.Member)
            {
                return Ok(await _context.IntermediateUnits.AsNoTracking().OrderBy(u => u.Name).ToListAsync(ct));
            }

            if (scope.IntermediateUnitId.HasValue)
            {
                var unit = await _context.IntermediateUnits.AsNoTracking()
                    .Where(u => u.Id == scope.IntermediateUnitId.Value)
                    .ToListAsync(ct);
                return Ok(unit);
            }

            if (scope.DioceseId.HasValue)
            {
                var units = await _context.IntermediateUnits.AsNoTracking()
                    .Where(u => u.DioceseId == scope.DioceseId.Value)
                    .OrderBy(u => u.Name)
                    .ToListAsync(ct);
                return Ok(units);
            }

            if (!scope.ChurchId.HasValue) return Ok(Array.Empty<object>());
            var churchUnitId = await _context.Churches.AsNoTracking()
                .Where(c => c.Id == scope.ChurchId.Value)
                .Select(c => c.IntermediateUnitId)
                .FirstOrDefaultAsync(ct);

            if (!churchUnitId.HasValue) return Ok(Array.Empty<object>());
            var assignedUnit = await _context.IntermediateUnits.AsNoTracking()
                .Where(u => u.Id == churchUnitId.Value)
                .ToListAsync(ct);
            return Ok(assignedUnit);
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

        [Authorize(Roles = AppRoles.Admin)]
        [HttpPost("dioceses")]
        public async Task<IActionResult> CreateDiocese([FromBody] DioceseDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (scope.OrganizationType != OrganizationTypes.Patriarchate)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "Only Patriarchate admin can create dioceses." });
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

            var patriarchateId = await _context.Organizations
                .Where(o => o.OrganizationType == OrganizationTypes.Patriarchate)
                .Select(o => (long?)o.Id)
                .FirstOrDefaultAsync(ct);

            _context.Organizations.Add(new Organization
            {
                Name = diocese.Name,
                OrganizationType = OrganizationTypes.Diocese,
                ParentOrganizationId = patriarchateId,
                LeaderName = diocese.BishopName,
                Status = "ACTIVE",
                CreatedDate = DateTime.UtcNow,
                CreatedBy = scope.UserId,
                LegacyDioceseId = diocese.Id
            });
            await _context.SaveChangesAsync(ct);

            return Ok(diocese);
        }

        [Authorize(Roles = AppRoles.Admin)]
        [HttpPut("dioceses/{id:long}")]
        public async Task<IActionResult> UpdateDiocese(long id, [FromBody] DioceseDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (scope.OrganizationType != OrganizationTypes.Patriarchate)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "Only Patriarchate admin can update dioceses." });

            var diocese = await _context.Dioceses.FirstOrDefaultAsync(d => d.Id == id, ct);
            if (diocese == null)
                return NotFound(new { message = "Diocese not found." });

            if (!string.IsNullOrWhiteSpace(dto.Name))
                diocese.Name = dto.Name.Trim();
            if (dto.BishopName != null)
                diocese.BishopName = dto.BishopName.Trim();
            if (dto.Description != null)
                diocese.Description = dto.Description.Trim();

            var org = await _context.Organizations.FirstOrDefaultAsync(o => o.LegacyDioceseId == id, ct);
            if (org != null)
            {
                org.Name = diocese.Name;
                org.LeaderName = diocese.BishopName;
            }

            await _context.SaveChangesAsync(ct);
            return Ok(diocese);
        }

        [Authorize(Roles = AppRoles.Admin)]
        [HttpPost("churches")]
        public async Task<IActionResult> CreateChurch([FromBody] ChurchDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (scope.OrganizationType == OrganizationTypes.Patriarchate)
                return StatusCode(StatusCodes.Status403Forbidden, new { code = "LOCAL_CHURCH_SCOPE_FORBIDDEN", message = "Patriarchate admins cannot directly create Local Churches; delegate via Diocese or Woreda admins." });
            if (scope.OrganizationType == OrganizationTypes.LocalChurch)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "Local church admin cannot create churches." });
            if (string.IsNullOrWhiteSpace(dto.Name))
                return BadRequest(new { message = "Church name is required." });

            var targetDioceseId = scope.OrganizationType switch
            {
                OrganizationTypes.Diocese => scope.DioceseId ?? dto.DioceseId,
                OrganizationTypes.Woreda => scope.DioceseId ?? dto.DioceseId,
                _ => dto.DioceseId
            };
            var targetUnitId = scope.OrganizationType == OrganizationTypes.Woreda
                ? scope.IntermediateUnitId ?? dto.IntermediateUnitId
                : dto.IntermediateUnitId;

            if (scope.OrganizationType == OrganizationTypes.Diocese && scope.DioceseId.HasValue && dto.DioceseId != scope.DioceseId.Value)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "You can only create churches in your assigned diocese." });

            if (scope.OrganizationType == OrganizationTypes.Woreda &&
                (!scope.IntermediateUnitId.HasValue || (dto.IntermediateUnitId.HasValue && dto.IntermediateUnitId.Value != scope.IntermediateUnitId.Value)))
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "You can only create churches in your assigned woreda." });

            if (!await _context.Dioceses.AnyAsync(d => d.Id == targetDioceseId, ct))
                return BadRequest(new { message = "Target diocese does not exist." });

            var church = new Church
            {
                Name = dto.Name.Trim(),
                Location = dto.Location?.Trim(),
                Latitude = dto.Latitude,
                Longitude = dto.Longitude,
                DioceseId = targetDioceseId,
                IntermediateUnitId = targetUnitId,
                Status = string.IsNullOrWhiteSpace(dto.Status) ? "ACTIVE" : dto.Status.Trim()
            };
            _context.Churches.Add(church);
            await _context.SaveChangesAsync(ct);

            long? parentOrgId = null;
            if (church.IntermediateUnitId.HasValue)
            {
                parentOrgId = await _context.Organizations
                    .Where(o => o.LegacyIntermediateUnitId == church.IntermediateUnitId.Value)
                    .Select(o => (long?)o.Id)
                    .FirstOrDefaultAsync(ct);
            }
            parentOrgId ??= await _context.Organizations
                .Where(o => o.LegacyDioceseId == church.DioceseId)
                .Select(o => (long?)o.Id)
                .FirstOrDefaultAsync(ct);

            _context.Organizations.Add(new Organization
            {
                Name = church.Name,
                OrganizationType = OrganizationTypes.LocalChurch,
                ParentOrganizationId = parentOrgId,
                Location = church.Location,
                Status = church.Status,
                CreatedDate = DateTime.UtcNow,
                CreatedBy = scope.UserId,
                LegacyChurchId = church.Id
            });
            await _context.SaveChangesAsync(ct);

            return Ok(church);
        }

        [Authorize(Roles = AppRoles.Admin)]
        [HttpPut("churches/{id:long}")]
        public async Task<IActionResult> UpdateChurch(long id, [FromBody] ChurchDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (scope.OrganizationType == OrganizationTypes.Patriarchate)
                return StatusCode(StatusCodes.Status403Forbidden, new { code = "LOCAL_CHURCH_SCOPE_FORBIDDEN", message = "Patriarchate admins cannot directly update Local Churches; delegate via Diocese or Woreda admins." });
            if (scope.OrganizationType == OrganizationTypes.LocalChurch)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "Local church admin cannot update churches." });

            var church = await _context.Churches.FirstOrDefaultAsync(c => c.Id == id, ct);
            if (church == null)
                return NotFound(new { message = "Church not found." });

            if (scope.OrganizationType == OrganizationTypes.Diocese && (!scope.DioceseId.HasValue || church.DioceseId != scope.DioceseId.Value))
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "You can only update churches in your assigned diocese." });

            if (scope.OrganizationType == OrganizationTypes.Woreda && (!scope.IntermediateUnitId.HasValue || church.IntermediateUnitId != scope.IntermediateUnitId.Value))
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "You can only update churches in your assigned woreda." });

            if (!string.IsNullOrWhiteSpace(dto.Name))
                church.Name = dto.Name.Trim();
            if (dto.Location != null)
                church.Location = dto.Location.Trim();
            if (dto.DioceseId > 0 && scope.OrganizationType == OrganizationTypes.Patriarchate)
            {
                if (!await _context.Dioceses.AnyAsync(d => d.Id == dto.DioceseId, ct))
                    return BadRequest(new { message = "Target diocese does not exist." });
                church.DioceseId = dto.DioceseId;
            }
            if (dto.IntermediateUnitId.HasValue)
                church.IntermediateUnitId = dto.IntermediateUnitId;

            var org = await _context.Organizations.FirstOrDefaultAsync(o => o.LegacyChurchId == id, ct);
            if (org != null)
            {
                org.Name = church.Name;
                org.Location = church.Location;
            }

            await _context.SaveChangesAsync(ct);
            return Ok(church);
        }

        [Authorize(Roles = AppRoles.Admin)]
        [HttpDelete("churches/{id:long}")]
        public async Task<IActionResult> DeleteChurch(long id, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (scope.OrganizationType == OrganizationTypes.Patriarchate)
                return StatusCode(StatusCodes.Status403Forbidden, new { code = "LOCAL_CHURCH_SCOPE_FORBIDDEN", message = "Patriarchate admins cannot directly delete Local Churches; delegate via Diocese or Woreda admins." });
            if (scope.OrganizationType == OrganizationTypes.LocalChurch)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "Local church admin cannot delete churches." });

            var church = await _context.Churches.FirstOrDefaultAsync(c => c.Id == id, ct);
            if (church == null)
                return NotFound(new { message = "Church not found." });

            if (scope.OrganizationType == OrganizationTypes.Diocese && (!scope.DioceseId.HasValue || church.DioceseId != scope.DioceseId.Value))
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "You can only delete churches in your assigned diocese." });

            if (scope.OrganizationType == OrganizationTypes.Woreda && (!scope.IntermediateUnitId.HasValue || church.IntermediateUnitId != scope.IntermediateUnitId.Value))
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "You can only delete churches in your assigned woreda." });

            var hasRecords = await _context.IncomeRecords.AnyAsync(i => i.ChurchId == id, ct) ||
                             await _context.Expenses.AnyAsync(e => e.ChurchId == id, ct) ||
                             await _context.Users.AnyAsync(u => u.ChurchId == id, ct);

            var org = await _context.Organizations.FirstOrDefaultAsync(o => o.LegacyChurchId == id, ct);
            if (hasRecords)
            {
                church.Status = "INACTIVE";
                if (org != null) org.Status = "INACTIVE";
            }
            else
            {
                if (org != null) _context.Organizations.Remove(org);
                _context.Churches.Remove(church);
            }

            await _context.SaveChangesAsync(ct);
            return Ok(new { message = hasRecords ? "Church archived (has historical records)." : "Church deleted." });
        }

        [Authorize(Roles = AppRoles.Admin)]
        [HttpDelete("dioceses/{id:long}")]
        public async Task<IActionResult> DeleteDiocese(long id, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (scope.OrganizationType != OrganizationTypes.Patriarchate)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "Only Patriarchate admin can delete dioceses." });

            var diocese = await _context.Dioceses.FirstOrDefaultAsync(d => d.Id == id, ct);
            if (diocese == null)
                return NotFound(new { message = "Diocese not found." });

            var hasChildren = await _context.Churches.AnyAsync(c => c.DioceseId == id, ct) ||
                              await _context.IntermediateUnits.AnyAsync(u => u.DioceseId == id, ct) ||
                              await _context.Users.AnyAsync(u => u.DioceseId == id, ct);

            var org = await _context.Organizations.FirstOrDefaultAsync(o => o.LegacyDioceseId == id, ct);
            if (hasChildren)
            {
                if (org != null) org.Status = "INACTIVE";
            }
            else
            {
                if (org != null) _context.Organizations.Remove(org);
                _context.Dioceses.Remove(diocese);
            }

            await _context.SaveChangesAsync(ct);
            return Ok(new { message = hasChildren ? "Diocese archived (has subordinate records)." : "Diocese deleted." });
        }

        [Authorize(Roles = AppRoles.Admin)]
        [HttpDelete("organizations/{id:long}")]
        public async Task<IActionResult> DeleteOrganization(long id, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (scope.OrganizationType == OrganizationTypes.LocalChurch)
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "Local church admin cannot delete organizations." });

            var org = await _context.Organizations.FirstOrDefaultAsync(o => o.Id == id, ct);
            if (org == null)
                return NotFound(new { message = "Organization not found." });

            if (!await _scopeService.CanAccessOrganizationAsync(User, id, ct) ||
                string.Equals(org.OrganizationType, scope.OrganizationType, StringComparison.OrdinalIgnoreCase) ||
                org.Id == scope.OrganizationId)
            {
                return StatusCode(StatusCodes.Status403Forbidden, new { message = "You can only delete subordinate organizations within your scope." });
            }

            var hasChildren = await _context.Organizations.AnyAsync(o => o.ParentOrganizationId == id, ct) ||
                              await _context.Users.AnyAsync(u => u.OrganizationId == id, ct);

            if (hasChildren)
            {
                org.Status = "INACTIVE";
            }
            else
            {
                if (org.LegacyIntermediateUnitId.HasValue)
                {
                    var iu = await _context.IntermediateUnits.FirstOrDefaultAsync(u => u.Id == org.LegacyIntermediateUnitId.Value, ct);
                    if (iu != null) _context.IntermediateUnits.Remove(iu);
                }
                _context.Organizations.Remove(org);
            }

            await _context.SaveChangesAsync(ct);
            return Ok(new { message = hasChildren ? "Organization archived (has subordinate records)." : "Organization deleted." });
        }

        [Authorize(Roles = AppRoles.Admin)]
        [HttpPost("departments")]
        public async Task<IActionResult> CreateDepartment([FromBody] ChurchDepartmentDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (string.IsNullOrWhiteSpace(dto.Name))
                return BadRequest(new { message = "Department name is required." });

            var targetChurchId = scope.OrganizationType == OrganizationTypes.LocalChurch
                ? scope.ChurchId ?? dto.ChurchId
                : dto.ChurchId;

            if (scope.OrganizationType == OrganizationTypes.LocalChurch && scope.ChurchId.HasValue && dto.ChurchId != scope.ChurchId.Value)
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
