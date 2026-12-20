using System.Diagnostics;
using System.Net;
using System.Net.Sockets;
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
        var sanitizedPath = SanitizePath(context.Request.Path.Value);
        var maskedIp = MaskIpAddress(context.Connection.RemoteIpAddress);

        try
        {
            await _next(context);
            sw.Stop();

            _logger.LogInformation(
                "HTTP {Method} {Path} responded {StatusCode} in {ElapsedMs}ms (TraceId={TraceId})",
                context.Request.Method,
                sanitizedPath,
                context.Response.StatusCode,
                sw.ElapsedMilliseconds,
                context.TraceIdentifier);

            _logQueue.TryEnqueue(new SystemLog
            {
                Timestamp = DateTime.UtcNow,
                Level = "INFO",
                Category = "API",
                RequestPath = sanitizedPath,
                IpAddress = maskedIp,
                ElapsedMilliseconds = sw.ElapsedMilliseconds,
                Message = $"HTTP {context.Request.Method} {context.Response.StatusCode} in {sw.ElapsedMilliseconds}ms"
            });
        }
        catch (Exception ex)
        {
            sw.Stop();
            _logger.LogError(
                "Unhandled {ExceptionType} on {Method} {Path} after {ElapsedMs}ms (TraceId={TraceId})",
                ex.GetType().Name,
                context.Request.Method,
                sanitizedPath,
                sw.ElapsedMilliseconds,
                context.TraceIdentifier);

            _logQueue.TryEnqueue(new SystemLog
            {
                Timestamp = DateTime.UtcNow,
                Level = "ERROR",
                Category = "API_EXCEPTION",
                RequestPath = sanitizedPath,
                IpAddress = maskedIp,
                ElapsedMilliseconds = sw.ElapsedMilliseconds,
                Message = ex.GetType().Name,
                Exception = context.TraceIdentifier
            });

            throw;
        }
    }

    public static string? MaskIpAddress(IPAddress? address)
    {
        if (address == null) return null;
        if (address.IsIPv4MappedToIPv6) address = address.MapToIPv4();

        if (address.AddressFamily == AddressFamily.InterNetwork)
        {
            var bytes = address.GetAddressBytes();
            return $"{bytes[0]}.{bytes[1]}.{bytes[2]}.xxx";
        }

        if (address.AddressFamily == AddressFamily.InterNetworkV6)
        {
            var parts = address.ToString().Split(':');
            return parts.Length >= 3
                ? $"{parts[0]}:{parts[1]}:{parts[2]}::xxxx"
                : "::xxxx";
        }

        return "masked";
    }

    public static string SanitizePath(string? path)
    {
        if (string.IsNullOrWhiteSpace(path)) return "/";
        var qIdx = path.IndexOf('?', StringComparison.Ordinal);
        return qIdx >= 0 ? path[..qIdx] : path;
    }
}
