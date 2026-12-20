using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;
using System;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.Extensions.DependencyInjection;
using EOC.Finance.API.Services;

namespace EOC.Finance.API.Workers
{
    public class DailyBackupWorker : BackgroundService
    {
        private readonly IServiceProvider _services;
        private readonly ILogger<DailyBackupWorker> _logger;

        public DailyBackupWorker(IServiceProvider services, ILogger<DailyBackupWorker> logger)
        {
            _services = services;
            _logger = logger;
        }

        protected override async Task ExecuteAsync(CancellationToken stoppingToken)
        {
            while (!stoppingToken.IsCancellationRequested)
            {
                try
                {
                    var now = DateTime.UtcNow;
                    var nextRunTime = now.Date.AddDays(1);
                    var delay = nextRunTime - now;

                    await Task.Delay(delay, stoppingToken);
                    await RunBackupOnceAsync(stoppingToken);
                }
                catch (OperationCanceledException) when (stoppingToken.IsCancellationRequested)
                {
                    _logger.LogInformation("DailyBackupWorker stopping due to host cancellation.");
                    break;
                }
                catch (Exception ex)
                {
                    _logger.LogError(ex, "DailyBackupWorker encountered an unexpected error; retrying after backoff.");
                    try
                    {
                        await Task.Delay(TimeSpan.FromMinutes(5), stoppingToken);
                    }
                    catch (OperationCanceledException) when (stoppingToken.IsCancellationRequested)
                    {
                        break;
                    }
                }
            }
        }

        internal async Task RunBackupOnceAsync(CancellationToken stoppingToken)
        {
            using var scope = _services.CreateScope();
            var backupService = scope.ServiceProvider.GetRequiredService<IBackupService>();
            var fileName = await backupService.CreateBackupAsync(stoppingToken);
            _logger.LogInformation("Daily scheduled backup completed: {BackupFile}", fileName);
        }
    }
}
