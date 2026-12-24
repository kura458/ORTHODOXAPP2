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
    private readonly IPermissionService _permissionService;

    public AuthController(IAuthService authService, IChurchScopeService scopeService, IPermissionService permissionService)
    {
        _authService = authService;
        _scopeService = scopeService;
        _permissionService = permissionService;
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

    [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin},{AppRoles.IntermediateUnitAdmin},{AppRoles.ChurchAdmin}")]
    [HttpPost("accounts")]
    public async Task<IActionResult> CreateManagedAccount([FromBody] CreateAccountDto dto, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (!await _permissionService.HasPermissionAsync(User, AppPermissions.ManageUsers, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new { code = "PERMISSION_DENIED", message = "MANAGE_USERS permission is required." });
        }

        var result = await _authService.CreateManagedAccountAsync(dto, scope, ct);
        if (!result.Succeeded)
        {
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(result.Response);
    }

    [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin},{AppRoles.IntermediateUnitAdmin},{AppRoles.ChurchAdmin}")]
    [HttpPost("users/{userId:long}/permissions/grant")]
    public async Task<IActionResult> GrantUserPermission(long userId, [FromBody] PermissionChangeDto dto, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var result = await _permissionService.SetUserPermissionAsync(User, scope, userId, dto.Permission, isGranted: true, ct);
        if (!result.Succeeded)
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });

        return Ok(new { userId, permission = dto.Permission, granted = true });
    }

    [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin},{AppRoles.IntermediateUnitAdmin},{AppRoles.ChurchAdmin}")]
    [HttpPost("users/{userId:long}/permissions/revoke")]
    public async Task<IActionResult> RevokeUserPermission(long userId, [FromBody] PermissionChangeDto dto, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var result = await _permissionService.SetUserPermissionAsync(User, scope, userId, dto.Permission, isGranted: false, ct);
        if (!result.Succeeded)
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });

        return Ok(new { userId, permission = dto.Permission, granted = false });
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

    [AllowAnonymous]
    [EnableRateLimiting("login")]
    [HttpPost("password-reset/request")]
    public async Task<IActionResult> RequestPasswordReset([FromBody] PasswordResetRequestDto dto, CancellationToken ct = default)
    {
        await _authService.RequestPasswordResetAsync(dto.Email, ct);
        return Ok(new { message = "If an account with that email exists, a verification code has been sent." });
    }

    [AllowAnonymous]
    [EnableRateLimiting("login")]
    [HttpPost("password-reset/verify")]
    public async Task<IActionResult> VerifyPasswordResetOtp([FromBody] VerifyPasswordResetOtpDto dto, CancellationToken ct = default)
    {
        var result = await _authService.VerifyPasswordResetOtpAsync(dto, ct);
        if (!result.Succeeded)
        {
            return BadRequest(new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(result.Response);
    }

    [AllowAnonymous]
    [EnableRateLimiting("login")]
    [HttpPost("password-reset/confirm")]
    public async Task<IActionResult> ConfirmPasswordReset([FromBody] ConfirmPasswordResetDto dto, CancellationToken ct = default)
    {
        var result = await _authService.ConfirmPasswordResetAsync(dto, ct);
        if (!result.Succeeded)
        {
            return BadRequest(new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(new { message = "Password updated successfully. Please sign in with your new password." });
    }

    [Authorize]
    [HttpPut("profile")]
    public async Task<IActionResult> UpdateProfile([FromBody] UpdateProfileDto dto, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var updated = await _authService.UpdateOwnProfileAsync(scope.UserId, dto, ct);
        if (updated == null) return NotFound(new { message = "Active user account not found." });

        return Ok(updated);
    }

    [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin},{AppRoles.IntermediateUnitAdmin},{AppRoles.ChurchAdmin}")]
    [HttpPost("users/{userId:long}/reset-password")]
    public async Task<IActionResult> AdminResetPassword(long userId, [FromBody] AdminResetPasswordDto? dto, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (!await _permissionService.HasPermissionAsync(User, AppPermissions.ManageUsers, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new { code = "PERMISSION_DENIED", message = "MANAGE_USERS permission is required." });
        }

        var result = await _authService.AdminResetPasswordAsync(userId, dto?.NewPassword, scope, ct);
        if (!result.Succeeded)
        {
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(result.Response);
    }
}
