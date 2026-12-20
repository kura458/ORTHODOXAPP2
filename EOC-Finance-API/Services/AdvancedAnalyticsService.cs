using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.DTOs;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Services
{
    public interface IAdvancedAnalyticsService
    {
        Task<AdvancedAnalyticsReportDto> GetNationalFinancialReportAsync(int year, CancellationToken ct = default);
        Task<AdvancedAnalyticsReportDto> GetScopedFinancialReportAsync(int year, IReadOnlyList<long>? scopedChurchIds, CancellationToken ct = default);
    }

    public class AdvancedAnalyticsService : IAdvancedAnalyticsService
    {
        private readonly AppDbContext _context;

        public AdvancedAnalyticsService(AppDbContext context)
        {
            _context = context;
        }

        public Task<AdvancedAnalyticsReportDto> GetNationalFinancialReportAsync(int year, CancellationToken ct = default)
            => GetScopedFinancialReportAsync(year, null, ct);

        public async Task<AdvancedAnalyticsReportDto> GetScopedFinancialReportAsync(
            int year,
            IReadOnlyList<long>? scopedChurchIds,
            CancellationToken ct = default)
        {
            var report = new AdvancedAnalyticsReportDto();
            if (scopedChurchIds is { Count: 0 })
            {
                return report;
            }

            var approvedIncomes = _context.IncomeRecords.AsNoTracking()
                .Where(i => i.Status == TransactionStatuses.Approved);
            var approvedExpenses = _context.Expenses.AsNoTracking()
                .Where(e => e.Status == TransactionStatuses.Approved);
            var churchesQuery = _context.Churches.AsNoTracking();
            var donorsQuery = _context.Donors.AsNoTracking();

            if (scopedChurchIds != null)
            {
                approvedIncomes = approvedIncomes.Where(i => scopedChurchIds.Contains(i.ChurchId));
                approvedExpenses = approvedExpenses.Where(e => scopedChurchIds.Contains(e.ChurchId));
                churchesQuery = churchesQuery.Where(c => scopedChurchIds.Contains(c.Id));
                donorsQuery = donorsQuery.Where(d => scopedChurchIds.Contains(d.ChurchId));
            }

            // 1. Income & Expense Trend Analysis (Monthly)
            for (int month = 1; month <= 12; month++)
            {
                var monthStart = new DateTime(year, month, 1, 0, 0, 0, DateTimeKind.Utc);
                var nextMonthStart = monthStart.AddMonths(1);

                var income = await approvedIncomes
                    .Where(i => i.Date >= monthStart && i.Date < nextMonthStart)
                    .SumAsync(i => (decimal?)i.Amount, ct) ?? 0m;

                var expense = await approvedExpenses
                    .Where(e => e.Date >= monthStart && e.Date < nextMonthStart)
                    .SumAsync(e => (decimal?)e.Amount, ct) ?? 0m;

                report.YearlyTrends.Add(new MonthlyTrendDto
                {
                    Month = monthStart.ToString("MMM"),
                    TotalIncome = income,
                    TotalExpense = expense
                });
            }

            // 2. Church Performance Ranking (within authorized scope)
            var churches = await churchesQuery.ToListAsync(ct);
            var performanceList = new List<ChurchPerformanceDto>(churches.Count);

            foreach (var church in churches)
            {
                var totalInc = await approvedIncomes
                    .Where(i => i.ChurchId == church.Id)
                    .SumAsync(i => (decimal?)i.Amount, ct) ?? 0m;

                var totalExp = await approvedExpenses
                    .Where(e => e.ChurchId == church.Id)
                    .SumAsync(e => (decimal?)e.Amount, ct) ?? 0m;

                performanceList.Add(new ChurchPerformanceDto
                {
                    ChurchId = church.Id,
                    ChurchName = church.Name,
                    NetBalance = totalInc - totalExp
                });
            }

            report.TopPerformingChurches = performanceList
                .OrderByDescending(p => p.NetBalance)
                .Select((p, index) => { p.Rank = index + 1; return p; })
                .Take(10)
                .ToList();

            // 3. Donation Behavior Tracking (within authorized scope)
            var donors = await donorsQuery.ToListAsync(ct);
            if (donors.Any())
            {
                report.DonorInsights.TotalDonors = donors.Count;
                report.DonorInsights.AverageDonation = donors.Average(d => d.TotalDonatedAmount);
                var repeatDonors = donors.Count(d => d.TotalDonatedAmount > 0);
                report.DonorInsights.RetentionRate = (decimal)repeatDonors / donors.Count * 100;
            }

            return report;
        }
    }
}
