using EOC.Finance.API.Data;
using EOC.Finance.API.DTOs;
using Microsoft.EntityFrameworkCore;
using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading.Tasks;

namespace EOC.Finance.API.Services
{
    public interface IAdvancedAnalyticsService
    {
        Task<AdvancedAnalyticsReportDto> GetNationalFinancialReportAsync(int year, CancellationToken ct = default);
    }

    public class AdvancedAnalyticsService : IAdvancedAnalyticsService
    {
        private readonly AppDbContext _context;

        public AdvancedAnalyticsService(AppDbContext context)
        {
            _context = context;
        }

        public async Task<AdvancedAnalyticsReportDto> GetNationalFinancialReportAsync(int year, CancellationToken ct = default)
        {
            var report = new AdvancedAnalyticsReportDto();

            // 1. Income & Expense Trend Analysis (Monthly)
            for (int month = 1; month <= 12; month++)
            {
                var monthStart = new DateTime(year, month, 1);
                var monthEnd = monthStart.AddMonths(1).AddDays(-1);

                var income = await _context.IncomeRecords
                    .Where(i => i.Date >= monthStart && i.Date <= monthEnd && i.Status == "APPROVED")
                    .SumAsync(i => (decimal)i.Amount);

                var expense = await _context.Expenses
                    .Where(e => e.Date >= monthStart && e.Date <= monthEnd && e.Status == "FINAL_APPROVED")
                    .SumAsync(e => (decimal)e.Amount);

                report.YearlyTrends.Add(new MonthlyTrendDto
                {
                    Month = monthStart.ToString("MMM"),
                    TotalIncome = income,
                    TotalExpense = expense
                });
            }

            // 2. Church Performance Ranking
            var churches = await _context.Churches.ToListAsync();
            var performanceList = new List<ChurchPerformanceDto>();

            foreach (var church in churches)
            {
                var totalInc = await _context.IncomeRecords
                    .Where(i => i.ChurchId == church.Id && i.Status == "APPROVED")
                    .SumAsync(i => (decimal)i.Amount);

                var totalExp = await _context.Expenses
                    .Where(e => e.ChurchId == church.Id && e.Status == "FINAL_APPROVED")
                    .SumAsync(e => (decimal)e.Amount);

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

            // 3. Donation Behavior Tracking
            // Retention metric: percentage of distinct approved contributors in the reporting year
            // who either made >= 2 distinct approved contributions in that year or also contributed
            // in the immediately preceding year. Zero denominators yield 0%.
            var yearStart = new DateTime(year, 1, 1, 0, 0, 0, DateTimeKind.Utc);
            var nextYearStart = yearStart.AddYears(1);
            var prevYearStart = yearStart.AddYears(-1);

            var currentPeriodContributions = await _context.MemberContributions
                .AsNoTracking()
                .Where(c => c.Status == EOC.Finance.API.Constants.TransactionStatuses.Approved &&
                            c.Date >= yearStart && c.Date < nextYearStart)
                .ToListAsync(ct);

            var previousDonorIds = await _context.MemberContributions
                .AsNoTracking()
                .Where(c => c.Status == EOC.Finance.API.Constants.TransactionStatuses.Approved &&
                            c.Date >= prevYearStart && c.Date < yearStart)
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
