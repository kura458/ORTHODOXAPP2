using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.DTOs;
using EOC.Finance.API.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Controllers;

[ApiController]
[Route("api/[controller]")]
[Route("api/v1/[controller]")]
public class AuthController : ControllerBase
{
    private readonly IAuthService _authService;
    private readonly IChurchScopeService _scopeService;
    private readonly IPermissionService _permissionService;
    private readonly AppDbContext _context;
    private readonly IWebHostEnvironment _env;

    public AuthController(
        IAuthService authService,
        IChurchScopeService scopeService,
        IPermissionService permissionService,
        AppDbContext context,
        IWebHostEnvironment env)
    {
        _authService = authService;
        _scopeService = scopeService;
        _permissionService = permissionService;
        _context = context;
        _env = env;
    }

    [AllowAnonymous]
    [EnableRateLimiting("login")]
    [HttpPost("login")]
    public async Task<IActionResult> Login([FromBody] LoginDto loginDto, CancellationToken ct = default)
    {
        var result = await _authService.LoginDetailedAsync(loginDto.Email, loginDto.Password, ct);
        if (!result.Succeeded || result.Response == null)
        {
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage ?? "Invalid email or password" });
        }

        return Ok(result.Response);
    }

    [AllowAnonymous]
    [HttpGet("public-churches")]
    public async Task<IActionResult> GetPublicChurches(CancellationToken ct = default)
    {
        var churches = await _context.Churches.AsNoTracking()
            .Where(c => c.Status == "ACTIVE")
            .OrderBy(c => c.Name)
            .Select(c => new { c.Id, c.Name, c.Location, c.DioceseId })
            .ToListAsync(ct);
        return Ok(churches);
    }

    [AllowAnonymous]
    [EnableRateLimiting("login")]
    [HttpPost("register-member")]
    public async Task<IActionResult> RegisterMember([FromBody] MemberRegisterDto dto, CancellationToken ct = default)
    {
        var result = await _authService.RegisterMemberAsync(dto, _env.IsDevelopment(), ct);
        if (!result.Succeeded)
        {
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(result.Response);
    }

    [Authorize(Roles = AppRoles.Admin)]
    [HttpGet("pending-members")]
    public async Task<IActionResult> GetPendingMembers(CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var items = await _authService.GetPendingMembersAsync(scope, ct);
        return Ok(items);
    }

    [Authorize(Roles = AppRoles.Admin)]
    [HttpPost("members/{userId:long}/approve")]
    public async Task<IActionResult> ApproveMember(long userId, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var result = await _authService.ApproveMemberAsync(userId, scope, ct);
        if (!result.Succeeded)
        {
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(new { userId, verificationStatus = "APPROVED", message = "Member approved and activated." });
    }

    [Authorize(Roles = AppRoles.Admin)]
    [HttpPost("members/{userId:long}/reject")]
    public async Task<IActionResult> RejectMember(long userId, [FromBody] RejectMemberDto dto, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var result = await _authService.RejectMemberAsync(userId, dto.Reason, scope, ct);
        if (!result.Succeeded)
        {
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(new { userId, verificationStatus = "REJECTED", message = "Member registration rejected." });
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

    [Authorize]
    [HttpPost("change-password")]
    public async Task<IActionResult> ChangePassword([FromBody] ChangePasswordDto dto, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var result = await _authService.ChangeOwnPasswordAsync(scope.UserId, dto, ct);
        if (!result.Succeeded)
        {
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(new { message = "Password changed successfully." });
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

    [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin},{AppRoles.IntermediateUnitAdmin},{AppRoles.ChurchAdmin}")]
    [HttpPost("users/{userId:long}/status")]
    public async Task<IActionResult> SetUserStatus(long userId, [FromBody] SetUserStatusDto dto, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (!await _permissionService.HasPermissionAsync(User, AppPermissions.ManageUsers, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new { code = "PERMISSION_DENIED", message = "MANAGE_USERS permission is required." });
        }

        var result = await _authService.SetUserActiveStatusAsync(userId, dto.IsActive, scope, ct);
        if (!result.Succeeded)
        {
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(result.User);
    }

    [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin},{AppRoles.IntermediateUnitAdmin},{AppRoles.ChurchAdmin}")]
    [HttpGet("users")]
    public async Task<IActionResult> GetUsers(CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (!await _permissionService.HasPermissionAsync(User, AppPermissions.ManageUsers, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new { code = "PERMISSION_DENIED", message = "MANAGE_USERS permission is required." });
        }

        return Ok(await _authService.GetScopedUsersAsync(scope, ct));
    }

    [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin},{AppRoles.IntermediateUnitAdmin},{AppRoles.ChurchAdmin}")]
    [HttpPut("users/{userId:long}")]
    public async Task<IActionResult> UpdateUser(long userId, [FromBody] UpdateSubordinateUserDto dto, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (!await _permissionService.HasPermissionAsync(User, AppPermissions.ManageUsers, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new { code = "PERMISSION_DENIED", message = "MANAGE_USERS permission is required." });
        }

        var result = await _authService.UpdateSubordinateUserAsync(userId, dto, scope, ct);
        if (!result.Succeeded)
        {
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(result.User);
    }

    [Authorize(Roles = $"{AppRoles.SynodAdmin},{AppRoles.DioceseAdmin},{AppRoles.IntermediateUnitAdmin},{AppRoles.ChurchAdmin}")]
    [HttpDelete("users/{userId:long}")]
    public async Task<IActionResult> DeleteUser(long userId, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (!await _permissionService.HasPermissionAsync(User, AppPermissions.ManageUsers, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new { code = "PERMISSION_DENIED", message = "MANAGE_USERS permission is required." });
        }

        var result = await _authService.DeleteSubordinateUserAsync(userId, scope, ct);
        if (!result.Succeeded)
        {
            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
        }

        return Ok(new { message = "User deleted/archived successfully." });
    }
}
