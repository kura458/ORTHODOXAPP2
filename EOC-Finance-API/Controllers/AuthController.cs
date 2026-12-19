using EOC.Finance.API.Constants;
using EOC.Finance.API.DTOs;
using EOC.Finance.API.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;

namespace EOC.Finance.API.Controllers;

[ApiController]
[Route("api/[controller]")]
[Route("api/v1/[controller]")]
public class AuthController : ControllerBase
{
    private readonly IAuthService _authService;
    private readonly IChurchScopeService _scopeService;

    public AuthController(IAuthService authService, IChurchScopeService scopeService)
    {
        _authService = authService;
        _scopeService = scopeService;
    }

    [AllowAnonymous]
    [EnableRateLimiting("login")]
    [HttpPost("login")]
    public async Task<IActionResult> Login([FromBody] LoginDto loginDto)
    {
        var response = await _authService.LoginAsync(loginDto.Email, loginDto.Password);
        if (response == null)
        {
            return Unauthorized(new { message = "Invalid email or password" });
        }

        return Ok(response);
    }

    [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin},{AppRoles.ChurchAdmin}")]
    [HttpPost("accounts")]
    public async Task<IActionResult> CreateManagedAccount([FromBody] CreateAccountDto dto, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var result = await _authService.CreateManagedAccountAsync(dto, scope, ct);
        if (!result.Succeeded)
        {
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(result.Response);
    }

    [AllowAnonymous]
    [EnableRateLimiting("login")]
    [HttpPost("complete-setup")]
    public async Task<IActionResult> CompleteAccountSetup([FromBody] CompleteAccountSetupDto dto, CancellationToken ct = default)
    {
        var result = await _authService.CompleteAccountSetupAsync(dto, ct);
        if (!result.Succeeded)
        {
            return BadRequest(new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(new { message = "Password set successfully. You may now sign in." });
    }
}
