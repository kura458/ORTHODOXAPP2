using System.Threading.Channels;
using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Services;

public interface IBackgroundLogQueue
{
    bool TryEnqueue(SystemLog log);
}

/// <summary>
/// Bounded in-memory queue and hosted worker for asynchronous operational SystemLog persistence.
/// Enforces configured retention (default 90 days) and isolates logging failures from business endpoints.
/// </summary>
public sealed class BackgroundLogService : BackgroundService, IBackgroundLogQueue
{
    private readonly Channel<SystemLog> _channel;
    private readonly IServiceScopeFactory _scopeFactory;
    private readonly ILogger<BackgroundLogService> _logger;
    private readonly int _retentionDays;
    private DateTime _lastPurgeUtc = DateTime.MinValue;

    public BackgroundLogService(
        IServiceScopeFactory scopeFactory,
        ILogger<BackgroundLogService> logger,
        IConfiguration? config = null)
    {
        _scopeFactory = scopeFactory;
        _logger = logger;
        _retentionDays = Math.Max(1, config?.GetValue<int?>("Logging:RetentionDays") ?? 90);
        _channel = Channel.CreateBounded<SystemLog>(new BoundedChannelOptions(1024)
        {
            FullMode = BoundedChannelFullMode.DropOldest,
            SingleReader = true,
            SingleWriter = false
        });
    }

    public bool TryEnqueue(SystemLog log) => _channel.Writer.TryWrite(log);

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        await foreach (var first in _channel.Reader.ReadAllAsync(stoppingToken))
        {
            var batch = new List<SystemLog>(32) { first };
            while (batch.Count < 32 && _channel.Reader.TryRead(out var next))
            {
                batch.Add(next);
            }

            try
            {
                using var scope = _scopeFactory.CreateScope();
                var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
                db.SystemLogs.AddRange(batch);

                // Enforce log retention policy at most once per hour
                if ((DateTime.UtcNow - _lastPurgeUtc) >= TimeSpan.FromHours(1))
                {
                    var cutoff = DateTime.UtcNow.AddDays(-_retentionDays);
                    var expired = await db.SystemLogs
                        .Where(l => l.Timestamp < cutoff)
                        .ToListAsync(stoppingToken);
                    if (expired.Count > 0)
                    {
                        db.SystemLogs.RemoveRange(expired);
                    }
                    _lastPurgeUtc = DateTime.UtcNow;
                }

                await db.SaveChangesAsync(stoppingToken);
            }
            catch (OperationCanceledException) when (stoppingToken.IsCancellationRequested)
            {
                break;
            }
            catch (Exception ex)
            {
                _logger.LogWarning("Failed to persist {Count} operational log entries ({ErrorType}).", batch.Count, ex.GetType().Name);
            }
        }
    }
}
