using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using Microsoft.EntityFrameworkCore;
using System.Security.Cryptography;
using System.Text.Json;

namespace EOC.Finance.API.Services
{
    public sealed record BackupRestoreResult(
        bool Succeeded,
        int StatusCode,
        string? ErrorCode,
        string? ErrorMessage,
        int RestoredTables,
        int RestoredRecords);

    public sealed class FullDatabaseBackupSnapshot
    {
        public DateTime CreatedAtUtc { get; set; } = DateTime.UtcNow;
        public List<Diocese> Dioceses { get; set; } = new();
        public List<IntermediateUnit> IntermediateUnits { get; set; } = new();
        public List<Church> Churches { get; set; } = new();
        public List<ChurchDepartment> ChurchDepartments { get; set; } = new();
        public List<User> Users { get; set; } = new();
        public List<UserPermission> UserPermissions { get; set; } = new();
        public List<PasswordResetChallenge> PasswordResetChallenges { get; set; } = new();
        public List<Income> IncomeRecords { get; set; } = new();
        public List<Expense> Expenses { get; set; } = new();
        public List<MemberContribution> MemberContributions { get; set; } = new();
        public List<Payment> Payments { get; set; } = new();
        public List<CurrencyRate> CurrencyRates { get; set; } = new();
        public List<Budget> Budgets { get; set; } = new();
        public List<Document> Documents { get; set; } = new();
        public List<ChurchAsset> ChurchAssets { get; set; } = new();
        public List<Notification> Notifications { get; set; } = new();
        public List<Donor> Donors { get; set; } = new();
        public List<AuditLog> AuditLogs { get; set; } = new();
        public List<SystemLog> SystemLogs { get; set; } = new();
        public List<LoginHistory> LoginHistory { get; set; } = new();

        public int TotalRecordCount() =>
            Dioceses.Count + IntermediateUnits.Count + Churches.Count + ChurchDepartments.Count +
            Users.Count + UserPermissions.Count + PasswordResetChallenges.Count +
            IncomeRecords.Count + Expenses.Count + MemberContributions.Count + Payments.Count +
            CurrencyRates.Count + Budgets.Count + Documents.Count + ChurchAssets.Count + Notifications.Count +
            Donors.Count + AuditLogs.Count + SystemLogs.Count + LoginHistory.Count;
    }

    public interface IBackupService
    {
        Task<string> CreateBackupAsync(CancellationToken ct = default);
        Task<bool> VerifyBackupIntegrityAsync(string backupFileName, CancellationToken ct = default);
        Task<BackupRestoreResult> RestoreBackupAsync(string backupFileName, CancellationToken ct = default);
        Task<BackupRestoreResult> RestoreToContextAsync(string backupFileName, AppDbContext targetContext, CancellationToken ct = default);
        List<string> GetAvailableBackups();
    }

    public class BackupService : IBackupService
    {
        private readonly AppDbContext _context;
        private readonly IConfiguration _config;
        private readonly string _backupFolder;

        public BackupService(AppDbContext context, IConfiguration config)
        {
            _context = context;
            _config = config;
            _backupFolder = _config["Backup:Directory"]
                ?? Path.Combine(AppContext.BaseDirectory, "SecureBackups");

            if (!Directory.Exists(_backupFolder))
            {
                Directory.CreateDirectory(_backupFolder);
            }
        }

        public async Task<string> CreateBackupAsync(CancellationToken ct = default)
        {
            var timestamp = DateTime.UtcNow.ToString("yyyyMMdd_HHmmss_fff");

            if (_context.Database.IsSqlServer())
            {
                var dbName = _context.Database.GetDbConnection().Database;
                if (string.IsNullOrWhiteSpace(dbName) || !dbName.All(c => char.IsLetterOrDigit(c) || c == '_' || c == '-' || c == '.'))
                {
                    throw new InvalidOperationException("Database name contains unsupported characters.");
                }
                var bakFileName = $"EOC_Backup_{timestamp}.bak";
                var bakPath = Path.Combine(_backupFolder, bakFileName);

#pragma warning disable EF1002
                await _context.Database.ExecuteSqlRawAsync(
                    $"BACKUP DATABASE [{dbName}] TO DISK = {{0}} WITH CHECKSUM, INIT, FORMAT;",
                    new object[] { bakPath },
                    ct);
#pragma warning restore EF1002
                await _context.Database.ExecuteSqlRawAsync(
                    "RESTORE VERIFYONLY FROM DISK = {0} WITH CHECKSUM;",
                    new object[] { bakPath },
                    ct);

                await ReplicateAndApplyRetentionAsync(bakPath, bakFileName, ct);
                return bakFileName;
            }

            var key = BackupCryptoHelper.DeriveAes256Key(_config["Backup:EncryptionKey"] ?? string.Empty);
            var snapshot = await CaptureSnapshotAsync(_context, ct);
            var json = JsonSerializer.Serialize(snapshot);
            var encryptedEnvelope = BackupCryptoHelper.EncryptPayload(json, key);

            var fileName = $"EOC_Backup_{timestamp}.eocbak";
            var filePath = Path.Combine(_backupFolder, fileName);
            await File.WriteAllTextAsync(filePath, encryptedEnvelope, ct);
            RestrictBackupFilePermissions(filePath);
            await ReplicateAndApplyRetentionAsync(filePath, fileName, ct);

            _context.AuditLogs.Add(new AuditLog
            {
                Action = "BACKUP_CREATED",
                TableName = "Database",
                Details = $"File={fileName}; Records={snapshot.TotalRecordCount()}",
                Timestamp = DateTime.UtcNow
            });
            await _context.SaveChangesAsync(ct);

            return fileName;
        }

        private async Task ReplicateAndApplyRetentionAsync(string localFilePath, string fileName, CancellationToken ct)
        {
            var offsiteDir = _config["Backup:OffsiteDirectory"];
            if (!string.IsNullOrWhiteSpace(offsiteDir))
            {
                Directory.CreateDirectory(offsiteDir);
                var offsitePath = Path.Combine(offsiteDir, fileName);
                File.Copy(localFilePath, offsitePath, overwrite: true);
                RestrictBackupFilePermissions(offsitePath);

                var bytes = await File.ReadAllBytesAsync(localFilePath, ct);
                var sha256 = Convert.ToHexString(SHA256.HashData(bytes));
                await File.WriteAllTextAsync($"{offsitePath}.sha256", $"{sha256}  {fileName}", ct);
                EnforceRetentionOnDirectory(offsiteDir);
            }

            EnforceRetentionOnDirectory(_backupFolder);
        }

        private void EnforceRetentionOnDirectory(string directoryPath)
        {
            if (!Directory.Exists(directoryPath)) return;

            var maxBackups = Math.Max(1, _config.GetValue<int?>("Backup:MaxBackupsToKeep") ?? 30);
            var retentionDays = Math.Max(1, _config.GetValue<int?>("Backup:RetentionDays") ?? 30);
            var cutoffUtc = DateTime.UtcNow.AddDays(-retentionDays);

            var backupFiles = Directory.GetFiles(directoryPath, "*.*")
                .Where(f => f.EndsWith(".eocbak", StringComparison.OrdinalIgnoreCase) ||
                            f.EndsWith(".bak", StringComparison.OrdinalIgnoreCase))
                .Select(f => new FileInfo(f))
                .OrderByDescending(fi => fi.CreationTimeUtc)
                .ThenByDescending(fi => fi.Name)
                .ToList();

            for (int i = 0; i < backupFiles.Count; i++)
            {
                var fi = backupFiles[i];
                if (i >= maxBackups || fi.CreationTimeUtc < cutoffUtc)
                {
                    fi.Delete();
                    var sidecar = $"{fi.FullName}.sha256";
                    if (File.Exists(sidecar)) File.Delete(sidecar);
                }
            }
        }

        private static void RestrictBackupFilePermissions(string path)
        {
            if (OperatingSystem.IsLinux() || OperatingSystem.IsMacOS())
            {
                File.SetUnixFileMode(path, UnixFileMode.UserRead | UnixFileMode.UserWrite);
            }
        }

        public async Task<bool> VerifyBackupIntegrityAsync(string backupFileName, CancellationToken ct = default)
        {
            try
            {
                var sanitized = BackupCryptoHelper.SanitizeBackupFileName(backupFileName);
                var filePath = Path.Combine(_backupFolder, sanitized);
                if (!File.Exists(filePath)) return false;

                if (sanitized.EndsWith(".bak", StringComparison.OrdinalIgnoreCase) && _context.Database.IsSqlServer())
                {
                    await _context.Database.ExecuteSqlRawAsync(
                        "RESTORE VERIFYONLY FROM DISK = {0} WITH CHECKSUM;",
                        new object[] { filePath },
                        ct);
                    return true;
                }

                var key = BackupCryptoHelper.DeriveAes256Key(_config["Backup:EncryptionKey"] ?? string.Empty);
                var envelopeJson = await File.ReadAllTextAsync(filePath, ct);
                var decrypted = BackupCryptoHelper.DecryptAndVerifyPayload(envelopeJson, key);
                var snapshot = JsonSerializer.Deserialize<FullDatabaseBackupSnapshot>(decrypted);
                return snapshot != null;
            }
            catch
            {
                return false;
            }
        }

        public Task<BackupRestoreResult> RestoreBackupAsync(string backupFileName, CancellationToken ct = default)
            => RestoreToContextAsync(backupFileName, _context, ct);

        public async Task<BackupRestoreResult> RestoreToContextAsync(
            string backupFileName,
            AppDbContext targetContext,
            CancellationToken ct = default)
        {
            string sanitized;
            try
            {
                sanitized = BackupCryptoHelper.SanitizeBackupFileName(backupFileName);
            }
            catch (ArgumentException)
            {
                return new BackupRestoreResult(false, 400, "INVALID_BACKUP_FILENAME", "Invalid backup file name.", 0, 0);
            }

            var filePath = Path.Combine(_backupFolder, sanitized);
            if (!File.Exists(filePath))
            {
                return new BackupRestoreResult(false, 404, "BACKUP_NOT_FOUND", "Backup file does not exist.", 0, 0);
            }

            if (sanitized.EndsWith(".bak", StringComparison.OrdinalIgnoreCase))
            {
                if (!targetContext.Database.IsSqlServer())
                {
                    return new BackupRestoreResult(false, 400, "UNSUPPORTED_PROVIDER", "Native .bak restore requires SQL Server.", 0, 0);
                }

                var dbName = targetContext.Database.GetDbConnection().Database;
                if (string.IsNullOrWhiteSpace(dbName) || !dbName.All(c => char.IsLetterOrDigit(c) || c == '_' || c == '-' || c == '.'))
                {
                    return new BackupRestoreResult(false, 400, "INVALID_DATABASE_NAME", "Database name contains unsupported characters.", 0, 0);
                }
                await targetContext.Database.ExecuteSqlRawAsync(
                    "RESTORE VERIFYONLY FROM DISK = {0} WITH CHECKSUM;",
                    new object[] { filePath },
                    ct);
#pragma warning disable EF1002
                await targetContext.Database.ExecuteSqlRawAsync(
                    $"ALTER DATABASE [{dbName}] SET SINGLE_USER WITH ROLLBACK IMMEDIATE; " +
                    $"RESTORE DATABASE [{dbName}] FROM DISK = {{0}} WITH REPLACE, RECOVERY; " +
                    $"ALTER DATABASE [{dbName}] SET MULTI_USER;",
                    new object[] { filePath },
                    ct);
#pragma warning restore EF1002

                var canConnect = await targetContext.Database.CanConnectAsync(ct);
                return canConnect
                    ? new BackupRestoreResult(true, 200, null, null, 16, 0)
                    : new BackupRestoreResult(false, 500, "RESTORE_VERIFICATION_FAILED", "Database failed post-restore connectivity check.", 0, 0);
            }

            FullDatabaseBackupSnapshot? snapshot;
            try
            {
                var key = BackupCryptoHelper.DeriveAes256Key(_config["Backup:EncryptionKey"] ?? string.Empty);
                var envelopeJson = await File.ReadAllTextAsync(filePath, ct);
                var json = BackupCryptoHelper.DecryptAndVerifyPayload(envelopeJson, key);
                snapshot = JsonSerializer.Deserialize<FullDatabaseBackupSnapshot>(json);
                if (snapshot == null)
                {
                    return new BackupRestoreResult(false, 400, "BACKUP_CORRUPTED", "Backup payload could not be deserialized.", 0, 0);
                }
            }
            catch (Exception ex) when (ex is CryptographicException or InvalidDataException or JsonException or FormatException)
            {
                return new BackupRestoreResult(false, 400, "BACKUP_CORRUPTED_OR_TAMPERED", "Backup integrity or decryption verification failed.", 0, 0);
            }

            await using var tx = targetContext.Database.IsRelational()
                ? await targetContext.Database.BeginTransactionAsync(ct)
                : null;

            await ClearAllTablesAsync(targetContext, ct);
            await InsertSnapshotAsync(targetContext, snapshot, ct);

            // Post-restore verification: confirm row counts match the snapshot
            var verifiedCount =
                await targetContext.Dioceses.CountAsync(ct) +
                await targetContext.IntermediateUnits.CountAsync(ct) +
                await targetContext.Churches.CountAsync(ct) +
                await targetContext.ChurchDepartments.CountAsync(ct) +
                await targetContext.Users.CountAsync(ct) +
                await targetContext.UserPermissions.CountAsync(ct) +
                await targetContext.PasswordResetChallenges.CountAsync(ct) +
                await targetContext.IncomeRecords.CountAsync(ct) +
                await targetContext.Expenses.CountAsync(ct) +
                await targetContext.MemberContributions.CountAsync(ct) +
                await targetContext.Payments.CountAsync(ct) +
                await targetContext.CurrencyRates.CountAsync(ct) +
                await targetContext.Budgets.CountAsync(ct) +
                await targetContext.Documents.CountAsync(ct) +
                await targetContext.ChurchAssets.CountAsync(ct) +
                await targetContext.Notifications.CountAsync(ct) +
                await targetContext.Donors.CountAsync(ct) +
                await targetContext.AuditLogs.CountAsync(ct) +
                await targetContext.SystemLogs.CountAsync(ct) +
                await targetContext.LoginHistory.CountAsync(ct);

            var expectedCount = snapshot.TotalRecordCount();
            if (verifiedCount != expectedCount)
            {
                if (tx != null) await tx.RollbackAsync(ct);
                return new BackupRestoreResult(
                    false,
                    500,
                    "RESTORE_VERIFICATION_FAILED",
                    $"Post-restore count mismatch (expected {expectedCount}, found {verifiedCount}).",
                    0,
                    verifiedCount);
            }

            if (tx != null) await tx.CommitAsync(ct);
            return new BackupRestoreResult(true, 200, null, null, 20, verifiedCount);
        }

        public List<string> GetAvailableBackups()
        {
            return Directory.GetFiles(_backupFolder, "*.*")
                .Where(f => f.EndsWith(".eocbak", StringComparison.OrdinalIgnoreCase) ||
                            f.EndsWith(".bak", StringComparison.OrdinalIgnoreCase))
                .Select(Path.GetFileName)
                .OrderByDescending(f => f)
                .ToList()!;
        }

        private static async Task<FullDatabaseBackupSnapshot> CaptureSnapshotAsync(AppDbContext db, CancellationToken ct)
        {
            return new FullDatabaseBackupSnapshot
            {
                CreatedAtUtc = DateTime.UtcNow,
                Dioceses = await db.Dioceses.AsNoTracking().ToListAsync(ct),
                IntermediateUnits = await db.IntermediateUnits.AsNoTracking().ToListAsync(ct),
                Churches = await db.Churches.AsNoTracking().ToListAsync(ct),
                ChurchDepartments = await db.ChurchDepartments.AsNoTracking().ToListAsync(ct),
                Users = await db.Users.AsNoTracking().ToListAsync(ct),
                UserPermissions = await db.UserPermissions.AsNoTracking().ToListAsync(ct),
                PasswordResetChallenges = await db.PasswordResetChallenges.AsNoTracking().ToListAsync(ct),
                IncomeRecords = await db.IncomeRecords.AsNoTracking().ToListAsync(ct),
                Expenses = await db.Expenses.AsNoTracking().ToListAsync(ct),
                MemberContributions = await db.MemberContributions.AsNoTracking().ToListAsync(ct),
                Payments = await db.Payments.AsNoTracking().ToListAsync(ct),
                CurrencyRates = await db.CurrencyRates.AsNoTracking().ToListAsync(ct),
                Budgets = await db.Budgets.AsNoTracking().ToListAsync(ct),
                Documents = await db.Documents.AsNoTracking().ToListAsync(ct),
                ChurchAssets = await db.ChurchAssets.AsNoTracking().ToListAsync(ct),
                Notifications = await db.Notifications.AsNoTracking().ToListAsync(ct),
                Donors = await db.Donors.AsNoTracking().ToListAsync(ct),
                AuditLogs = await db.AuditLogs.AsNoTracking().ToListAsync(ct),
                SystemLogs = await db.SystemLogs.AsNoTracking().ToListAsync(ct),
                LoginHistory = await db.LoginHistory.AsNoTracking().ToListAsync(ct)
            };
        }

        private static async Task ClearAllTablesAsync(AppDbContext db, CancellationToken ct)
        {
            db.LoginHistory.RemoveRange(await db.LoginHistory.ToListAsync(ct));
            db.SystemLogs.RemoveRange(await db.SystemLogs.ToListAsync(ct));
            db.AuditLogs.RemoveRange(await db.AuditLogs.ToListAsync(ct));
            db.Donors.RemoveRange(await db.Donors.ToListAsync(ct));
            db.Notifications.RemoveRange(await db.Notifications.ToListAsync(ct));
            db.ChurchAssets.RemoveRange(await db.ChurchAssets.ToListAsync(ct));
            db.Documents.RemoveRange(await db.Documents.ToListAsync(ct));
            db.Budgets.RemoveRange(await db.Budgets.ToListAsync(ct));
            db.CurrencyRates.RemoveRange(await db.CurrencyRates.ToListAsync(ct));
            db.Payments.RemoveRange(await db.Payments.ToListAsync(ct));
            db.MemberContributions.RemoveRange(await db.MemberContributions.ToListAsync(ct));
            db.Expenses.RemoveRange(await db.Expenses.ToListAsync(ct));
            db.IncomeRecords.RemoveRange(await db.IncomeRecords.ToListAsync(ct));
            db.PasswordResetChallenges.RemoveRange(await db.PasswordResetChallenges.ToListAsync(ct));
            db.UserPermissions.RemoveRange(await db.UserPermissions.ToListAsync(ct));
            db.Users.RemoveRange(await db.Users.ToListAsync(ct));
            db.ChurchDepartments.RemoveRange(await db.ChurchDepartments.ToListAsync(ct));
            db.Churches.RemoveRange(await db.Churches.ToListAsync(ct));
            db.IntermediateUnits.RemoveRange(await db.IntermediateUnits.ToListAsync(ct));
            db.Dioceses.RemoveRange(await db.Dioceses.ToListAsync(ct));
            await db.SaveChangesAsync(ct);
        }

        private static async Task InsertSnapshotAsync(AppDbContext db, FullDatabaseBackupSnapshot s, CancellationToken ct)
        {
            // Detach navigation properties so EF inserts cleanly in FK dependency order
            foreach (var u in s.IntermediateUnits) { u.Diocese = null; }
            foreach (var c in s.Churches) { c.IntermediateUnit = null; }
            foreach (var d in s.ChurchDepartments) { d.Church = null; }
            foreach (var u in s.Users) { u.Church = null; u.Diocese = null; u.IntermediateUnit = null; u.Department = null; }
            foreach (var p in s.UserPermissions) { p.User = null; }
            foreach (var c in s.PasswordResetChallenges) { c.User = null; }
            foreach (var i in s.IncomeRecords) { i.Church = null; i.Department = null; i.Creator = null; i.Approver = null; }
            foreach (var e in s.Expenses) { e.Church = null; e.Department = null; e.Requester = null; e.Approver = null; }
            foreach (var b in s.Budgets) { b.Church = null; b.Department = null; }
            foreach (var m in s.MemberContributions) { m.Church = null; }

            await db.Dioceses.AddRangeAsync(s.Dioceses, ct);
            await db.IntermediateUnits.AddRangeAsync(s.IntermediateUnits, ct);
            await db.Churches.AddRangeAsync(s.Churches, ct);
            await db.ChurchDepartments.AddRangeAsync(s.ChurchDepartments, ct);
            await db.Users.AddRangeAsync(s.Users, ct);
            await db.UserPermissions.AddRangeAsync(s.UserPermissions, ct);
            await db.PasswordResetChallenges.AddRangeAsync(s.PasswordResetChallenges, ct);
            await db.IncomeRecords.AddRangeAsync(s.IncomeRecords, ct);
            await db.Expenses.AddRangeAsync(s.Expenses, ct);
            await db.MemberContributions.AddRangeAsync(s.MemberContributions, ct);
            await db.Payments.AddRangeAsync(s.Payments, ct);
            await db.CurrencyRates.AddRangeAsync(s.CurrencyRates, ct);
            await db.Budgets.AddRangeAsync(s.Budgets, ct);
            await db.Documents.AddRangeAsync(s.Documents, ct);
            await db.ChurchAssets.AddRangeAsync(s.ChurchAssets, ct);
            await db.Notifications.AddRangeAsync(s.Notifications, ct);
            await db.Donors.AddRangeAsync(s.Donors, ct);
            await db.AuditLogs.AddRangeAsync(s.AuditLogs, ct);
            await db.SystemLogs.AddRangeAsync(s.SystemLogs, ct);
            await db.LoginHistory.AddRangeAsync(s.LoginHistory, ct);
            await db.SaveChangesAsync(ct);
        }
    }
}
