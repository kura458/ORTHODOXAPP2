using System.Threading.Channels;
using EOC.Finance.API.Data;
using EOC.Finance.API.Models;

namespace EOC.Finance.API.Services;

public interface IBackgroundLogQueue
{
    bool TryEnqueue(SystemLog log);
}

/// <summary>
/// Bounded in-memory queue and hosted worker for asynchronous operational SystemLog persistence.
/// Prevents per-request database latency and isolates logging failures from business endpoints.
/// </summary>
public sealed class BackgroundLogService : BackgroundService, IBackgroundLogQueue
{
    private readonly Channel<SystemLog> _channel;
    private readonly IServiceScopeFactory _scopeFactory;
    private readonly ILogger<BackgroundLogService> _logger;

    public BackgroundLogService(IServiceScopeFactory scopeFactory, ILogger<BackgroundLogService> logger)
    {
        _scopeFactory = scopeFactory;
        _logger = logger;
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
                await db.SaveChangesAsync(stoppingToken);
            }
            catch (OperationCanceledException) when (stoppingToken.IsCancellationRequested)
            {
                break;
            }
            catch (Exception ex)
            {
                // Operational log persistence failure must never crash the host or mask request errors.
                _logger.LogWarning(ex, "Failed to persist {Count} operational log entries.", batch.Count);
            }
        }
    }
}
