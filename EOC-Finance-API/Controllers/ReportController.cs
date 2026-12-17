using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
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

        public ReportController(IReportService reportService, IChurchScopeService scopeService)
        {
            _reportService = reportService;
            _scopeService = scopeService;
        }

        [HttpGet("church/{churchId}")]
        public async Task<IActionResult> GetByChurch(long churchId, CancellationToken ct = default)
        {
            if (!await _scopeService.CanAccessChurchAsync(User, churchId, ct))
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

            if (!await _scopeService.CanAccessChurchAsync(User, request.ChurchId, ct))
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
    }

    public class GenerateReportRequest
    {
        public long ChurchId { get; set; }
        public string Type { get; set; } = "ANNUAL";
    }
}
