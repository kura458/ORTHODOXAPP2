using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using EOC.Finance.API.DTOs;
using Microsoft.EntityFrameworkCore;


namespace EOC.Finance.API.Services
{
    public interface IReportService
    {
        Task<ChurchFinancialReportDto> GenerateChurchReportAsync(long churchId);
        Task<DioceseFinancialReportDto> GenerateDioceseReportAsync(long dioceseId);
        Task<NationalFinancialReportDto> GenerateNationalReportAsync();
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

        public async Task<ChurchFinancialReportDto> GenerateChurchReportAsync(long churchId)
        {
            var church = await _context.Churches.FindAsync(churchId);
            if (church == null) throw new Exception("Church not found");

            var totalIncome = await _context.IncomeRecords
                .Where(i => i.ChurchId == churchId && i.Status == "APPROVED")
                .SumAsync(i => (decimal)i.Amount);

            var totalExpenses = await _context.Expenses
                .Where(e => e.ChurchId == churchId && e.Status == "APPROVED")
                .SumAsync(e => (decimal)e.Amount);

            return new ChurchFinancialReportDto
            {
                ChurchId = church.Id,
                ChurchName = church.Name,
                TotalIncome = totalIncome,
                TotalExpenses = totalExpenses,
                NetBalance = totalIncome - totalExpenses,
                GeneratedAt = DateTime.UtcNow
            };
        }

        public async Task<DioceseFinancialReportDto> GenerateDioceseReportAsync(long dioceseId)
        {
            var diocese = await _context.Dioceses.FindAsync(dioceseId);
            if (diocese == null) throw new Exception("Diocese not found");

            var churches = await _context.Churches.Where(c => c.DioceseId == dioceseId).ToListAsync();
            var churchReports = new List<ChurchFinancialReportDto>();
            
            decimal sumIncome = 0;
            decimal sumExpenses = 0;

            foreach(var church in churches)
            {
                var report = await GenerateChurchReportAsync(church.Id);
                churchReports.Add(report);
                sumIncome += report.TotalIncome;
                sumExpenses += report.TotalExpenses;
            }

            return new DioceseFinancialReportDto
            {
                DioceseId = diocese.Id,
                DioceseName = diocese.Name,
                SumTotalIncome = sumIncome,
                SumTotalExpenses = sumExpenses,
                TotalNetBalance = sumIncome - sumExpenses,
                ChurchComparisons = churchReports.OrderByDescending(r => r.NetBalance).ToList()
            };
        }

        public async Task<NationalFinancialReportDto> GenerateNationalReportAsync()
        {
            var dioceses = await _context.Dioceses.ToListAsync();
            var dioceseReports = new List<DioceseFinancialReportDto>();

            decimal nationalIncome = 0;
            decimal nationalExpenses = 0;

            foreach(var diocese in dioceses)
            {
                var report = await GenerateDioceseReportAsync(diocese.Id);
                dioceseReports.Add(report);
                nationalIncome += report.SumTotalIncome;
                nationalExpenses += report.SumTotalExpenses;
            }

            return new NationalFinancialReportDto
            {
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
