using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using EOC.Finance.API.DTOs;
using Microsoft.EntityFrameworkCore;


namespace EOC.Finance.API.Services
{
    public interface IReportService
    {
        Task<ChurchFinancialReportDto> GenerateChurchReportAsync(long churchId, string period = "ALL", CancellationToken ct = default, string currency = "ETB");
        Task<IntermediateUnitFinancialReportDto> GenerateIntermediateUnitReportAsync(long unitId, string period = "ALL", CancellationToken ct = default);
        Task<DepartmentFinancialReportDto> GenerateDepartmentReportAsync(long departmentId, string period = "ALL", CancellationToken ct = default, string currency = "ETB");
        Task<DioceseFinancialReportDto> GenerateDioceseReportAsync(long dioceseId, string period = "ALL", CancellationToken ct = default);
        Task<NationalFinancialReportDto> GenerateNationalReportAsync(string period = "ALL", CancellationToken ct = default);
        Task<IEnumerable<ReportDto>> GetReportsByChurchAsync(long churchId);
        Task<ReportDto> GenerateReportAsync(long churchId, string type, long userId);
    }

    public class ReportService : IReportService
    {
        private readonly AppDbContext _context;

        public ReportService(AppDbContext context)
        {
            _context = context;
        }

        private static (string NormalizedPeriod, DateTime? CutoffUtc) ResolvePeriodCutoff(string? period)
        {
            var normalized = (period ?? "ALL").Trim().ToUpperInvariant();
            var now = DateTime.UtcNow;
            DateTime? cutoff = normalized switch
            {
                "DAILY" => now.Date,
                "MONTHLY" => new DateTime(now.Year, now.Month, 1, 0, 0, 0, DateTimeKind.Utc),
                "YEARLY" => new DateTime(now.Year, 1, 1, 0, 0, 0, DateTimeKind.Utc),
                _ => null
            };
            return (cutoff.HasValue ? normalized : "ALL", cutoff);
        }

        public async Task<ChurchFinancialReportDto> GenerateChurchReportAsync(long churchId, string period = "ALL", CancellationToken ct = default, string currency = "ETB")
        {
            var church = await _context.Churches.FindAsync(new object[] { churchId }, ct)
                ?? throw new Exception("Church not found");

            var (normalizedPeriod, cutoff) = ResolvePeriodCutoff(period);
            var normalizedCurrency = string.IsNullOrWhiteSpace(currency) ? "ETB" : currency.Trim().ToUpperInvariant();

            var incomeQuery = _context.IncomeRecords
                .Where(i => i.ChurchId == churchId && i.Status == "APPROVED" && i.Currency == normalizedCurrency);
            var expenseQuery = _context.Expenses
                .Where(e => e.ChurchId == churchId && e.Status == "APPROVED" && e.Currency == normalizedCurrency);

            if (cutoff.HasValue)
            {
                incomeQuery = incomeQuery.Where(i => i.Date >= cutoff.Value);
                expenseQuery = expenseQuery.Where(e => e.Date >= cutoff.Value);
            }

            var totalIncome = (await incomeQuery.Select(i => i.Amount).ToListAsync(ct)).Sum();
            var totalExpenses = (await expenseQuery.Select(e => e.Amount).ToListAsync(ct)).Sum();

            return new ChurchFinancialReportDto
            {
                ChurchId = church.Id,
                ChurchName = church.Name,
                Period = normalizedPeriod,
                TotalIncome = totalIncome,
                TotalExpenses = totalExpenses,
                NetBalance = totalIncome - totalExpenses,
                GeneratedAt = DateTime.UtcNow
            };
        }

        public async Task<IntermediateUnitFinancialReportDto> GenerateIntermediateUnitReportAsync(long unitId, string period = "ALL", CancellationToken ct = default)
        {
            var unit = await _context.IntermediateUnits.FindAsync(new object[] { unitId }, ct)
                ?? throw new Exception("Intermediate unit not found");

            var (normalizedPeriod, _) = ResolvePeriodCutoff(period);
            var churches = await _context.Churches.Where(c => c.IntermediateUnitId == unitId).ToListAsync(ct);

            var comparisons = new List<ChurchFinancialReportDto>();
            decimal sumIncome = 0m;
            decimal sumExpenses = 0m;

            foreach (var church in churches)
            {
                var report = await GenerateChurchReportAsync(church.Id, normalizedPeriod, ct);
                comparisons.Add(report);
                sumIncome += report.TotalIncome;
                sumExpenses += report.TotalExpenses;
            }

            return new IntermediateUnitFinancialReportDto
            {
                IntermediateUnitId = unit.Id,
                IntermediateUnitName = unit.Name,
                DioceseId = unit.DioceseId,
                Period = normalizedPeriod,
                TotalIncome = sumIncome,
                TotalExpenses = sumExpenses,
                NetBalance = sumIncome - sumExpenses,
                ChurchComparisons = comparisons.OrderByDescending(r => r.NetBalance).ToList(),
                GeneratedAt = DateTime.UtcNow
            };
        }

        public async Task<DepartmentFinancialReportDto> GenerateDepartmentReportAsync(long departmentId, string period = "ALL", CancellationToken ct = default, string currency = "ETB")
        {
            var dept = await _context.ChurchDepartments.FindAsync(new object[] { departmentId }, ct)
                ?? throw new Exception("Department not found");

            var (normalizedPeriod, cutoff) = ResolvePeriodCutoff(period);
            var normalizedCurrency = string.IsNullOrWhiteSpace(currency) ? "ETB" : currency.Trim().ToUpperInvariant();

            var incomeQuery = _context.IncomeRecords
                .Where(i => i.ChurchId == dept.ChurchId && i.Status == "APPROVED" && i.DepartmentId == dept.Id && i.Currency == normalizedCurrency);
            var expenseQuery = _context.Expenses
                .Where(e => e.ChurchId == dept.ChurchId && e.Status == "APPROVED" && e.DepartmentId == dept.Id && e.Currency == normalizedCurrency);

            if (cutoff.HasValue)
            {
                incomeQuery = incomeQuery.Where(i => i.Date >= cutoff.Value);
                expenseQuery = expenseQuery.Where(e => e.Date >= cutoff.Value);
            }

            var totalIncome = (await incomeQuery.Select(i => i.Amount).ToListAsync(ct)).Sum();
            var totalExpenses = (await expenseQuery.Select(e => e.Amount).ToListAsync(ct)).Sum();

            return new DepartmentFinancialReportDto
            {
                DepartmentId = dept.Id,
                DepartmentName = dept.Name,
                ChurchId = dept.ChurchId,
                Period = normalizedPeriod,
                TotalIncome = totalIncome,
                TotalExpenses = totalExpenses,
                NetBalance = totalIncome - totalExpenses,
                GeneratedAt = DateTime.UtcNow
            };
        }

        public async Task<DioceseFinancialReportDto> GenerateDioceseReportAsync(long dioceseId, string period = "ALL", CancellationToken ct = default)
        {
            var diocese = await _context.Dioceses.FindAsync(new object[] { dioceseId }, ct)
                ?? throw new Exception("Diocese not found");

            var (normalizedPeriod, _) = ResolvePeriodCutoff(period);
            var churches = await _context.Churches.Where(c => c.DioceseId == dioceseId).ToListAsync(ct);
            var churchReports = new List<ChurchFinancialReportDto>();

            decimal sumIncome = 0;
            decimal sumExpenses = 0;

            foreach (var church in churches)
            {
                var report = await GenerateChurchReportAsync(church.Id, normalizedPeriod, ct);
                churchReports.Add(report);
                sumIncome += report.TotalIncome;
                sumExpenses += report.TotalExpenses;
            }

            return new DioceseFinancialReportDto
            {
                DioceseId = diocese.Id,
                DioceseName = diocese.Name,
                Period = normalizedPeriod,
                SumTotalIncome = sumIncome,
                SumTotalExpenses = sumExpenses,
                TotalNetBalance = sumIncome - sumExpenses,
                ChurchComparisons = churchReports.OrderByDescending(r => r.NetBalance).ToList()
            };
        }

        public async Task<NationalFinancialReportDto> GenerateNationalReportAsync(string period = "ALL", CancellationToken ct = default)
        {
            var (normalizedPeriod, _) = ResolvePeriodCutoff(period);
            var dioceses = await _context.Dioceses.ToListAsync(ct);
            var dioceseReports = new List<DioceseFinancialReportDto>();

            decimal nationalIncome = 0;
            decimal nationalExpenses = 0;

            foreach (var diocese in dioceses)
            {
                var report = await GenerateDioceseReportAsync(diocese.Id, normalizedPeriod, ct);
                dioceseReports.Add(report);
                nationalIncome += report.SumTotalIncome;
                nationalExpenses += report.SumTotalExpenses;
            }

            return new NationalFinancialReportDto
            {
                Period = normalizedPeriod,
                AllEthiopiaTotalIncome = nationalIncome,
                AllEthiopiaTotalExpenses = nationalExpenses,
                NationalReserve = nationalIncome - nationalExpenses,
                DioceseRankings = dioceseReports.OrderByDescending(r => r.TotalNetBalance).ToList()
            };
        }

        public async Task<IEnumerable<ReportDto>> GetReportsByChurchAsync(long churchId)
        {
            var documents = await _context.Documents
                .Include(d => d.Church)
                .Where(d => d.ChurchId == churchId && d.FileType == "AnnualReport")
                .ToListAsync();

            return documents.Select(d => new ReportDto
            {
                Id = Math.Abs(BitConverter.ToInt64(d.Id.ToByteArray(), 0)),
                Title = d.FileName,
                Type = "ANNUAL",
                Format = "PDF",
                GeneratedAt = d.UploadedAt,
                FileUrl = d.BlobStorageUrl,
                ChurchId = d.ChurchId,
                ChurchName = d.Church?.Name
            });
        }

        public async Task<ReportDto> GenerateReportAsync(long churchId, string type, long userId)
        {
            var churchReport = await GenerateChurchReportAsync(churchId);
            
            var docId = Guid.NewGuid();
            var document = new Document
            {
                Id = docId,
                ChurchId = churchId,
                UploadedBy = userId,
                FileName = $"{type}_Report_{DateTime.UtcNow:yyyyMMdd}.pdf",
                FileType = "AnnualReport",
                BlobStorageUrl = $"https://api.tewahedo-finance.org/reports/{docId}.pdf",
                Version = 1,
                UploadedAt = DateTime.UtcNow
            };

            _context.Documents.Add(document);
            await _context.SaveChangesAsync();

            return new ReportDto
            {
                Id = Math.Abs(BitConverter.ToInt64(document.Id.ToByteArray(), 0)),
                Title = document.FileName,
                Type = type,
                Format = "PDF",
                GeneratedAt = document.UploadedAt,
                FileUrl = document.BlobStorageUrl,
                ChurchId = churchId,
                ChurchName = churchReport.ChurchName
            };
        }
    }
}
