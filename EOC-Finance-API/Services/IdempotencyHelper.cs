using System.Data.Common;
using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Services;

public static class IdempotencyHelper
{
    public static bool IsUniqueConstraintViolation(DbUpdateException ex)
    {
        for (var current = ex.InnerException; current != null; current = current.InnerException)
        {
            if (current is DbException dbEx)
            {
                // SQL Server: 2601 (Cannot insert duplicate key row), 2627 (Violation of UNIQUE KEY constraint)
                // SQLite: 19 (SQLITE_CONSTRAINT)
                var prop = dbEx.GetType().GetProperty("Number") ?? dbEx.GetType().GetProperty("SqliteErrorCode");
                if (prop?.GetValue(dbEx) is int code && code is 2601 or 2627 or 19)
                {
                    return true;
                }
            }

            var msg = current.Message;
            if (msg.Contains("unique", StringComparison.OrdinalIgnoreCase) ||
                msg.Contains("duplicate", StringComparison.OrdinalIgnoreCase))
            {
                return true;
            }
        }

        return false;
    }

    /// <summary>
    /// Atomically persists a new financial entity and its corresponding AuditLog inside a database transaction,
    /// and recovers gracefully if a concurrent request inserted the same ClientTransactionId first.
    /// </summary>
    public static async Task<T> CreateAtomicWithIdempotencyAsync<T>(
        AppDbContext context,
        T entity,
        Func<T, AuditLog> buildAuditLog,
        Func<Task<T?>> findExistingAsync,
        CancellationToken ct = default) where T : class
    {
        await using var tx = context.Database.IsRelational()
            ? await context.Database.BeginTransactionAsync(ct)
            : null;

        context.Set<T>().Add(entity);
        try
        {
            await context.SaveChangesAsync(ct);

            context.AuditLogs.Add(buildAuditLog(entity));
            await context.SaveChangesAsync(ct);

            if (tx != null)
            {
                await tx.CommitAsync(ct);
            }
            return entity;
        }
        catch (DbUpdateException ex) when (IsUniqueConstraintViolation(ex))
        {
            if (tx != null)
            {
                await tx.RollbackAsync(ct);
            }
            context.Entry(entity).State = EntityState.Detached;

            var existing = await findExistingAsync();
            if (existing != null)
            {
                return existing;
            }
            throw;
        }
    }
}
