using EOC.Finance.API.Constants;
using EOC.Finance.API.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace EOC.Finance.API.Controllers
{
    [Authorize(Roles = AppRoles.Admin)]
    [ApiController]
    [Route("api/[controller]")]
    [Route("api/v1/[controller]")]
    public class BackupController : ControllerBase
    {
        private readonly IBackupService _backupService;
        private readonly IChurchScopeService _scopeService;
        private readonly IPermissionService? _permissionService;

        public BackupController(
            IBackupService backupService,
            IChurchScopeService scopeService,
            IPermissionService? permissionService = null)
        {
            _backupService = backupService;
            _scopeService = scopeService;
            _permissionService = permissionService;
        }

        private async Task<IActionResult?> EnsurePatriarchateBackupAccessAsync(CancellationToken ct)
        {
            if (!_scopeService.IsPatriarchateStaff(User))
                return StatusCode(StatusCodes.Status403Forbidden, new { code = "PATRIARCHATE_SCOPE_REQUIRED", message = "Backup operations are restricted to Patriarchate admins." });

            if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ManageOrganization, ct))
                return StatusCode(StatusCodes.Status403Forbidden, new { code = "PERMISSION_DENIED", message = "MANAGE_ORGANIZATION permission is required." });

            return null;
        }

        [HttpPost("create")]
        public async Task<IActionResult> TriggerManualBackup(CancellationToken ct = default)
        {
            if (await EnsurePatriarchateBackupAccessAsync(ct) is { } denied) return denied;

            var fileName = await _backupService.CreateBackupAsync(ct);
            return Ok(new { message = "Encrypted backup created and verified successfully.", fileName });
        }

        [HttpGet("list")]
        public async Task<IActionResult> ListBackups(CancellationToken ct = default)
        {
            if (await EnsurePatriarchateBackupAccessAsync(ct) is { } denied) return denied;

            return Ok(_backupService.GetAvailableBackups());
        }

        [HttpGet("verify/{fileName}")]
        public async Task<IActionResult> VerifyBackup(string fileName, CancellationToken ct = default)
        {
            if (await EnsurePatriarchateBackupAccessAsync(ct) is { } denied) return denied;

            var valid = await _backupService.VerifyBackupIntegrityAsync(fileName, ct);
            if (!valid)
            {
                return BadRequest(new { code = "BACKUP_INTEGRITY_FAILED", message = "Backup file is missing, corrupted, or failed integrity verification." });
            }
            return Ok(new { valid = true, fileName });
        }

        [HttpPost("restore/{fileName}")]
        public async Task<IActionResult> Restore(string fileName, CancellationToken ct = default)
        {
            if (await EnsurePatriarchateBackupAccessAsync(ct) is { } denied) return denied;

            var result = await _backupService.RestoreBackupAsync(fileName, ct);
            if (result.Succeeded)
            {
                return Ok(new
                {
                    message = $"System restored and verified from {fileName}.",
                    restoredTables = result.RestoredTables,
                    restoredRecords = result.RestoredRecords
                });
            }

            return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
        }
    }
}
