using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Xunit;

namespace EOC.Finance.API.Tests;

/// <summary>
/// Relational database verification tests using SQLite in-memory mode.
/// Unlike EF Core InMemory, SQLite enforces real unique indexes, foreign keys,
/// and ACID transaction rollbacks.
/// </summary>
public class RelationalDbIntegrationTests : IDisposable
{
    private readonly SqliteConnection _connection;
    private readonly AppDbContext _db;

    public RelationalDbIntegrationTests()
    {
        _connection = new SqliteConnection("DataSource=:memory:");
        _connection.Open();

        var options = new DbContextOptionsBuilder<AppDbContext>()
            .UseSqlite(_connection)
            .Options;

        _db = new AppDbContext(options);
        _db.Database.EnsureCreated();

        SeedBaseHierarchy();
    }

    private void SeedBaseHierarchy()
    {
        _db.Dioceses.Add(new Diocese { Id = 1, Name = "Addis Ababa Diocese" });
        _db.Churches.Add(new Church { Id = 10, Name = "St. George Cathedral", DioceseId = 1 });
        _db.Users.Add(new User
        {
            Id = 100,
            Name = "Relational Test Treasurer",
            Email = "rel-treasurer@test.local",
            RoleId = 4,
            ChurchId = 10,
            PasswordHash = "hash",
            IsActive = true
        });
        _db.SaveChanges();
    }

    [Fact]
    public async Task UniqueIndex_RejectsDuplicateClientTransactionIdPerChurch()
    {
        _db.IncomeRecords.Add(new Income
        {
            ChurchId = 10,
            Amount = 500m,
            Source = "Tithe",
            Category = "Tithe",
            Status = "DRAFT",
            CreatedBy = 100,
            ClientTransactionId = "TX-REL-001"
        });
        await _db.SaveChangesAsync();

        _db.IncomeRecords.Add(new Income
        {
            ChurchId = 10,
            Amount = 500m,
            Source = "Tithe",
            Category = "Tithe",
            Status = "DRAFT",
            CreatedBy = 100,
            ClientTransactionId = "TX-REL-001"
        });

        await Assert.ThrowsAsync<DbUpdateException>(() => _db.SaveChangesAsync());
    }

    [Fact]
    public async Task UniqueIndex_RejectsDuplicatePaymentReferencePerChurch()
    {
        _db.Payments.Add(new Payment
        {
            Id = Guid.NewGuid(),
            ChurchId = 10,
            Amount = 250m,
            OriginalAmount = 250m,
            CurrencyCode = "ETB",
            ExchangeRate = 1m,
            PaymentType = "Tithe",
            PaymentMethod = "Telebirr",
            ReferenceNumber = "REF-UNIQUE-1",
            ReceiptNumber = "RCPT-REL-1",
            Status = "Pending",
            CreatedBy = 100
        });
        await _db.SaveChangesAsync();

        _db.Payments.Add(new Payment
        {
            Id = Guid.NewGuid(),
            ChurchId = 10,
            Amount = 250m,
            OriginalAmount = 250m,
            CurrencyCode = "ETB",
            ExchangeRate = 1m,
            PaymentType = "Tithe",
            PaymentMethod = "Telebirr",
            ReferenceNumber = "REF-UNIQUE-1",
            ReceiptNumber = "RCPT-REL-2",
            Status = "Pending",
            CreatedBy = 100
        });

        await Assert.ThrowsAsync<DbUpdateException>(() => _db.SaveChangesAsync());
    }

    [Fact]
    public async Task RelationalTransaction_RollbackDiscardsIncomeAndAuditLogAtomically()
    {
        await using var tx = await _db.Database.BeginTransactionAsync();

        _db.IncomeRecords.Add(new Income
        {
            ChurchId = 10,
            Amount = 1200m,
            Source = "Offering",
            Category = "Offering",
            Status = "DRAFT",
            CreatedBy = 100,
            ClientTransactionId = "TX-ROLLBACK-1"
        });
        _db.AuditLogs.Add(new AuditLog
        {
            UserId = 100,
            Action = "INCOME_CREATED",
            TableName = "Incomes",
            RecordId = 10,
            Details = "Should be rolled back"
        });
        await _db.SaveChangesAsync();

        await tx.RollbackAsync();

        _db.ChangeTracker.Clear();
        Assert.False(await _db.IncomeRecords.AnyAsync(i => i.ClientTransactionId == "TX-ROLLBACK-1"));
        Assert.False(await _db.AuditLogs.AnyAsync(a => a.Details == "Should be rolled back"));
    }

    [Fact]
    public async Task UniqueIndex_RejectsDuplicateProviderEventIdAndTransactionId()
    {
        _db.Payments.Add(new Payment
        {
            Id = Guid.NewGuid(),
            ChurchId = 10,
            Amount = 300m,
            OriginalAmount = 300m,
            CurrencyCode = "ETB",
            ExchangeRate = 1m,
            PaymentType = "Tithe",
            PaymentMethod = "Telebirr",
            ReceiptNumber = "RCPT-EVT-1",
            ProviderEventId = "EVT-UNIQUE-1",
            ProviderTransactionId = "PTX-UNIQUE-1",
            Status = "Completed",
            CreatedBy = 100
        });
        await _db.SaveChangesAsync();

        _db.Payments.Add(new Payment
        {
            Id = Guid.NewGuid(),
            ChurchId = 10,
            Amount = 300m,
            OriginalAmount = 300m,
            CurrencyCode = "ETB",
            ExchangeRate = 1m,
            PaymentType = "Tithe",
            PaymentMethod = "Telebirr",
            ReceiptNumber = "RCPT-EVT-2",
            ProviderEventId = "EVT-UNIQUE-1",
            ProviderTransactionId = "PTX-UNIQUE-2",
            Status = "Completed",
            CreatedBy = 100
        });

        await Assert.ThrowsAsync<DbUpdateException>(() => _db.SaveChangesAsync());
    }

    public void Dispose()
    {
        _db.Dispose();
        _connection.Dispose();
    }
}
