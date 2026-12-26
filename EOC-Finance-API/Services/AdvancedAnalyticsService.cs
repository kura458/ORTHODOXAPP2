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
                approvedIncomes = approvedIncomes.Where(i => i.ChurchId.HasValue && scopedChurchIds.Contains(i.ChurchId.Value));
                approvedExpenses = approvedExpenses.Where(e => e.ChurchId.HasValue && scopedChurchIds.Contains(e.ChurchId.Value));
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
            // Retention metric: percentage of distinct approved contributors in the reporting year
            // who either made >= 2 distinct approved contributions in that year or also contributed
            // in the immediately preceding year. Zero denominators yield 0%.
            var yearStart = new DateTime(year, 1, 1, 0, 0, 0, DateTimeKind.Utc);
            var nextYearStart = yearStart.AddYears(1);
            var prevYearStart = yearStart.AddYears(-1);

            var scopedContributions = _context.MemberContributions
                .AsNoTracking()
                .Where(c => c.Status == TransactionStatuses.Approved);
            if (scopedChurchIds != null)
            {
                scopedContributions = scopedContributions.Where(c => scopedChurchIds.Contains(c.ChurchId));
            }

            var currentPeriodContributions = await scopedContributions
                .Where(c => c.Date >= yearStart && c.Date < nextYearStart)
                .ToListAsync(ct);

            var previousDonorIds = await scopedContributions
                .Where(c => c.Date >= prevYearStart && c.Date < yearStart)
                .Select(c => c.MemberId)
                .Distinct()
                .ToListAsync(ct);
            var previousDonorSet = previousDonorIds.ToHashSet();

            var groupedByMember = currentPeriodContributions
                .GroupBy(c => c.MemberId)
                .ToList();

            if (groupedByMember.Count > 0)
            {
                report.DonorInsights.TotalDonors = groupedByMember.Count;
                report.DonorInsights.AverageDonation = Math.Round(currentPeriodContributions.Average(c => c.Amount), 2);

                var retainedCount = groupedByMember.Count(g => g.Count() >= 2 || previousDonorSet.Contains(g.Key));
                report.DonorInsights.RetentionRate = Math.Round((decimal)retainedCount / groupedByMember.Count * 100m, 2);
            }
            else
            {
                report.DonorInsights.TotalDonors = 0;
                report.DonorInsights.AverageDonation = 0m;
                report.DonorInsights.RetentionRate = 0m;
            }

            return report;
        }
    }
}
