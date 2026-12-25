using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using EOC.Finance.API.Constants;
using EOC.Finance.API.Services;
using EOC.Finance.API.DTOs;
using System.Security.Claims;

namespace EOC.Finance.API.Controllers
{
    [Authorize]
    [ApiController]
    [Route("api/[controller]")]
    [Route("api/v1/[controller]")]
    public class ReportController : ControllerBase
    {
        private readonly IReportService _reportService;
        private readonly IChurchScopeService _scopeService;
        private readonly IPermissionService? _permissionService;

        public ReportController(
            IReportService reportService,
            IChurchScopeService scopeService,
            IPermissionService? permissionService = null)
        {
            _reportService = reportService;
            _scopeService = scopeService;
            _permissionService = permissionService;
        }

        [HttpGet("church/{churchId}")]
        public async Task<IActionResult> GetByChurch(long churchId, CancellationToken ct = default)
        {
            if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ViewFinancialReports, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "PERMISSION_DENIED",
                    message = "VIEW_FINANCIAL_REPORTS permission is required."
                });
            }

            if (!await _scopeService.CanReadChurchFinancialsAsync(User, churchId, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "CHURCH_SCOPE_FORBIDDEN",
                    message = "You are not authorized to view reports for this church."
                });
            }

            var reports = await _reportService.GetReportsByChurchAsync(churchId);
            return Ok(reports);
        }

        [HttpPost("generate")]
        public async Task<IActionResult> Generate([FromBody] GenerateReportRequest request, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null)
            {
                return Unauthorized(new { message = "Invalid token claims." });
            }

            if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ViewFinancialReports, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "PERMISSION_DENIED",
                    message = "VIEW_FINANCIAL_REPORTS permission is required."
                });
            }

            if (!await _scopeService.CanReadChurchFinancialsAsync(User, request.ChurchId, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "CHURCH_SCOPE_FORBIDDEN",
                    message = "You are not authorized to generate reports for this church."
                });
            }

            var report = await _reportService.GenerateReportAsync(request.ChurchId, request.Type, scope.UserId);
            return Ok(report);
        }

        [HttpGet("church/{churchId}/summary")]
        public async Task<IActionResult> GetChurchSummary(long churchId, [FromQuery] string period = "ALL", CancellationToken ct = default)
        {
            if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ViewFinancialReports, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "PERMISSION_DENIED",
                    message = "VIEW_FINANCIAL_REPORTS permission is required."
                });
            }

            if (!await _scopeService.CanReadChurchFinancialsAsync(User, churchId, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "CHURCH_SCOPE_FORBIDDEN",
                    message = "You are not authorized to view financial summaries for this church."
                });
            }

            return Ok(await _reportService.GenerateChurchReportAsync(churchId, period, ct));
        }

        [HttpGet("church/{churchId}/export")]
        public async Task<IActionResult> ExportChurchSummaryCsv(long churchId, [FromQuery] string period = "ALL", CancellationToken ct = default)
        {
            if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ViewFinancialReports, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "PERMISSION_DENIED",
                    message = "VIEW_FINANCIAL_REPORTS permission is required."
                });
            }

            if (!await _scopeService.CanReadChurchFinancialsAsync(User, churchId, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "CHURCH_SCOPE_FORBIDDEN",
                    message = "You are not authorized to export financial reports for this church."
                });
            }

            var report = await _reportService.GenerateChurchReportAsync(churchId, period, ct);
            var csv = $"ChurchId,ChurchName,Period,TotalIncome,TotalExpenses,NetBalance,GeneratedAtUtc\n" +
                      $"{report.ChurchId},{EscapeCsvCell(report.ChurchName)},{report.Period},{report.TotalIncome},{report.TotalExpenses},{report.NetBalance},{report.GeneratedAt:O}\n";
            var bytes = System.Text.Encoding.UTF8.GetBytes(csv);
            return File(bytes, "text/csv; charset=utf-8", $"church-{churchId}-{report.Period.ToLowerInvariant()}-report.csv");
        }

        private static string EscapeCsvCell(string? value)
        {
            var raw = value ?? string.Empty;
            if (raw.Length > 0 && (raw[0] is '=' or '+' or '-' or '@' or '\t' or '\r'))
            {
                raw = "'" + raw;
            }
            return $"\"{raw.Replace("\"", "\"\"")}\"";
        }

        [HttpGet("intermediate-unit/{unitId}/summary")]
        public async Task<IActionResult> GetIntermediateUnitSummary(long unitId, [FromQuery] string period = "ALL", CancellationToken ct = default)
        {
            if (await EnsureReportPermissionAsync(ct) is { } denied) return denied;

            if (!await _scopeService.CanAccessIntermediateUnitAsync(User, unitId, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "INTERMEDIATE_UNIT_SCOPE_FORBIDDEN",
                    message = "You are not authorized to view reports for this intermediate unit."
                });
            }

            return Ok(await _reportService.GenerateIntermediateUnitReportAsync(unitId, period, ct));
        }

        [HttpGet("department/{departmentId}/summary")]
        public async Task<IActionResult> GetDepartmentSummary(long departmentId, [FromQuery] string period = "ALL", CancellationToken ct = default)
        {
            if (await EnsureReportPermissionAsync(ct) is { } denied) return denied;

            if (!await _scopeService.CanAccessDepartmentAsync(User, departmentId, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "DEPARTMENT_SCOPE_FORBIDDEN",
                    message = "You are not authorized to view reports for this department."
                });
            }

            return Ok(await _reportService.GenerateDepartmentReportAsync(departmentId, period, ct));
        }

        [HttpGet("diocese/{dioceseId}/summary")]
        public async Task<IActionResult> GetDioceseSummary(long dioceseId, [FromQuery] string period = "ALL", CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (await EnsureReportPermissionAsync(ct) is { } denied) return denied;

            var allowed = _scopeService.IsPatriarchateStaff(User) ||
                          (scope.OrganizationType == OrganizationTypes.Diocese &&
                           scope.DioceseId == dioceseId &&
                           scope.Role is AppRoles.Admin or AppRoles.Controller or AppRoles.Cashier);
            if (!allowed)
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "DIOCESE_SCOPE_FORBIDDEN",
                    message = "You are not authorized to view reports for this diocese."
                });
            }

            return Ok(await _reportService.GenerateDioceseReportAsync(dioceseId, period, ct));
        }

        [HttpGet("national/summary")]
        [Authorize(Roles = AppRoles.Admin)]
        public async Task<IActionResult> GetNationalSummary([FromQuery] string period = "ALL", CancellationToken ct = default)
        {
            if (!_scopeService.IsPatriarchateStaff(User))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "PATRIARCHATE_SCOPE_REQUIRED",
                    message = "National summary is restricted to Patriarchate staff."
                });
            }
            if (await EnsureReportPermissionAsync(ct) is { } denied) return denied;

            return Ok(await _reportService.GenerateNationalReportAsync(period, ct));
        }

        private async Task<IActionResult?> EnsureReportPermissionAsync(CancellationToken ct)
        {
            if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ViewFinancialReports, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "PERMISSION_DENIED",
                    message = "VIEW_FINANCIAL_REPORTS permission is required."
                });
            }
            return null;
        }
    }

    public class GenerateReportRequest
    {
        public long ChurchId { get; set; }
        public string Type { get; set; } = "ANNUAL";
    }
}
