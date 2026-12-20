using EOC.Finance.API.Constants;
using EOC.Finance.API.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace EOC.Finance.API.Controllers
{
    [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin}")]
    [ApiController]
    [Route("api/[controller]")]
    [Route("api/v1/[controller]")]
    public class AnalyticsController : ControllerBase
    {
        private readonly IAdvancedAnalyticsService _analyticsService;
        private readonly IChurchScopeService _scopeService;

        public AnalyticsController(
            IAdvancedAnalyticsService analyticsService,
            IChurchScopeService scopeService)
        {
            _analyticsService = analyticsService;
            _scopeService = scopeService;
        }

        [HttpGet("national-report/{year}")]
        [Authorize(Roles = AppRoles.SynodAdmin)]
        public async Task<IActionResult> GetNationalAnalytics(int year, CancellationToken ct = default)
        {
            var report = await _analyticsService.GetScopedFinancialReportAsync(year, null, ct);
            return Ok(report);
        }

        [HttpGet("diocesan-report/{year}")]
        [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin}")]
        public async Task<IActionResult> GetDiocesanAnalytics(int year, CancellationToken ct = default)
        {
            var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
            var report = await _analyticsService.GetScopedFinancialReportAsync(year, scopedChurchIds, ct);
            return Ok(report);
        }
    }
}
