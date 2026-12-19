using EOC.Finance.API.Constants;
using EOC.Finance.API.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace EOC.Finance.API.Controllers
{
    [Authorize(Roles = AppRoles.SynodAdmin)]
    [ApiController]
    [Route("api/[controller]")]
    [Route("api/v1/[controller]")]
    public class BackupController : ControllerBase
    {
        private readonly IBackupService _backupService;

        public BackupController(IBackupService backupService)
        {
            _backupService = backupService;
        }

        [HttpPost("create")]
        public async Task<IActionResult> TriggerManualBackup(CancellationToken ct = default)
        {
            var fileName = await _backupService.CreateBackupAsync(ct);
            return Ok(new { message = "Encrypted backup created and verified successfully.", fileName });
        }

        [HttpGet("list")]
        public IActionResult ListBackups()
        {
            return Ok(_backupService.GetAvailableBackups());
        }

        [HttpGet("verify/{fileName}")]
        public async Task<IActionResult> VerifyBackup(string fileName, CancellationToken ct = default)
        {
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
