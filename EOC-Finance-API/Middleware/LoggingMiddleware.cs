using System.Diagnostics;
using EOC.Finance.API.Models;
using EOC.Finance.API.Services;

namespace EOC.Finance.API.Middleware;

public class LoggingMiddleware
{
    private readonly RequestDelegate _next;
    private readonly ILogger<LoggingMiddleware> _logger;
    private readonly IBackgroundLogQueue _logQueue;

    public LoggingMiddleware(
        RequestDelegate next,
        ILogger<LoggingMiddleware> logger,
        IBackgroundLogQueue logQueue)
    {
        _next = next;
        _logger = logger;
        _logQueue = logQueue;
    }

    public async Task InvokeAsync(HttpContext context)
    {
        var sw = Stopwatch.StartNew();

        try
        {
            await _next(context);
            sw.Stop();

            _logger.LogInformation(
                "HTTP {Method} {Path} responded {StatusCode} in {ElapsedMs}ms (TraceId={TraceId})",
                context.Request.Method,
                context.Request.Path,
                context.Response.StatusCode,
                sw.ElapsedMilliseconds,
                context.TraceIdentifier);

            _logQueue.TryEnqueue(new SystemLog
            {
                Timestamp = DateTime.UtcNow,
                Level = "INFO",
                Category = "API",
                RequestPath = context.Request.Path,
                IpAddress = context.Connection.RemoteIpAddress?.ToString(),
                ElapsedMilliseconds = sw.ElapsedMilliseconds,
                Message = $"HTTP {context.Request.Method} {context.Response.StatusCode} in {sw.ElapsedMilliseconds}ms"
            });
        }
        catch (Exception ex)
        {
            sw.Stop();
            _logger.LogError(
                ex,
                "Unhandled exception on {Method} {Path} after {ElapsedMs}ms (TraceId={TraceId})",
                context.Request.Method,
                context.Request.Path,
                sw.ElapsedMilliseconds,
                context.TraceIdentifier);

            _logQueue.TryEnqueue(new SystemLog
            {
                Timestamp = DateTime.UtcNow,
                Level = "ERROR",
                Category = "API_EXCEPTION",
                RequestPath = context.Request.Path,
                IpAddress = context.Connection.RemoteIpAddress?.ToString(),
                ElapsedMilliseconds = sw.ElapsedMilliseconds,
                Message = ex.GetType().Name,
                Exception = context.TraceIdentifier
            });

            throw;
        }
    }
}
