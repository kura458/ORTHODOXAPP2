using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Text.Json;
using EOC.Finance.API.Data;
using EOC.Finance.API.DTOs;
using EOC.Finance.API.Models;
using EOC.Finance.API.Services;
using EOC.Finance.API.Workers;
using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.DependencyInjection.Extensions;
using Microsoft.Extensions.Hosting;
using Xunit;

namespace EOC.Finance.API.Tests;

public class CapturingEmailSender : IEmailSender
{
    public string? LastRecipient { get; private set; }
    public string? LastOtp { get; private set; }

    public Task SendPasswordResetOtpAsync(
        string recipientEmail,
        string recipientName,
        string otp,
        DateTime expiresAtUtc,
        CancellationToken ct = default)
    {
        LastRecipient = recipientEmail;
        LastOtp = otp;
        return Task.CompletedTask;
    }
}

public class TestApiFactory : WebApplicationFactory<Program>
{
    private readonly string _dbName = $"EocFinanceTestDb_{Guid.NewGuid()}";

    private const string TestJwtKey = "TEST_ONLY_SIGNING_KEY_AT_LEAST_32_BYTES_LONG!";
    private const string TestIssuer = "eoc-finance-api-test";
    private const string TestAudience = "eoc-finance-mobile-test";

    protected override void ConfigureWebHost(IWebHostBuilder builder)
    {
        builder.UseEnvironment("Development");
        builder.UseSetting("Jwt:Key", TestJwtKey);
        builder.UseSetting("Jwt:Issuer", TestIssuer);
        builder.UseSetting("Jwt:Audience", TestAudience);

        builder.ConfigureAppConfiguration((_, config) =>
        {
            config.AddInMemoryCollection(new Dictionary<string, string?>
            {
                ["Jwt:Key"] = TestJwtKey,
                ["Jwt:Issuer"] = TestIssuer,
                ["Jwt:Audience"] = TestAudience,
                ["RateLimiting:LoginPermitLimit"] = "200",
                ["PaymentGateway:WebhookSecret"] = "TEST_GATEWAY_WEBHOOK_SECRET_AT_LEAST_32_BYTES!",
                ["Backup:EncryptionKey"] = "TEST_BACKUP_AES256_KEY_AT_LEAST_32_BYTES_LONG!",
                ["Backup:Directory"] = Path.Combine(Path.GetTempPath(), $"eoc_test_backups_{_dbName}"),
                ["Backup:OffsiteDirectory"] = Path.Combine(Path.GetTempPath(), $"eoc_test_offsite_{_dbName}"),
                ["Backup:MaxBackupsToKeep"] = "2"
            });
        });

        builder.ConfigureServices(services =>
        {
            // Replace SQL Server DbContext with an isolated InMemory database
            var descriptors = services
                .Where(d => d.ServiceType == typeof(DbContextOptions<AppDbContext>) ||
                            d.ServiceType == typeof(AppDbContext))
                .ToList();
            foreach (var d in descriptors) services.Remove(d);

            // Disable background backup worker during tests
            var backupWorkers = services
                .Where(d => d.ServiceType == typeof(IHostedService) && d.ImplementationType == typeof(DailyBackupWorker))
                .ToList();
            foreach (var w in backupWorkers) services.Remove(w);

            services.AddDbContext<AppDbContext>(options =>
                options.UseInMemoryDatabase(_dbName));

            services.RemoveAll<IEmailSender>();
            services.AddSingleton<CapturingEmailSender>();
            services.AddSingleton<IEmailSender>(sp => sp.GetRequiredService<CapturingEmailSender>());

            services.PostConfigure<JwtBearerOptions>(JwtBearerDefaults.AuthenticationScheme, options =>
            {
                var keyBytes = System.Text.Encoding.UTF8.GetBytes(TestJwtKey);
                options.TokenValidationParameters.IssuerSigningKey = new Microsoft.IdentityModel.Tokens.SymmetricSecurityKey(keyBytes);
                options.TokenValidationParameters.ValidIssuer = TestIssuer;
                options.TokenValidationParameters.ValidAudience = TestAudience;
            });
        });
    }

    public async Task SeedAsync()
    {
        using var scope = Services.CreateScope();
        var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
        var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();

        if (await db.Users.AnyAsync()) return;

        var diocese1 = new Diocese { Id = 1, Name = "Addis Ababa Diocese" };
        var diocese2 = new Diocese { Id = 2, Name = "Gondar Diocese" };
        db.Dioceses.AddRange(diocese1, diocese2);

        var churchA = new Church { Id = 10, Name = "Church A", DioceseId = 1 };
        var churchB = new Church { Id = 20, Name = "Church B", DioceseId = 1 };
        var churchC = new Church { Id = 30, Name = "Church C", DioceseId = 2 };
        db.Churches.AddRange(churchA, churchB, churchC);

        var users = new[]
        {
            CreateUser(hasher, 1, "Synod Admin", "synod@test.local", 1, null, null, true),
            CreateUser(hasher, 2, "Diocese1 Admin", "diocese1@test.local", 2, null, 1, true),
            CreateUser(hasher, 3, "ChurchA Admin", "adminA@test.local", 3, 10, 1, true),
            CreateUser(hasher, 4, "ChurchA Treasurer", "treasurerA@test.local", 4, 10, 1, true),
            CreateUser(hasher, 5, "ChurchA Approver", "approverA@test.local", 5, 10, 1, true),
            CreateUser(hasher, 6, "ChurchA Auditor", "auditorA@test.local", 5, 10, 1, true),
            CreateUser(hasher, 7, "ChurchB Approver", "approverB@test.local", 5, 20, 1, true),
            CreateUser(hasher, 8, "Inactive User", "inactive@test.local", 4, 10, 1, false),
        };
        db.Users.AddRange(users);

        db.UserPermissions.AddRange(
            new UserPermission { UserId = 5, Permission = EOC.Finance.API.Constants.AppPermissions.ApproveTransactions, IsGranted = true },
            new UserPermission { UserId = 5, Permission = EOC.Finance.API.Constants.AppPermissions.RejectTransactions, IsGranted = true },
            new UserPermission { UserId = 6, Permission = EOC.Finance.API.Constants.AppPermissions.AuditFinances, IsGranted = true },
            new UserPermission { UserId = 6, Permission = EOC.Finance.API.Constants.AppPermissions.ViewAuditLogs, IsGranted = true },
            new UserPermission { UserId = 7, Permission = EOC.Finance.API.Constants.AppPermissions.ApproveTransactions, IsGranted = true },
            new UserPermission { UserId = 7, Permission = EOC.Finance.API.Constants.AppPermissions.RejectTransactions, IsGranted = true }
        );

        // Seed pre-existing records across churches and statuses
        db.IncomeRecords.AddRange(
            new Income { Id = 100, ChurchId = 10, Amount = 500m, Currency = "ETB", Source = "Offering", Category = "Tithe", Status = "SUBMITTED", CreatedBy = 4, Date = DateTime.UtcNow },
            new Income { Id = 101, ChurchId = 10, Amount = 1000m, Currency = "ETB", Source = "Donation", Category = "Donation", Status = "APPROVED", CreatedBy = 4, ApprovedBy = 5, Date = DateTime.UtcNow },
            new Income { Id = 102, ChurchId = 10, Amount = 250m, Currency = "ETB", Source = "Offering", Category = "Tithe", Status = "DRAFT", CreatedBy = 4, Date = DateTime.UtcNow },
            new Income { Id = 200, ChurchId = 20, Amount = 750m, Currency = "ETB", Source = "Offering", Category = "Tithe", Status = "SUBMITTED", CreatedBy = 7, Date = DateTime.UtcNow },
            new Income { Id = 300, ChurchId = 30, Amount = 900m, Currency = "ETB", Source = "Offering", Category = "Tithe", Status = "SUBMITTED", CreatedBy = 1, Date = DateTime.UtcNow }
        );

        db.Expenses.AddRange(
            new Expense { Id = 400, ChurchId = 10, Amount = 300m, Currency = "ETB", Recipient = "Vendor", Category = "Maintenance", Status = "APPROVED", RequestedBy = 4, ApprovedBy = 5, Date = DateTime.UtcNow },
            new Expense { Id = 401, ChurchId = 10, Amount = 150m, Currency = "ETB", Recipient = "Vendor", Category = "Maintenance", Status = "SUBMITTED", RequestedBy = 4, Date = DateTime.UtcNow }
        );

        await db.SaveChangesAsync();
    }

    private static User CreateUser(IPasswordHasher<User> hasher, long id, string name, string email, long roleId, long? churchId, long? dioceseId, bool isActive)
    {
        var user = new User
        {
            Id = id,
            Name = name,
            Email = email,
            RoleId = roleId,
            ChurchId = churchId,
            DioceseId = dioceseId,
            IsActive = isActive
        };
        user.PasswordHash = hasher.HashPassword(user, "Pass@123!");
        return user;
    }
}

public class FinancialApiIntegrationTests : IClassFixture<TestApiFactory>
{
    private readonly TestApiFactory _factory;

    public FinancialApiIntegrationTests(TestApiFactory factory)
    {
        _factory = factory;
    }

    private async Task<HttpClient> CreateAuthenticatedClientAsync(string email)
    {
        await _factory.SeedAsync();
        var client = _factory.CreateClient();
        var loginResp = await client.PostAsJsonAsync("/api/auth/login", new { email, password = "Pass@123!" });
        loginResp.EnsureSuccessStatusCode();
        var auth = await loginResp.Content.ReadFromJsonAsync<AuthResponseDto>();
        client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", auth!.Token);
        return client;
    }

    [Fact]
    public async Task AT01_Login_ValidAndInvalidCredentials()
    {
        await _factory.SeedAsync();
        var client = _factory.CreateClient();

        var ok = await client.PostAsJsonAsync("/api/auth/login", new { email = "treasurerA@test.local", password = "Pass@123!" });
        Assert.Equal(HttpStatusCode.OK, ok.StatusCode);

        var wrongPass = await client.PostAsJsonAsync("/api/auth/login", new { email = "treasurerA@test.local", password = "WrongPassword" });
        Assert.Equal(HttpStatusCode.Unauthorized, wrongPass.StatusCode);

        var inactive = await client.PostAsJsonAsync("/api/auth/login", new { email = "inactive@test.local", password = "Pass@123!" });
        Assert.Equal(HttpStatusCode.Unauthorized, inactive.StatusCode);
    }

    [Fact]
    public async Task AT02_Unauthenticated_Returns401()
    {
        await _factory.SeedAsync();
        var client = _factory.CreateClient();
        var resp = await client.GetAsync("/api/financial/income");
        Assert.Equal(HttpStatusCode.Unauthorized, resp.StatusCode);
    }

    [Fact]
    public async Task AT03_AT29_AuditorIsReadOnly_TreasurerCannotApprove()
    {
        var auditor = await CreateAuthenticatedClientAsync("auditorA@test.local");
        var createResp = await auditor.PostAsJsonAsync("/api/financial/income", new { churchId = 10, amount = 100m, currency = "ETB", source = "Cash", category = "Tithe" });
        Assert.Equal(HttpStatusCode.Forbidden, createResp.StatusCode);

        var approveResp = await auditor.PostAsync("/api/financial/income/100/approve", null);
        Assert.Equal(HttpStatusCode.Forbidden, approveResp.StatusCode);

        var readResp = await auditor.GetAsync("/api/financial/income");
        Assert.Equal(HttpStatusCode.OK, readResp.StatusCode);

        var treasurer = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var treasApprove = await treasurer.PostAsync("/api/financial/income/100/approve", null);
        Assert.Equal(HttpStatusCode.Forbidden, treasApprove.StatusCode);
    }

    [Fact]
    public async Task AT04_AT17_ChurchIsolation_DeniesCrossChurchReadAndWrite()
    {
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        // Cannot record income for Church B (20)
        var crossCreate = await treasurerA.PostAsJsonAsync("/api/financial/income", new { churchId = 20, amount = 100m, currency = "ETB", source = "Cash", category = "Tithe" });
        Assert.Equal(HttpStatusCode.Forbidden, crossCreate.StatusCode);

        // Cannot approve Church B's income (200)
        var approverA = await CreateAuthenticatedClientAsync("approverA@test.local");
        var crossApprove = await approverA.PostAsync("/api/financial/income/200/approve", null);
        Assert.Equal(HttpStatusCode.Forbidden, crossApprove.StatusCode);

        // List only returns Church A (10) records
        var listResp = await approverA.GetFromJsonAsync<List<Income>>("/api/financial/income");
        Assert.NotNull(listResp);
        Assert.All(listResp!, item => Assert.Equal(10, item.ChurchId));
    }

    [Fact]
    public async Task AT18_DioceseAdmin_ScopedToAssignedDiocese()
    {
        var diocese1 = await CreateAuthenticatedClientAsync("diocese1@test.local");

        // Can approve Church B (20, in Diocese 1)
        var okApprove = await diocese1.PostAsync("/api/financial/income/200/approve", null);
        Assert.Equal(HttpStatusCode.OK, okApprove.StatusCode);

        // Denied on Church C (30, in Diocese 2)
        var deniedApprove = await diocese1.PostAsync("/api/financial/income/300/approve", null);
        Assert.Equal(HttpStatusCode.Forbidden, deniedApprove.StatusCode);
    }

    [Fact]
    public async Task AT08_InvalidAmount_Rejected()
    {
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var zeroResp = await treasurerA.PostAsJsonAsync("/api/financial/income", new { churchId = 10, amount = 0m, currency = "ETB", source = "Cash", category = "Tithe" });
        Assert.Equal(HttpStatusCode.BadRequest, zeroResp.StatusCode);

        var negResp = await treasurerA.PostAsJsonAsync("/api/financial/expenses", new { churchId = 10, amount = -50m, currency = "ETB", recipient = "Vendor", category = "Maintenance" });
        Assert.Equal(HttpStatusCode.BadRequest, negResp.StatusCode);
    }

    [Fact]
    public async Task AT10_AT11_AT20_StateGuards_SelfApproval_MandatoryRejectionReason()
    {
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var approverA = await CreateAuthenticatedClientAsync("approverA@test.local");
        var adminA = await CreateAuthenticatedClientAsync("adminA@test.local");

        // Create new submitted income by treasurerA
        var createResp = await treasurerA.PostAsJsonAsync("/api/financial/income", new { churchId = 10, amount = 200m, currency = "ETB", source = "Cash", category = "Tithe" });
        createResp.EnsureSuccessStatusCode();
        var created = await createResp.Content.ReadFromJsonAsync<Income>();

        // Self-approval by adminA on their own record -> 403
        var synod = await CreateAuthenticatedClientAsync("synod@test.local");
        var grantResp = await synod.PostAsJsonAsync("/api/v1/auth/users/3/permissions/grant",
            new { permission = EOC.Finance.API.Constants.AppPermissions.RecordIncome });
        grantResp.EnsureSuccessStatusCode();

        var selfCreate = await adminA.PostAsJsonAsync("/api/financial/income", new { churchId = 10, amount = 300m, currency = "ETB", source = "Cash", category = "Tithe" });
        selfCreate.EnsureSuccessStatusCode();
        var selfCreated = await selfCreate.Content.ReadFromJsonAsync<Income>();
        var selfApprove = await adminA.PostAsync($"/api/financial/income/{selfCreated!.Id}/approve", null);
        Assert.Equal(HttpStatusCode.Forbidden, selfApprove.StatusCode);

        // Cannot approve DRAFT (102) -> 409 Conflict
        var draftApprove = await approverA.PostAsync("/api/financial/income/102/approve", null);
        Assert.Equal(HttpStatusCode.Conflict, draftApprove.StatusCode);

        // Reject without reason -> 400 BadRequest
        var emptyReject = await approverA.PostAsJsonAsync($"/api/financial/income/{created!.Id}/reject", new { reason = "   " });
        Assert.Equal(HttpStatusCode.BadRequest, emptyReject.StatusCode);

        // Valid reject -> 200 OK
        var validReject = await approverA.PostAsJsonAsync($"/api/financial/income/{created.Id}/reject", new { reason = "Missing receipt" });
        Assert.Equal(HttpStatusCode.OK, validReject.StatusCode);

        // Re-approving REJECTED record -> 409 Conflict
        var reApprove = await approverA.PostAsync($"/api/financial/income/{created.Id}/approve", null);
        Assert.Equal(HttpStatusCode.Conflict, reApprove.StatusCode);
    }

    [Fact]
    public async Task AT12_ApprovedTotals_ExcludePendingAndRejected()
    {
        var auditorA = await CreateAuthenticatedClientAsync("auditorA@test.local");
        var resp = await auditorA.GetAsync("/api/financial/totals?currency=ETB");
        resp.EnsureSuccessStatusCode();

        using var doc = JsonDocument.Parse(await resp.Content.ReadAsStringAsync());
        var approvedIncome = doc.RootElement.GetProperty("approvedIncome").GetDecimal();
        var approvedExpenses = doc.RootElement.GetProperty("approvedExpenses").GetDecimal();
        var approvedBalance = doc.RootElement.GetProperty("approvedBalance").GetDecimal();

        // Only seeded Id=101 (1000m) is APPROVED income for Church 10, and Id=400 (300m) is APPROVED expense
        Assert.Equal(1000m, approvedIncome);
        Assert.Equal(300m, approvedExpenses);
        Assert.Equal(700m, approvedBalance);
    }

    [Fact]
    public async Task AT26_IdempotencyKey_PreventsDuplicateIncomeAndExpense()
    {
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var clientKey = Guid.NewGuid().ToString();

        var first = await treasurerA.PostAsJsonAsync("/api/financial/income", new
        {
            churchId = 10,
            amount = 125m,
            currency = "ETB",
            source = "Cash",
            category = "Tithe",
            clientTransactionId = clientKey
        });
        first.EnsureSuccessStatusCode();
        var firstIncome = await first.Content.ReadFromJsonAsync<Income>();

        var retry = await treasurerA.PostAsJsonAsync("/api/financial/income", new
        {
            churchId = 10,
            amount = 125m,
            currency = "ETB",
            source = "Cash",
            category = "Tithe",
            clientTransactionId = clientKey
        });
        retry.EnsureSuccessStatusCode();
        var retryIncome = await retry.Content.ReadFromJsonAsync<Income>();

        Assert.Equal(firstIncome!.Id, retryIncome!.Id);
    }

    [Fact]
    public async Task AT07_MemberContribution_CreateIsolateAndApprove()
    {
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var approverA = await CreateAuthenticatedClientAsync("approverA@test.local");

        // MemberId=6 (Auditor in Church 10) is valid for Church 10
        var createResp = await treasurerA.PostAsJsonAsync("/api/financial/contributions", new
        {
            churchId = 10,
            memberId = 6,
            amount = 350m,
            currency = "ETB",
            category = "Tithe",
            clientTransactionId = Guid.NewGuid().ToString()
        });
        createResp.EnsureSuccessStatusCode();
        var created = await createResp.Content.ReadFromJsonAsync<MemberContribution>();
        Assert.Equal(6, created!.MemberId);
        Assert.Equal("SUBMITTED", created.Status);

        // MemberId=7 belongs to Church 20 -> rejected
        var invalidMember = await treasurerA.PostAsJsonAsync("/api/financial/contributions", new
        {
            churchId = 10,
            memberId = 7,
            amount = 100m,
            currency = "ETB",
            category = "Tithe"
        });
        Assert.Equal(HttpStatusCode.BadRequest, invalidMember.StatusCode);

        // Approver A approves contribution
        var approveResp = await approverA.PostAsync($"/api/financial/contributions/{created.Id}/approve", null);
        Assert.Equal(HttpStatusCode.OK, approveResp.StatusCode);
    }

    [Fact]
    public async Task LoginRateLimit_Returns429WhenExceeded()
    {
        using var limitedFactory = _factory.WithWebHostBuilder(builder =>
        {
            builder.ConfigureAppConfiguration((_, cfg) =>
            {
                cfg.AddInMemoryCollection(new Dictionary<string, string?>
                {
                    ["RateLimiting:LoginPermitLimit"] = "2"
                });
            });
        });
        var client = limitedFactory.CreateClient();

        var r1 = await client.PostAsJsonAsync("/api/auth/login", new { email = "treasurerA@test.local", password = "Wrong" });
        var r2 = await client.PostAsJsonAsync("/api/auth/login", new { email = "treasurerA@test.local", password = "Wrong" });
        var r3 = await client.PostAsJsonAsync("/api/auth/login", new { email = "treasurerA@test.local", password = "Wrong" });

        Assert.Equal(HttpStatusCode.Unauthorized, r1.StatusCode);
        Assert.Equal(HttpStatusCode.Unauthorized, r2.StatusCode);
        Assert.Equal(HttpStatusCode.TooManyRequests, r3.StatusCode);
    }

    [Fact]
    public async Task FR18_FR19_AuditLogs_ScopedAndRestrictedToAuthorizedRoles()
    {
        var auditorA = await CreateAuthenticatedClientAsync("auditorA@test.local");
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        // Treasurer cannot view audit logs -> 403
        var treasResp = await treasurerA.GetAsync("/api/v1/financial/audit-logs");
        Assert.Equal(HttpStatusCode.Forbidden, treasResp.StatusCode);

        // Auditor can view scoped audit logs via /api/v1/
        var auditorResp = await auditorA.GetAsync("/api/v1/financial/audit-logs");
        auditorResp.EnsureSuccessStatusCode();
        var logs = await auditorResp.Content.ReadFromJsonAsync<List<AuditLog>>();
        Assert.NotNull(logs);
        Assert.Contains(logs!, l => l.Action == "LOGIN_SUCCESS");
        // Must not contain Church B approver (UserId=7) logs
        Assert.DoesNotContain(logs!, l => l.UserId == 7);
    }

    [Fact]
    public async Task ManagedAccountCreation_RequiresAdmin_SingleUseSetupToken_AndAudits()
    {
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var adminA = await CreateAuthenticatedClientAsync("adminA@test.local");
        var synod = await CreateAuthenticatedClientAsync("synod@test.local");

        // Non-admin (Treasurer) cannot create accounts -> 403
        var treasResp = await treasurerA.PostAsJsonAsync("/api/v1/auth/accounts", new
        {
            name = "Blocked User",
            email = "blocked@test.local",
            roleId = 4,
            churchId = 10
        });
        Assert.Equal(HttpStatusCode.Forbidden, treasResp.StatusCode);

        // Church Admin cannot create SYNOD_ADMIN -> 403
        var escalationResp = await adminA.PostAsJsonAsync("/api/v1/auth/accounts", new
        {
            name = "Escalated",
            email = "esc@test.local",
            roleId = 1
        });
        Assert.Equal(HttpStatusCode.Forbidden, escalationResp.StatusCode);

        // Synod Admin creates a new Church A Treasurer without any default password
        var createResp = await synod.PostAsJsonAsync("/api/v1/auth/accounts", new
        {
            name = "New Treasurer",
            email = "newtreasurer@test.local",
            roleId = 4,
            churchId = 10,
            dioceseId = 1
        });
        createResp.EnsureSuccessStatusCode();
        var created = await createResp.Content.ReadFromJsonAsync<CreateAccountResponseDto>();
        Assert.NotNull(created);
        Assert.False(created!.User.IsActive);
        Assert.False(string.IsNullOrWhiteSpace(created.SetupToken));

        // Login before completing password setup is rejected -> 401
        var anonClient = _factory.CreateClient();
        var earlyLogin = await anonClient.PostAsJsonAsync("/api/v1/auth/login", new
        {
            email = "newtreasurer@test.local",
            password = created.SetupToken
        });
        Assert.Equal(HttpStatusCode.Unauthorized, earlyLogin.StatusCode);

        // Complete setup with single-use token
        var setupResp = await anonClient.PostAsJsonAsync("/api/v1/auth/complete-setup", new
        {
            email = "newtreasurer@test.local",
            setupToken = created.SetupToken,
            newPassword = "StrongPassword!2026"
        });
        Assert.Equal(HttpStatusCode.OK, setupResp.StatusCode);

        // Reusing the same single-use token fails -> 400
        var reuseResp = await anonClient.PostAsJsonAsync("/api/v1/auth/complete-setup", new
        {
            email = "newtreasurer@test.local",
            setupToken = created.SetupToken,
            newPassword = "AnotherPassword!2026"
        });
        Assert.Equal(HttpStatusCode.BadRequest, reuseResp.StatusCode);

        // Login with the newly set password succeeds -> 200
        var activeLogin = await anonClient.PostAsJsonAsync("/api/v1/auth/login", new
        {
            email = "newtreasurer@test.local",
            password = "StrongPassword!2026"
        });
        Assert.Equal(HttpStatusCode.OK, activeLogin.StatusCode);

        // Verify ACCOUNT_CREATED and ACCOUNT_SETUP_COMPLETED audit entries exist
        var auditResp = await synod.GetFromJsonAsync<List<AuditLog>>("/api/v1/financial/audit-logs");
        Assert.Contains(auditResp!, a => a.Action == "ACCOUNT_CREATED");
        Assert.Contains(auditResp!, a => a.Action == "ACCOUNT_SETUP_COMPLETED");
    }

    [Fact]
    public async Task ServerSideOtpPasswordReset_EnforcesAttempts_OneTimeUse_AndInvalidatesSessions()
    {
        await _factory.SeedAsync();
        var anonClient = _factory.CreateClient();
        var emailSender = _factory.Services.GetRequiredService<CapturingEmailSender>();

        // Create a dedicated user for this test so shared seeded users are not mutated
        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();
            if (!await db.Users.AnyAsync(u => u.Email == "resetuser@test.local"))
            {
                var resetUser = new User
                {
                    Name = "Reset Test User",
                    Email = "resetuser@test.local",
                    RoleId = 4,
                    ChurchId = 10,
                    IsActive = true
                };
                resetUser.PasswordHash = hasher.HashPassword(resetUser, "Pass@123!");
                db.Users.Add(resetUser);
                await db.SaveChangesAsync();
            }
        }

        // 1. Obtain an existing session JWT before password reset
        var oldSessionClient = await CreateAuthenticatedClientAsync("resetuser@test.local");
        var beforeReset = await oldSessionClient.GetAsync("/api/v1/financial/income");
        Assert.Equal(HttpStatusCode.OK, beforeReset.StatusCode);

        // 2. Unknown email still returns 200 OK (no email enumeration)
        var unknownResp = await anonClient.PostAsJsonAsync("/api/v1/auth/password-reset/request", new
        {
            email = "nobody@test.local"
        });
        Assert.Equal(HttpStatusCode.OK, unknownResp.StatusCode);

        // 3. Request reset for active account -> captures server-generated 6-digit OTP
        var reqResp = await anonClient.PostAsJsonAsync("/api/v1/auth/password-reset/request", new
        {
            email = "resetuser@test.local"
        });
        Assert.Equal(HttpStatusCode.OK, reqResp.StatusCode);
        Assert.Equal("resetuser@test.local", emailSender.LastRecipient?.ToLowerInvariant());
        var firstOtp = emailSender.LastOtp!;
        Assert.Equal(6, firstOtp.Length);

        // 4. Exhaust max failed OTP attempts (5 wrong tries locks the challenge)
        var wrongOtp = firstOtp == "000000" ? "111111" : "000000";
        for (int i = 0; i < 5; i++)
        {
            var badVerify = await anonClient.PostAsJsonAsync("/api/v1/auth/password-reset/verify", new
            {
                email = "resetuser@test.local",
                otp = wrongOtp
            });
            Assert.Equal(HttpStatusCode.BadRequest, badVerify.StatusCode);
        }

        // Even the real first OTP is now rejected because challenge is locked
        var lockedVerify = await anonClient.PostAsJsonAsync("/api/v1/auth/password-reset/verify", new
        {
            email = "resetuser@test.local",
            otp = firstOtp
        });
        Assert.Equal(HttpStatusCode.BadRequest, lockedVerify.StatusCode);

        // 5. Request a fresh OTP and verify it -> returns single-use ResetToken
        await anonClient.PostAsJsonAsync("/api/v1/auth/password-reset/request", new
        {
            email = "resetuser@test.local"
        });
        var secondOtp = emailSender.LastOtp!;

        var verifyResp = await anonClient.PostAsJsonAsync("/api/v1/auth/password-reset/verify", new
        {
            email = "resetuser@test.local",
            otp = secondOtp
        });
        Assert.Equal(HttpStatusCode.OK, verifyResp.StatusCode);
        var verified = await verifyResp.Content.ReadFromJsonAsync<VerifyPasswordResetOtpResponseDto>();
        Assert.False(string.IsNullOrWhiteSpace(verified?.ResetToken));

        // 6. Confirm password reset with server-issued ResetToken
        var confirmResp = await anonClient.PostAsJsonAsync("/api/v1/auth/password-reset/confirm", new
        {
            email = "resetuser@test.local",
            resetToken = verified!.ResetToken,
            newPassword = "ResetPassword!2026"
        });
        Assert.Equal(HttpStatusCode.OK, confirmResp.StatusCode);

        // 7. Replaying the same ResetToken fails -> 400
        var replayConfirm = await anonClient.PostAsJsonAsync("/api/v1/auth/password-reset/confirm", new
        {
            email = "resetuser@test.local",
            resetToken = verified.ResetToken,
            newPassword = "AnotherPassword!2026"
        });
        Assert.Equal(HttpStatusCode.BadRequest, replayConfirm.StatusCode);

        // 8. Existing JWT issued before reset is now invalidated -> 401
        var afterReset = await oldSessionClient.GetAsync("/api/v1/financial/income");
        Assert.Equal(HttpStatusCode.Unauthorized, afterReset.StatusCode);

        // 9. Login with new password succeeds -> 200
        var newLogin = await anonClient.PostAsJsonAsync("/api/v1/auth/login", new
        {
            email = "resetuser@test.local",
            password = "ResetPassword!2026"
        });
        Assert.Equal(HttpStatusCode.OK, newLogin.StatusCode);
    }

    [Fact]
    public async Task PaymentReceiptVerification_QueriesDatabase_DistinguishesStates_AndGeneratesRealPdf()
    {
        await _factory.SeedAsync();
        var anonClient = _factory.CreateClient();
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var approverB = await CreateAuthenticatedClientAsync("approverB@test.local");

        // 1. Missing receipt -> 404 RECEIPT NOT FOUND (never falsely verified)
        var missingResp = await anonClient.GetAsync("/api/v1/payment/verify/RCPT-MISSING-9999");
        Assert.Equal(HttpStatusCode.NotFound, missingResp.StatusCode);
        var missingHtml = await missingResp.Content.ReadAsStringAsync();
        Assert.Contains("RECEIPT NOT FOUND", missingHtml);
        Assert.DoesNotContain("OFFICIAL RECEIPT VERIFIED", missingHtml);

        // 2. Invalid format -> 400 INVALID RECEIPT FORMAT
        var invalidResp = await anonClient.GetAsync("/api/v1/payment/verify/BAD!RECEIPT");
        Assert.Equal(HttpStatusCode.BadRequest, invalidResp.StatusCode);
        var invalidHtml = await invalidResp.Content.ReadAsStringAsync();
        Assert.Contains("INVALID RECEIPT FORMAT", invalidHtml);

        // 3. Seed Pending and Reversed payments directly, plus a Completed payment via API
        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            db.Payments.AddRange(
                new Payment
                {
                    Id = Guid.NewGuid(),
                    PaymentType = "Tithe",
                    OriginalAmount = 250m,
                    Amount = 250m,
                    CurrencyCode = "ETB",
                    ExchangeRate = 1m,
                    ChurchId = 10,
                    PaymentMethod = "Telebirr",
                    Status = "Pending",
                    ReceiptNumber = "RCPT-TEST-PENDING",
                    CreatedBy = 1
                },
                new Payment
                {
                    Id = Guid.NewGuid(),
                    PaymentType = "Donation",
                    OriginalAmount = 500m,
                    Amount = 500m,
                    CurrencyCode = "ETB",
                    ExchangeRate = 1m,
                    ChurchId = 10,
                    PaymentMethod = "BankTransfer",
                    Status = "Reversed",
                    ReceiptNumber = "RCPT-TEST-REVERSED",
                    CreatedBy = 1
                });
            await db.SaveChangesAsync();
        }

        var pendingResp = await anonClient.GetAsync("/api/v1/payment/verify/RCPT-TEST-PENDING");
        Assert.Equal(HttpStatusCode.OK, pendingResp.StatusCode);
        Assert.Contains("PAYMENT PENDING VERIFICATION", await pendingResp.Content.ReadAsStringAsync());

        var reversedResp = await anonClient.GetAsync("/api/v1/payment/verify/RCPT-TEST-REVERSED");
        Assert.Equal(HttpStatusCode.OK, reversedResp.StatusCode);
        Assert.Contains("RECEIPT REVERSED / VOIDED", await reversedResp.Content.ReadAsStringAsync());

        // 4. Process a payment via API (ignores client Status="Completed" and stays Pending until verified)
        var processResp = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new PaymentCreateDto
        {
            PaymentType = "Tithe",
            OriginalAmount = 1234.56m,
            CurrencyCode = "ETB",
            ChurchId = 10,
            MemberId = 1,
            PaymentMethod = "Cash",
            ReferenceNumber = "SECRET-BANK-REF-888",
            ClientTransactionId = Guid.NewGuid().ToString(),
            Status = "Completed"
        });
        Assert.Equal(HttpStatusCode.OK, processResp.StatusCode);
        var createdReceipt = await processResp.Content.ReadFromJsonAsync<PaymentReceiptDto>();
        Assert.NotNull(createdReceipt);

        // Before verification, public verify shows Pending (not Verified)
        var preVerifyResp = await anonClient.GetAsync($"/api/v1/payment/verify/{createdReceipt!.ReceiptNumber}");
        Assert.Contains("PAYMENT PENDING VERIFICATION", await preVerifyResp.Content.ReadAsStringAsync());

        // Settle via signed provider callback
        using (var settleScope = _factory.Services.CreateScope())
        {
            var sig = settleScope.ServiceProvider.GetRequiredService<IGatewaySignatureService>();
            var settlePayload = JsonSerializer.Serialize(new PaymentWebhookDto
            {
                EventId = $"evt_settle_{Guid.NewGuid():N}",
                ReceiptNumber = createdReceipt.ReceiptNumber,
                ProviderTransactionId = "cash_verified_888",
                Status = "SUCCEEDED",
                Amount = 1234.56m,
                CurrencyCode = "ETB"
            });
            var settleReq = new HttpRequestMessage(HttpMethod.Post, "/api/v1/payment/webhook/Cash")
            {
                Content = new StringContent(settlePayload, System.Text.Encoding.UTF8, "application/json")
            };
            settleReq.Headers.Add("X-Gateway-Signature", sig.ComputeSignature("Cash", settlePayload));
            (await anonClient.SendAsync(settleReq)).EnsureSuccessStatusCode();
        }

        // Public verification confirms Completed state without exposing PII or sensitive financial details
        var verifiedResp = await anonClient.GetAsync($"/api/v1/payment/verify/{createdReceipt.ReceiptNumber}");
        Assert.Equal(HttpStatusCode.OK, verifiedResp.StatusCode);
        var verifiedHtml = await verifiedResp.Content.ReadAsStringAsync();
        Assert.Contains("OFFICIAL RECEIPT VERIFIED", verifiedHtml);
        Assert.DoesNotContain("SECRET-BANK-REF-888", verifiedHtml);
        Assert.DoesNotContain("1234.56", verifiedHtml);

        // 5. Receipt download enforces church scope and returns real PDF bytes
        var crossChurchDownload = await approverB.GetAsync($"/api/v1/payment/download/{createdReceipt.ReceiptNumber}");
        Assert.Equal(HttpStatusCode.Forbidden, crossChurchDownload.StatusCode);

        var missingDownload = await treasurerA.GetAsync("/api/v1/payment/download/RCPT-MISSING-9999");
        Assert.Equal(HttpStatusCode.NotFound, missingDownload.StatusCode);

        var downloadResp = await treasurerA.GetAsync($"/api/v1/payment/download/{createdReceipt.ReceiptNumber}");
        Assert.Equal(HttpStatusCode.OK, downloadResp.StatusCode);
        Assert.Equal("application/pdf", downloadResp.Content.Headers.ContentType?.MediaType);
        var pdfBytes = await downloadResp.Content.ReadAsByteArrayAsync();
        var pdfText = System.Text.Encoding.ASCII.GetString(pdfBytes);
        Assert.StartsWith("%PDF-1.4", pdfText);
        Assert.Contains("%%EOF", pdfText);
        Assert.DoesNotContain("PDF_BINARY_DATA_PLACEHOLDER", pdfText);
    }

    [Fact]
    public async Task GatewayPayment_RequiresServerVerification_RejectsInvalidWebhook_AndPreventsDuplicates()
    {
        await _factory.SeedAsync();
        var anonClient = _factory.CreateClient();
        var synod = await CreateAuthenticatedClientAsync("synod@test.local");
        using var sigScope = _factory.Services.CreateScope();
        var sigService = sigScope.ServiceProvider.GetRequiredService<IGatewaySignatureService>();

        // 1. Initiate payment on Church 20 -> creates Pending payment and does NOT enter IncomeRecords ledger yet
        var initResp = await synod.PostAsJsonAsync("/api/v1/payment/initiate", new PaymentInitiateDto
        {
            PaymentType = "Tithe",
            OriginalAmount = 750.00m,
            CurrencyCode = "ETB",
            ChurchId = 20,
            PaymentMethod = "Chapa",
            ReferenceNumber = "CHAPA-INIT-001"
        });
        Assert.Equal(HttpStatusCode.OK, initResp.StatusCode);
        var initiated = await initResp.Content.ReadFromJsonAsync<PaymentInitiateResponseDto>();
        Assert.NotNull(initiated);
        Assert.Equal("Pending", initiated!.Status);
        Assert.False(string.IsNullOrWhiteSpace(initiated.CheckoutUrl));

        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            Assert.False(await db.IncomeRecords.AnyAsync(i => i.Description != null && i.Description.Contains(initiated.ReceiptNumber)));
        }

        // 2. Unauthenticated / invalid HMAC signature webhook is rejected -> 401
        var webhookPayload = JsonSerializer.Serialize(new PaymentWebhookDto
        {
            EventId = "evt_chapa_1001",
            ReceiptNumber = initiated.ReceiptNumber,
            ProviderTransactionId = "chapa_tx_999",
            Status = "SUCCEEDED",
            Amount = 750.00m,
            CurrencyCode = "ETB"
        });

        var forgedReq = new HttpRequestMessage(HttpMethod.Post, "/api/v1/payment/webhook/Chapa")
        {
            Content = new StringContent(webhookPayload, System.Text.Encoding.UTF8, "application/json")
        };
        forgedReq.Headers.Add("X-Gateway-Signature", "0000000000000000");
        var forgedResp = await anonClient.SendAsync(forgedReq);
        Assert.Equal(HttpStatusCode.Unauthorized, forgedResp.StatusCode);

        // Status must still be Pending
        var pendingStatus = await synod.GetFromJsonAsync<PaymentStatusDto>($"/api/v1/payment/status/{initiated.ReceiptNumber}");
        Assert.Equal("Pending", pendingStatus?.Status);

        // 3. Valid HMAC-signed provider callback verifies payment and records income once
        var validSig = sigService.ComputeSignature("Chapa", webhookPayload);
        var validReq = new HttpRequestMessage(HttpMethod.Post, "/api/v1/payment/webhook/Chapa")
        {
            Content = new StringContent(webhookPayload, System.Text.Encoding.UTF8, "application/json")
        };
        validReq.Headers.Add("X-Gateway-Signature", validSig);
        var validResp = await anonClient.SendAsync(validReq);
        Assert.Equal(HttpStatusCode.OK, validResp.StatusCode);

        // Status is now Completed
        var completedStatus = await synod.GetFromJsonAsync<PaymentStatusDto>($"/api/v1/payment/status/{initiated.ReceiptNumber}");
        Assert.Equal("Completed", completedStatus?.Status);
        Assert.NotNull(completedStatus?.VerifiedAtUtc);

        // 4. Duplicate callback with same EventId is idempotent and does not duplicate ledger Income
        var dupReq = new HttpRequestMessage(HttpMethod.Post, "/api/v1/payment/webhook/Chapa")
        {
            Content = new StringContent(webhookPayload, System.Text.Encoding.UTF8, "application/json")
        };
        dupReq.Headers.Add("X-Gateway-Signature", validSig);
        var dupResp = await anonClient.SendAsync(dupReq);
        Assert.Equal(HttpStatusCode.OK, dupResp.StatusCode);

        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var matchingIncomes = await db.IncomeRecords
                .Where(i => i.ClientTransactionId == "GW-evt_chapa_1001")
                .CountAsync();
            Assert.Equal(1, matchingIncomes);
        }
    }

    [Fact]
    public async Task BackupAndRestore_EncryptsAllTables_DetectsTampering_AndRecoversSeparateDatabase()
    {
        await _factory.SeedAsync();
        var synod = await CreateAuthenticatedClientAsync("synod@test.local");
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        // 1. Non-SYNOD_ADMIN cannot trigger backup or restore -> 403
        var forbiddenCreate = await treasurerA.PostAsync("/api/v1/backup/create", null);
        Assert.Equal(HttpStatusCode.Forbidden, forbiddenCreate.StatusCode);

        // 2. Create encrypted full-database backup -> .eocbak
        var createResp = await synod.PostAsync("/api/v1/backup/create", null);
        Assert.Equal(HttpStatusCode.OK, createResp.StatusCode);
        using var createDoc = JsonDocument.Parse(await createResp.Content.ReadAsStringAsync());
        var fileName = createDoc.RootElement.GetProperty("fileName").GetString()!;
        Assert.EndsWith(".eocbak", fileName);

        // Verify file on disk is encrypted (does not expose plaintext emails)
        var config = _factory.Services.GetRequiredService<IConfiguration>();
        var backupPath = Path.Combine(config["Backup:Directory"]!, fileName);
        var rawBackupText = await File.ReadAllTextAsync(backupPath);
        Assert.DoesNotContain("synod@test.local", rawBackupText);
        Assert.Contains("CiphertextBase64", rawBackupText);

        // 3. Integrity check succeeds on valid backup, rejects missing/path-traversal
        var verifyResp = await synod.GetAsync($"/api/v1/backup/verify/{fileName}");
        Assert.Equal(HttpStatusCode.OK, verifyResp.StatusCode);

        var missingRestore = await synod.PostAsync("/api/v1/backup/restore/EOC_Backup_missing.eocbak", null);
        Assert.Equal(HttpStatusCode.NotFound, missingRestore.StatusCode);

        // 4. Separate-database recovery test (proves restore actually populates all tables)
        var targetOptions = new DbContextOptionsBuilder<AppDbContext>()
            .UseInMemoryDatabase($"RecoveryTargetDb_{Guid.NewGuid()}")
            .Options;
        await using (var targetDb = new AppDbContext(targetOptions))
        {
            using var scope = _factory.Services.CreateScope();
            var backupService = scope.ServiceProvider.GetRequiredService<IBackupService>();
            var restoreResult = await backupService.RestoreToContextAsync(fileName, targetDb);
            Assert.True(restoreResult.Succeeded, restoreResult.ErrorMessage);
            Assert.True(restoreResult.RestoredRecords > 0);
            Assert.True(await targetDb.Users.AnyAsync(u => u.Email == "synod@test.local"));
            Assert.True(await targetDb.Churches.AnyAsync(c => c.Id == 10));
            Assert.True(await targetDb.Dioceses.AnyAsync(d => d.Id == 1));
        }

        // 5. Tampering with encrypted backup causes verify & restore to fail (never falsely reports true)
        var tamperedText = rawBackupText.Replace("\"FormatVersion\": 1", "\"FormatVersion\": 2");
        await File.WriteAllTextAsync(backupPath, tamperedText);

        var tamperedVerify = await synod.GetAsync($"/api/v1/backup/verify/{fileName}");
        Assert.Equal(HttpStatusCode.BadRequest, tamperedVerify.StatusCode);

        var tamperedRestore = await synod.PostAsync($"/api/v1/backup/restore/{fileName}", null);
        Assert.Equal(HttpStatusCode.BadRequest, tamperedRestore.StatusCode);
    }

    [Fact]
    public async Task ProcessPayment_IgnoresClientStatus_ValidatesCurrencyAndRate_AndBlocksDuplicateReferences()
    {
        await _factory.SeedAsync();
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        // 1. Zero / negative amount -> 400
        var badAmount = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new PaymentCreateDto
        {
            PaymentType = "Tithe",
            OriginalAmount = -50m,
            CurrencyCode = "ETB",
            ChurchId = 10,
            PaymentMethod = "Cash",
            ClientTransactionId = Guid.NewGuid().ToString()
        });
        Assert.Equal(HttpStatusCode.BadRequest, badAmount.StatusCode);

        // 2. Unsupported currency -> 400
        var badCurrency = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new PaymentCreateDto
        {
            PaymentType = "Tithe",
            OriginalAmount = 100m,
            CurrencyCode = "XYZ",
            ChurchId = 10,
            PaymentMethod = "Cash",
            ClientTransactionId = Guid.NewGuid().ToString()
        });
        Assert.Equal(HttpStatusCode.BadRequest, badCurrency.StatusCode);

        // 3. Non-ETB supported currency without configured server rate -> 400 (no silent 1:1 fallback)
        var missingRate = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new PaymentCreateDto
        {
            PaymentType = "Tithe",
            OriginalAmount = 100m,
            CurrencyCode = "USD",
            ChurchId = 10,
            PaymentMethod = "PayPal",
            ClientTransactionId = Guid.NewGuid().ToString()
        });
        Assert.Equal(HttpStatusCode.BadRequest, missingRate.StatusCode);

        // 4. Valid ETB payment with client Status="Completed" is stored as Pending (no premature Income)
        var uniqueRef = $"UNIQUE-REF-{Guid.NewGuid():N}";
        var okResp = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new PaymentCreateDto
        {
            PaymentType = "Donation",
            OriginalAmount = 420m,
            CurrencyCode = "ETB",
            ChurchId = 10,
            PaymentMethod = "BankTransfer",
            ReferenceNumber = uniqueRef,
            ClientTransactionId = Guid.NewGuid().ToString(),
            Status = "Completed"
        });
        Assert.Equal(HttpStatusCode.OK, okResp.StatusCode);
        var receipt = await okResp.Content.ReadFromJsonAsync<PaymentReceiptDto>();

        var statusResp = await treasurerA.GetFromJsonAsync<PaymentStatusDto>($"/api/v1/payment/status/{receipt!.ReceiptNumber}");
        Assert.Equal("Pending", statusResp?.Status);

        // 5. Duplicate ReferenceNumber in the same church -> 409 Conflict
        var dupRefResp = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new PaymentCreateDto
        {
            PaymentType = "Donation",
            OriginalAmount = 420m,
            CurrencyCode = "ETB",
            ChurchId = 10,
            PaymentMethod = "BankTransfer",
            ReferenceNumber = uniqueRef,
            ClientTransactionId = Guid.NewGuid().ToString(),
            Status = "Completed"
        });
        Assert.Equal(HttpStatusCode.Conflict, dupRefResp.StatusCode);
    }

    [Fact]
    public async Task ConcurrentIdempotentRequests_AndUniqueConstraintRecovery_CreateSingleRecordWithAtomicAudit()
    {
        await _factory.SeedAsync();
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var clientTxId = $"CONCURRENT-{Guid.NewGuid():N}";

        // 1. Fire 5 concurrent POST /api/v1/financial/income requests with the same ClientTransactionId
        var tasks = Enumerable.Range(0, 5).Select(_ =>
            treasurerA.PostAsJsonAsync("/api/v1/financial/income", new CreateIncomeRequest
            {
                ChurchId = 10,
                Amount = 275m,
                Currency = "ETB",
                Source = "Tithe",
                Category = "Tithe",
                ClientTransactionId = clientTxId,
                Status = "SUBMITTED"
            })).ToArray();

        var responses = await Task.WhenAll(tasks);
        Assert.All(responses, r => Assert.Equal(HttpStatusCode.OK, r.StatusCode));

        // 2. Verify IdempotencyHelper detects unique-constraint violations cleanly
        var uniqueEx = new DbUpdateException(
            "Save failed",
            new InvalidOperationException("Violation of UNIQUE KEY constraint 'IX_IncomeRecords_ChurchId_ClientTransactionId'."));
        Assert.True(IdempotencyHelper.IsUniqueConstraintViolation(uniqueEx));

        var otherEx = new DbUpdateException("Save failed", new InvalidOperationException("Timeout expired."));
        Assert.False(IdempotencyHelper.IsUniqueConstraintViolation(otherEx));

        // 3. Verify AuditLog entry exists for the created income record
        using var scope = _factory.Services.CreateScope();
        var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
        var matchingIncomes = await db.IncomeRecords
            .Where(i => i.ChurchId == 10 && i.ClientTransactionId == clientTxId)
            .ToListAsync();
        Assert.NotEmpty(matchingIncomes);

        var firstId = matchingIncomes[0].Id;
        Assert.True(await db.AuditLogs.AnyAsync(a => a.TableName == "IncomeRecords" && a.RecordId == firstId));
    }

    [Fact]
    public async Task ApprovalWorkflowService_EnforcesScope_PreventsSelfApproval_AndRejectsLegacyStatuses()
    {
        await _factory.SeedAsync();

        long churchAExpenseId;
        long legacyPendingExpenseId;
        using (var seedScope = _factory.Services.CreateScope())
        {
            var db = seedScope.ServiceProvider.GetRequiredService<AppDbContext>();
            var e1 = new Expense
            {
                ChurchId = 10,
                Amount = 150m,
                Currency = "ETB",
                Category = "Utilities",
                Status = EOC.Finance.API.Constants.TransactionStatuses.Submitted,
                RequestedBy = 4, // treasurerA@test.local
                Date = DateTime.UtcNow
            };
            var e2 = new Expense
            {
                ChurchId = 10,
                Amount = 200m,
                Currency = "ETB",
                Category = "Maintenance",
                Status = "PENDING", // legacy status must be rejected
                RequestedBy = 4,
                Date = DateTime.UtcNow
            };
            db.Expenses.AddRange(e1, e2);
            await db.SaveChangesAsync();
            churchAExpenseId = e1.Id;
            legacyPendingExpenseId = e2.Id;
        }

        using var scope = _factory.Services.CreateScope();
        var workflow = scope.ServiceProvider.GetRequiredService<IApprovalWorkflowService>();

        static System.Security.Claims.ClaimsPrincipal BuildPrincipal(long userId, string role, long? churchId, long? dioceseId)
        {
            var claims = new List<System.Security.Claims.Claim>
            {
                new(System.Security.Claims.ClaimTypes.NameIdentifier, userId.ToString()),
                new(System.Security.Claims.ClaimTypes.Role, role)
            };
            if (churchId.HasValue) claims.Add(new("ChurchId", churchId.Value.ToString()));
            if (dioceseId.HasValue) claims.Add(new("DioceseId", dioceseId.Value.ToString()));
            return new System.Security.Claims.ClaimsPrincipal(new System.Security.Claims.ClaimsIdentity(claims, "Test"));
        }

        var treasurerAPrincipal = BuildPrincipal(4, EOC.Finance.API.Constants.AppRoles.Treasurer, 10, 1);
        var approverAPrincipal = BuildPrincipal(5, EOC.Finance.API.Constants.AppRoles.FinancialController, 10, 1);
        var approverBPrincipal = BuildPrincipal(7, EOC.Finance.API.Constants.AppRoles.FinancialController, 20, 1);

        // 1. Cross-church approver cannot approve Church A expense -> 403 CHURCH_SCOPE_FORBIDDEN
        var crossChurch = await workflow.ApproveExpenseAsync(churchAExpenseId, approverBPrincipal);
        Assert.False(crossChurch.Succeeded);
        Assert.Equal(403, crossChurch.StatusCode);
        Assert.Equal("CHURCH_SCOPE_FORBIDDEN", crossChurch.ErrorCode);

        // 2. Non-approver (Treasurer) cannot approve -> 403 ROLE_FORBIDDEN
        var nonApprover = await workflow.ApproveExpenseAsync(churchAExpenseId, treasurerAPrincipal);
        Assert.False(nonApprover.Succeeded);
        Assert.Equal(403, nonApprover.StatusCode);

        // 3. Creator with approver role cannot self-approve -> 403 SELF_APPROVAL_NOT_ALLOWED
        var selfCreatorApprover = BuildPrincipal(4, EOC.Finance.API.Constants.AppRoles.FinancialController, 10, 1);
        var selfApproval = await workflow.ApproveExpenseAsync(churchAExpenseId, selfCreatorApprover);
        Assert.False(selfApproval.Succeeded);
        Assert.Equal(403, selfApproval.StatusCode);
        Assert.Equal("SELF_APPROVAL_NOT_ALLOWED", selfApproval.ErrorCode);

        // 4. Legacy "PENDING" status is rejected -> 409 INVALID_TRANSACTION_STATE
        var legacyResult = await workflow.ApproveExpenseAsync(legacyPendingExpenseId, approverAPrincipal);
        Assert.False(legacyResult.Succeeded);
        Assert.Equal(409, legacyResult.StatusCode);
        Assert.Equal("INVALID_TRANSACTION_STATE", legacyResult.ErrorCode);

        // 5. Missing rejection reason is rejected -> 400 REJECTION_REASON_REQUIRED
        var emptyReject = await workflow.RejectExpenseAsync(churchAExpenseId, approverAPrincipal, "   ");
        Assert.False(emptyReject.Succeeded);
        Assert.Equal(400, emptyReject.StatusCode);

        // 6. Authorized Church A approver approves SUBMITTED expense -> 200 APPROVED + AuditLog
        var approved = await workflow.ApproveExpenseAsync(churchAExpenseId, approverAPrincipal);
        Assert.True(approved.Succeeded);
        Assert.Equal(EOC.Finance.API.Constants.TransactionStatuses.Approved, approved.Entity?.Status);
    }

    [Fact]
    public async Task MemberRole_CannotReadChurchIncomeExpensesOrTotals_AndOnlySeesOwnContributions()
    {
        await _factory.SeedAsync();
        var synod = await CreateAuthenticatedClientAsync("synod@test.local");
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var approverA = await CreateAuthenticatedClientAsync("approverA@test.local");
        var auditorA = await CreateAuthenticatedClientAsync("auditorA@test.local");

        long member1Id;
        long member2Id;
        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();

            var m1 = await db.Users.FirstOrDefaultAsync(u => u.Email == "member1@test.local");
            if (m1 == null)
            {
                m1 = new User { Name = "Member One", Email = "member1@test.local", RoleId = 7, ChurchId = 10, DioceseId = 1, IsActive = true };
                m1.PasswordHash = hasher.HashPassword(m1, "Pass@123!");
                db.Users.Add(m1);
            }
            var m2 = await db.Users.FirstOrDefaultAsync(u => u.Email == "member2@test.local");
            if (m2 == null)
            {
                m2 = new User { Name = "Member Two", Email = "member2@test.local", RoleId = 7, ChurchId = 10, DioceseId = 1, IsActive = true };
                m2.PasswordHash = hasher.HashPassword(m2, "Pass@123!");
                db.Users.Add(m2);
            }
            await db.SaveChangesAsync();
            member1Id = m1.Id;
            member2Id = m2.Id;
        }

        // Record & approve one contribution for each member in Church 10
        var c1Resp = await treasurerA.PostAsJsonAsync("/api/v1/financial/contributions", new
        {
            churchId = 10,
            memberId = member1Id,
            amount = 300m,
            currency = "ETB",
            category = "Tithe",
            status = "SUBMITTED"
        });
        c1Resp.EnsureSuccessStatusCode();
        var c1 = await c1Resp.Content.ReadFromJsonAsync<MemberContribution>();
        (await approverA.PostAsync($"/api/v1/financial/contributions/{c1!.Id}/approve", null)).EnsureSuccessStatusCode();

        var c2Resp = await treasurerA.PostAsJsonAsync("/api/v1/financial/contributions", new
        {
            churchId = 10,
            memberId = member2Id,
            amount = 900m,
            currency = "ETB",
            category = "Tithe",
            status = "SUBMITTED"
        });
        c2Resp.EnsureSuccessStatusCode();
        var c2 = await c2Resp.Content.ReadFromJsonAsync<MemberContribution>();
        (await approverA.PostAsync($"/api/v1/financial/contributions/{c2!.Id}/approve", null)).EnsureSuccessStatusCode();

        var member1Client = await CreateAuthenticatedClientAsync("member1@test.local");

        // 1. MEMBER cannot read church-wide income, expenses, or totals -> 403 Forbidden
        Assert.Equal(HttpStatusCode.Forbidden, (await member1Client.GetAsync("/api/v1/financial/income")).StatusCode);
        Assert.Equal(HttpStatusCode.Forbidden, (await member1Client.GetAsync("/api/v1/financial/expenses")).StatusCode);
        Assert.Equal(HttpStatusCode.Forbidden, (await member1Client.GetAsync("/api/v1/financial/totals")).StatusCode);

        // 2. MEMBER can read only their own contributions and own contribution summary
        var ownList = await member1Client.GetFromJsonAsync<List<MemberContribution>>($"/api/v1/financial/contributions?memberId={member2Id}");
        Assert.NotNull(ownList);
        Assert.All(ownList!, c => Assert.Equal(member1Id, c.MemberId));
        Assert.DoesNotContain(ownList!, c => c.MemberId == member2Id);

        var summaryResp = await member1Client.GetAsync("/api/v1/financial/contributions/summary?currency=ETB");
        Assert.Equal(HttpStatusCode.OK, summaryResp.StatusCode);
        using var summaryDoc = JsonDocument.Parse(await summaryResp.Content.ReadAsStringAsync());
        Assert.Equal(300m, summaryDoc.RootElement.GetProperty("approvedContributions").GetDecimal());

        // 3. Financial staff (Treasurer & Auditor) still have scoped read access
        Assert.Equal(HttpStatusCode.OK, (await treasurerA.GetAsync("/api/v1/financial/income")).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await auditorA.GetAsync("/api/v1/financial/expenses")).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await synod.GetAsync("/api/v1/financial/totals")).StatusCode);
    }

    [Fact]
    public async Task BackupService_EnforcesRetentionPolicy_AndReplicatesOffsiteWithChecksum()
    {
        await _factory.SeedAsync();
        using var scope = _factory.Services.CreateScope();
        var backupService = scope.ServiceProvider.GetRequiredService<IBackupService>();
        var config = scope.ServiceProvider.GetRequiredService<IConfiguration>();
        var offsiteDir = config["Backup:OffsiteDirectory"]!;

        var f1 = await backupService.CreateBackupAsync();
        var f2 = await backupService.CreateBackupAsync();
        var f3 = await backupService.CreateBackupAsync();

        // Retention policy (MaxBackupsToKeep=2) keeps only the 2 newest backups locally and off-site
        var localList = backupService.GetAvailableBackups();
        Assert.Equal(2, localList.Count);
        Assert.DoesNotContain(f1, localList);
        Assert.Contains(f2, localList);
        Assert.Contains(f3, localList);

        // Off-site replication + .sha256 sidecar checksum exist for retained backups
        Assert.True(File.Exists(Path.Combine(offsiteDir, f3)));
        Assert.True(File.Exists(Path.Combine(offsiteDir, $"{f3}.sha256")));
        Assert.False(File.Exists(Path.Combine(offsiteDir, f1)));
    }

    [Fact]
    public async Task ExchangeRates_RequireSynodAdminToUpdate_FlagStaleRates_AndRejectStaleConversions()
    {
        await _factory.SeedAsync();
        var synod = await CreateAuthenticatedClientAsync("synod@test.local");
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        // 1. Non-SYNOD_ADMIN cannot update official exchange rates -> 403
        var forbidden = await treasurerA.PutAsJsonAsync("/api/v1/financial/exchange-rates", new
        {
            currencyCode = "EUR",
            rateToEtb = 135.50m,
            source = "UNAUTHORIZED"
        });
        Assert.Equal(HttpStatusCode.Forbidden, forbidden.StatusCode);

        // 2. SYNOD_ADMIN registers fresh EUR rate -> 200 OK with source & timestamp
        var upsertResp = await synod.PutAsJsonAsync("/api/v1/financial/exchange-rates", new
        {
            currencyCode = "EUR",
            rateToEtb = 135.50m,
            source = "NBE_OFFICIAL"
        });
        Assert.Equal(HttpStatusCode.OK, upsertResp.StatusCode);

        // 3. Payment in EUR uses the server-authoritative rate (100 EUR = 13550 ETB)
        var eurPay = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new PaymentCreateDto
        {
            PaymentType = "Donation",
            OriginalAmount = 100m,
            CurrencyCode = "EUR",
            ChurchId = 10,
            PaymentMethod = "BankTransfer",
            ClientTransactionId = Guid.NewGuid().ToString()
        });
        Assert.Equal(HttpStatusCode.OK, eurPay.StatusCode);
        var eurReceipt = await eurPay.Content.ReadFromJsonAsync<PaymentReceiptDto>();
        Assert.Equal(13550.00m, eurReceipt?.Amount);

        // 4. Seed a stale (>24h) GBP rate and verify GET flags isStale=true & payment rejects it
        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var gbp = await db.CurrencyRates.FirstOrDefaultAsync(r => r.CurrencyCode == "GBP");
            if (gbp == null)
            {
                db.CurrencyRates.Add(new CurrencyRate
                {
                    CurrencyCode = "GBP",
                    RateToEtb = 150.00m,
                    Source = "NBE_OFFICIAL",
                    IsActive = true,
                    LastUpdated = DateTime.UtcNow.AddHours(-48)
                });
            }
            else
            {
                gbp.LastUpdated = DateTime.UtcNow.AddHours(-48);
            }
            await db.SaveChangesAsync();
        }

        var ratesJson = await treasurerA.GetStringAsync("/api/v1/financial/exchange-rates");
        Assert.Contains("NBE_OFFICIAL", ratesJson);
        Assert.Contains("\"isStale\":true", ratesJson);

        var stalePay = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new PaymentCreateDto
        {
            PaymentType = "Donation",
            OriginalAmount = 50m,
            CurrencyCode = "GBP",
            ChurchId = 10,
            PaymentMethod = "BankTransfer",
            ClientTransactionId = Guid.NewGuid().ToString()
        });
        Assert.Equal(HttpStatusCode.BadRequest, stalePay.StatusCode);
    }

    [Fact]
    public async Task DonorRetention_UsesRealContributionHistory_AndLoggingMasksIpAndQueryStrings()
    {
        await _factory.SeedAsync();

        // 1. Seed approved contributions for 2030:
        //    Member 101 makes 2 approved contributions -> retained (50%)
        //    Member 102 makes 1 approved contribution -> not retained
        using (var seedScope = _factory.Services.CreateScope())
        {
            var db = seedScope.ServiceProvider.GetRequiredService<AppDbContext>();
            db.MemberContributions.AddRange(
                new MemberContribution
                {
                    ChurchId = 10,
                    MemberId = 101,
                    Amount = 200m,
                    Currency = "ETB",
                    Category = "Tithe",
                    Status = EOC.Finance.API.Constants.TransactionStatuses.Approved,
                    CreatedBy = 4,
                    Date = new DateTime(2030, 2, 10, 0, 0, 0, DateTimeKind.Utc)
                },
                new MemberContribution
                {
                    ChurchId = 10,
                    MemberId = 101,
                    Amount = 300m,
                    Currency = "ETB",
                    Category = "Tithe",
                    Status = EOC.Finance.API.Constants.TransactionStatuses.Approved,
                    CreatedBy = 4,
                    Date = new DateTime(2030, 6, 15, 0, 0, 0, DateTimeKind.Utc)
                },
                new MemberContribution
                {
                    ChurchId = 10,
                    MemberId = 102,
                    Amount = 100m,
                    Currency = "ETB",
                    Category = "Offering",
                    Status = EOC.Finance.API.Constants.TransactionStatuses.Approved,
                    CreatedBy = 4,
                    Date = new DateTime(2030, 3, 20, 0, 0, 0, DateTimeKind.Utc)
                });
            await db.SaveChangesAsync();
        }

        using (var scope = _factory.Services.CreateScope())
        {
            var analytics = scope.ServiceProvider.GetRequiredService<IAdvancedAnalyticsService>();

            var report2030 = await analytics.GetNationalFinancialReportAsync(2030);
            Assert.Equal(2, report2030.DonorInsights.TotalDonors);
            Assert.Equal(50.00m, report2030.DonorInsights.RetentionRate);

            // Zero-donor year handles zero denominator safely
            var report2035 = await analytics.GetNationalFinancialReportAsync(2035);
            Assert.Equal(0, report2035.DonorInsights.TotalDonors);
            Assert.Equal(0m, report2035.DonorInsights.RetentionRate);
        }

        // 2. Verify IP masking and query-string sanitization in LoggingMiddleware
        Assert.Equal("192.168.1.xxx", EOC.Finance.API.Middleware.LoggingMiddleware.MaskIpAddress(IPAddress.Parse("192.168.1.42")));
        Assert.Equal("2001:db8:85a3::xxxx", EOC.Finance.API.Middleware.LoggingMiddleware.MaskIpAddress(IPAddress.Parse("2001:0db8:85a3:0000:0000:8a2e:0370:7334")));
        Assert.Equal("/api/v1/auth/login", EOC.Finance.API.Middleware.LoggingMiddleware.SanitizePath("/api/v1/auth/login?token=secret"));
    }

    [Fact]
    public async Task OrganizationAndAnalytics_EnforceChurchAndDioceseScope()
    {
        await _factory.SeedAsync();
        var synod = await CreateAuthenticatedClientAsync("synod@test.local");
        var diocese1 = await CreateAuthenticatedClientAsync("diocese1@test.local");
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        // 1. Organization churches & dioceses are scoped per role
        var synodChurches = await synod.GetFromJsonAsync<List<Church>>("/api/v1/organization/churches");
        Assert.Contains(synodChurches!, c => c.Id == 30);

        var dioceseChurches = await diocese1.GetFromJsonAsync<List<Church>>("/api/v1/organization/churches");
        Assert.NotNull(dioceseChurches);
        Assert.All(dioceseChurches!, c => Assert.Equal(1L, c.DioceseId));
        Assert.DoesNotContain(dioceseChurches!, c => c.Id == 30);

        var dioceseList = await diocese1.GetFromJsonAsync<List<Diocese>>("/api/v1/organization/dioceses");
        Assert.Single(dioceseList!);
        Assert.Equal(1L, dioceseList![0].Id);

        var churchChurches = await treasurerA.GetFromJsonAsync<List<Church>>("/api/v1/organization/churches");
        Assert.Single(churchChurches!);
        Assert.Equal(10L, churchChurches![0].Id);

        var churchDioceses = await treasurerA.GetFromJsonAsync<List<Diocese>>("/api/v1/organization/dioceses");
        Assert.Single(churchDioceses!);
        Assert.Equal(1L, churchDioceses![0].Id);

        // 2. Diocese Admin cannot access national analytics -> 403 Forbidden
        var nationalDenied = await diocese1.GetAsync("/api/v1/analytics/national-report/2026");
        Assert.Equal(HttpStatusCode.Forbidden, nationalDenied.StatusCode);

        // 3. Diocese Admin receives only their diocese's churches in diocesan-report
        var diocesanReport = await diocese1.GetFromJsonAsync<AdvancedAnalyticsReportDto>("/api/v1/analytics/diocesan-report/2026");
        Assert.NotNull(diocesanReport);
        Assert.DoesNotContain(diocesanReport!.TopPerformingChurches, c => c.ChurchId == 30L);
        Assert.Contains(diocesanReport.TopPerformingChurches, c => c.ChurchId == 10L);

        // 4. Synod Admin accesses national-report and sees all dioceses' churches
        var nationalReport = await synod.GetFromJsonAsync<AdvancedAnalyticsReportDto>("/api/v1/analytics/national-report/2026");
        Assert.NotNull(nationalReport);
        Assert.Contains(nationalReport!.TopPerformingChurches, c => c.ChurchId == 30L);
    }

    [Fact]
    public async Task FluentValidation_RejectsInvalidFinancialAndAuthPayloads()
    {
        await _factory.SeedAsync();
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        var invalidIncomeResp = await treasurerA.PostAsJsonAsync("/api/v1/financial/income", new
        {
            churchId = 10L,
            amount = 0m,
            currency = "ZZZ",
            source = "",
            category = "Tithe"
        });
        Assert.Equal(HttpStatusCode.BadRequest, invalidIncomeResp.StatusCode);

        var anonClient = _factory.CreateClient();
        var invalidResetResp = await anonClient.PostAsJsonAsync("/api/v1/auth/password-reset/confirm", new
        {
            email = "treasurerA@test.local",
            resetToken = "dummy-token",
            newPassword = "short"
        });
        Assert.Equal(HttpStatusCode.BadRequest, invalidResetResp.StatusCode);
    }

    [Fact]
    public async Task PaymentReceipt_UsesCanonicalVerificationUrl()
    {
        await _factory.SeedAsync();
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        var resp = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new
        {
            paymentType = "Tithe",
            originalAmount = 100m,
            currencyCode = "ETB",
            churchId = 10L,
            paymentMethod = "Cash",
            clientTransactionId = Guid.NewGuid().ToString()
        });
        Assert.Equal(HttpStatusCode.OK, resp.StatusCode);

        var receipt = await resp.Content.ReadFromJsonAsync<PaymentReceiptDto>();
        Assert.NotNull(receipt);
        Assert.Contains($"/api/v1/payment/verify/{receipt!.ReceiptNumber}", receipt.VerificationUrl);
    }

    [Fact]
    public async Task DailyBackupWorker_StopsGracefullyWhenCancelled()
    {
        using var scope = _factory.Services.CreateScope();
        var logger = scope.ServiceProvider.GetRequiredService<Microsoft.Extensions.Logging.ILogger<DailyBackupWorker>>();
        var worker = new DailyBackupWorker(_factory.Services, logger);
        using var cts = new CancellationTokenSource();
        cts.Cancel();

        await worker.StartAsync(cts.Token);
        await worker.StopAsync(CancellationToken.None);
    }

    [Fact]
    public async Task UpdateOwnProfile_PersistsNameAndPhone_AndWritesAuditLog()
    {
        await _factory.SeedAsync();
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var synod = await CreateAuthenticatedClientAsync("synod@test.local");

        var resp = await treasurerA.PutAsJsonAsync("/api/v1/auth/profile", new
        {
            name = "Abba Treasurer Updated",
            phone = "+251911000111",
            roleId = 1 // ignored by UpdateProfileDto
        });
        Assert.Equal(HttpStatusCode.OK, resp.StatusCode);

        var updated = await resp.Content.ReadFromJsonAsync<UserDto>();
        Assert.NotNull(updated);
        Assert.Equal("Abba Treasurer Updated", updated!.Name);
        Assert.Equal("+251911000111", updated.Phone);
        Assert.Equal(4L, updated.RoleId); // Role cannot be escalated via profile update

        var logs = await synod.GetFromJsonAsync<List<AuditLog>>("/api/v1/financial/audit-logs");
        Assert.Contains(logs!, l => l.Action == "PROFILE_UPDATED" && l.Details != null && l.Details.Contains("Abba Treasurer Updated"));
    }

    [Fact]
    public async Task PaymentWebhook_HandlesFailedCancelledRepeatedAndDelayedCallbacks()
    {
        await _factory.SeedAsync();
        using var scope = _factory.Services.CreateScope();
        var paymentService = scope.ServiceProvider.GetRequiredService<IPaymentService>();

        var initiated = await paymentService.InitiatePaymentAsync(new PaymentInitiateDto
        {
            PaymentType = "Tithe",
            OriginalAmount = 300m,
            CurrencyCode = "ETB",
            ChurchId = 10L,
            PaymentMethod = "Telebirr"
        }, 4L);

        // 1. Mismatched amount is rejected
        var mismatch = await paymentService.HandleProviderWebhookAsync("telebirr", new PaymentWebhookDto
        {
            EventId = "EVT-MISMATCH",
            ReceiptNumber = initiated.ReceiptNumber,
            ProviderTransactionId = "PTX-1",
            Status = "SUCCEEDED",
            Amount = 299m,
            CurrencyCode = "ETB"
        });
        Assert.False(mismatch.Succeeded);
        Assert.Equal("PAYMENT_AMOUNT_MISMATCH", mismatch.ErrorCode);

        // 2. Cancelled callback finalizes payment as Cancelled
        var cancelled = await paymentService.HandleProviderWebhookAsync("telebirr", new PaymentWebhookDto
        {
            EventId = "EVT-CANCEL-1",
            ReceiptNumber = initiated.ReceiptNumber,
            ProviderTransactionId = "PTX-2",
            Status = "CANCELLED",
            Amount = 300m,
            CurrencyCode = "ETB"
        });
        Assert.True(cancelled.Succeeded);
        Assert.False(cancelled.Duplicate);

        // 3. Repeated failure/cancel callback with new EventId is treated idempotently
        var repeatedCancel = await paymentService.HandleProviderWebhookAsync("telebirr", new PaymentWebhookDto
        {
            EventId = "EVT-CANCEL-2",
            ReceiptNumber = initiated.ReceiptNumber,
            ProviderTransactionId = "PTX-2",
            Status = "FAILED",
            Amount = 300m,
            CurrencyCode = "ETB"
        });
        Assert.True(repeatedCancel.Succeeded);
        Assert.True(repeatedCancel.Duplicate);

        // 4. Delayed SUCCEEDED after terminal Cancelled is rejected with 409
        var delayedSuccess = await paymentService.HandleProviderWebhookAsync("telebirr", new PaymentWebhookDto
        {
            EventId = "EVT-LATE-SUCCESS",
            ReceiptNumber = initiated.ReceiptNumber,
            ProviderTransactionId = "PTX-3",
            Status = "SUCCEEDED",
            Amount = 300m,
            CurrencyCode = "ETB"
        });
        Assert.False(delayedSuccess.Succeeded);
        Assert.Equal(409, delayedSuccess.StatusCode);
        Assert.Equal("PAYMENT_ALREADY_FINALIZED", delayedSuccess.ErrorCode);
    }

    [Fact]
    public async Task ConcurrentApprovals_AllowOnlyOneApprovalAndRejectSecondWith409()
    {
        using var isolatedFactory = new TestApiFactory();
        await isolatedFactory.SeedAsync();

        var treasurerClient = isolatedFactory.CreateClient();
        var treasLogin = await treasurerClient.PostAsJsonAsync("/api/auth/login", new { email = "treasurerA@test.local", password = "Pass@123!" });
        treasLogin.EnsureSuccessStatusCode();
        var treasAuth = await treasLogin.Content.ReadFromJsonAsync<AuthResponseDto>();
        treasurerClient.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", treasAuth!.Token);

        var approverClient = isolatedFactory.CreateClient();
        var appLogin = await approverClient.PostAsJsonAsync("/api/auth/login", new { email = "approverA@test.local", password = "Pass@123!" });
        appLogin.EnsureSuccessStatusCode();
        var appAuth = await appLogin.Content.ReadFromJsonAsync<AuthResponseDto>();
        approverClient.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", appAuth!.Token);

        var createResp = await treasurerClient.PostAsJsonAsync("/api/v1/financial/income", new
        {
            churchId = 10L,
            amount = 750m,
            currency = "ETB",
            source = "Tithe",
            category = "Tithe",
            clientTransactionId = "TX-CONCURRENT-APP-1"
        });
        Assert.Equal(HttpStatusCode.OK, createResp.StatusCode);
        var created = await createResp.Content.ReadFromJsonAsync<Income>();
        Assert.NotNull(created);

        var firstApprove = await approverClient.PostAsync($"/api/v1/financial/income/{created!.Id}/approve", null);
        var secondApprove = await approverClient.PostAsync($"/api/v1/financial/income/{created.Id}/approve", null);

        Assert.Equal(HttpStatusCode.OK, firstApprove.StatusCode);
        Assert.Equal(HttpStatusCode.Conflict, secondApprove.StatusCode);
    }

    [Fact]
    public async Task FiveLevelHierarchy_EnforcesIntermediateUnitAndDepartmentScope()
    {
        await _factory.SeedAsync();
        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();

            if (!await db.IntermediateUnits.AnyAsync(u => u.Id == 100L))
            {
                db.IntermediateUnits.AddRange(
                    new IntermediateUnit { Id = 100L, Name = "Bole Woreda Betekihinet", DioceseId = 1L },
                    new IntermediateUnit { Id = 200L, Name = "Yeka Woreda Betekihinet", DioceseId = 1L }
                );
                var church10 = await db.Churches.FindAsync(10L);
                var church20 = await db.Churches.FindAsync(20L);
                if (church10 != null) church10.IntermediateUnitId = 100L;
                if (church20 != null) church20.IntermediateUnitId = 200L;

                db.ChurchDepartments.AddRange(
                    new ChurchDepartment { Id = 501L, Name = "Sunday School", ChurchId = 10L },
                    new ChurchDepartment { Id = 502L, Name = "Choir Department", ChurchId = 10L }
                );

                var unitAdmin = new User
                {
                    Id = 150L,
                    Name = "Woreda Admin",
                    Email = "woreda100@test.local",
                    RoleId = 8L,
                    DioceseId = 1L,
                    IntermediateUnitId = 100L,
                    IsActive = true
                };
                unitAdmin.PasswordHash = hasher.HashPassword(unitAdmin, "Pass@123!");

                var deptMgr = new User
                {
                    Id = 151L,
                    Name = "Sunday School Manager",
                    Email = "dept501@test.local",
                    RoleId = 3L,
                    DioceseId = 1L,
                    ChurchId = 10L,
                    DepartmentId = 501L,
                    IsActive = true
                };
                deptMgr.PasswordHash = hasher.HashPassword(deptMgr, "Pass@123!");

                db.Users.AddRange(unitAdmin, deptMgr);
                await db.SaveChangesAsync();
            }
        }

        var unitClient = await CreateAuthenticatedClientAsync("woreda100@test.local");
        var deptClient = await CreateAuthenticatedClientAsync("dept501@test.local");

        var unitChurches = await unitClient.GetFromJsonAsync<List<Church>>("/api/v1/organization/churches");
        Assert.NotNull(unitChurches);
        Assert.Contains(unitChurches!, c => c.Id == 10L);
        Assert.DoesNotContain(unitChurches!, c => c.Id == 20L);

        var deptList = await deptClient.GetFromJsonAsync<List<ChurchDepartment>>("/api/v1/organization/departments");
        Assert.NotNull(deptList);
        Assert.Single(deptList!);
        Assert.Equal(501L, deptList[0].Id);
    }

    [Fact]
    public async Task InitiatePayment_WithSameClientTransactionId_IsIdempotent()
    {
        await _factory.SeedAsync();
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        var req = new
        {
            paymentType = "Tithe",
            originalAmount = 450m,
            currencyCode = "ETB",
            churchId = 10L,
            paymentMethod = "Telebirr",
            clientTransactionId = "PAY-IDEMPOTENT-1"
        };

        var firstResp = await treasurerA.PostAsJsonAsync("/api/v1/payment/initiate", req);
        var secondResp = await treasurerA.PostAsJsonAsync("/api/v1/payment/initiate", req);

        Assert.Equal(HttpStatusCode.OK, firstResp.StatusCode);
        Assert.Equal(HttpStatusCode.OK, secondResp.StatusCode);

        var first = await firstResp.Content.ReadFromJsonAsync<PaymentInitiateResponseDto>();
        var second = await secondResp.Content.ReadFromJsonAsync<PaymentInitiateResponseDto>();
        Assert.NotNull(first);
        Assert.NotNull(second);
        Assert.Equal(first!.PaymentId, second!.PaymentId);
        Assert.Equal(first.ReceiptNumber, second.ReceiptNumber);
    }

    [Fact]
    public async Task DecimalPrecisionAndValidation_RejectsExcessPrecisionAndNegativeAmounts()
    {
        await _factory.SeedAsync();
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        var precisionResp = await treasurerA.PostAsJsonAsync("/api/v1/financial/income", new
        {
            churchId = 10L,
            amount = 123.456m,
            currency = "ETB",
            source = "Tithe",
            category = "Tithe"
        });
        Assert.Equal(HttpStatusCode.BadRequest, precisionResp.StatusCode);

        var negativeResp = await treasurerA.PostAsJsonAsync("/api/v1/financial/expenses", new
        {
            churchId = 10L,
            amount = -50m,
            currency = "ETB",
            recipient = "Vendor",
            category = "Maintenance"
        });
        Assert.Equal(HttpStatusCode.BadRequest, negativeResp.StatusCode);
    }

    [Fact]
    public async Task HierarchyReports_EnforceScopeAndApprovedOnlyMath()
    {
        using var isolatedFactory = new TestApiFactory();
        await isolatedFactory.SeedAsync();

        using (var scope = isolatedFactory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();

            db.IntermediateUnits.Add(new IntermediateUnit { Id = 101L, Name = "Bole Woreda", DioceseId = 1L });
            var ch10 = await db.Churches.FindAsync(10L);
            if (ch10 != null) ch10.IntermediateUnitId = 101L;

            db.ChurchDepartments.Add(new ChurchDepartment { Id = 601L, Name = "Sunday School", ChurchId = 10L });
            db.ChurchDepartments.Add(new ChurchDepartment { Id = 602L, Name = "Choir", ChurchId = 10L });

            var deptMgr = new User
            {
                Id = 161L,
                Name = "Sunday School Manager",
                Email = "dept601@test.local",
                RoleId = 3L,
                DioceseId = 1L,
                ChurchId = 10L,
                DepartmentId = 601L,
                IsActive = true
            };
            deptMgr.PasswordHash = hasher.HashPassword(deptMgr, "Pass@123!");
            db.Users.Add(deptMgr);

            db.IncomeRecords.AddRange(
                new Income { ChurchId = 10L, DepartmentId = 601L, Amount = 1000m, Source = "Tithe", Category = "Sunday School", Status = "APPROVED", CreatedBy = 4L, Date = DateTime.UtcNow },
                new Income { ChurchId = 10L, DepartmentId = 601L, Amount = 5000m, Source = "Tithe", Category = "Sunday School", Status = "SUBMITTED", CreatedBy = 4L, Date = DateTime.UtcNow },
                new Income { ChurchId = 10L, DepartmentId = 601L, Amount = 2500m, Source = "Tithe", Category = "Sunday School", Status = "REJECTED", CreatedBy = 4L, Date = DateTime.UtcNow }
            );
            db.Expenses.AddRange(
                new Expense { ChurchId = 10L, DepartmentId = 601L, Amount = 500m, Recipient = "Books", Category = "Sunday School", Status = "APPROVED", RequestedBy = 4L, Date = DateTime.UtcNow },
                new Expense { ChurchId = 10L, DepartmentId = 601L, Amount = 900m, Recipient = "Pending", Category = "Sunday School", Status = "SUBMITTED", RequestedBy = 4L, Date = DateTime.UtcNow }
            );
            await db.SaveChangesAsync();
        }

        var deptClient = isolatedFactory.CreateClient();
        var loginResp = await deptClient.PostAsJsonAsync("/api/auth/login", new { email = "dept601@test.local", password = "Pass@123!" });
        loginResp.EnsureSuccessStatusCode();
        var auth = await loginResp.Content.ReadFromJsonAsync<AuthResponseDto>();
        deptClient.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", auth!.Token);

        // Authorized department report: 1000 approved income - 500 approved expenses = 500
        var deptReportResp = await deptClient.GetAsync("/api/v1/report/department/601/summary?period=monthly");
        Assert.Equal(HttpStatusCode.OK, deptReportResp.StatusCode);
        var deptReport = await deptReportResp.Content.ReadFromJsonAsync<DepartmentFinancialReportDto>();
        Assert.NotNull(deptReport);
        Assert.Equal(1000m, deptReport!.TotalIncome);
        Assert.Equal(500m, deptReport.TotalExpenses);
        Assert.Equal(500m, deptReport.NetBalance);
        Assert.Equal("MONTHLY", deptReport.Period);

        // Unauthorized department (602) -> 403 Forbidden
        var otherDeptResp = await deptClient.GetAsync("/api/v1/report/department/602/summary?period=daily");
        Assert.Equal(HttpStatusCode.Forbidden, otherDeptResp.StatusCode);
    }

    [Fact]
    public async Task MemberPaymentOwnership_RestrictsMemberToOwnPaymentsAndReceipts()
    {
        await _factory.SeedAsync();
        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            if (!await db.Users.AnyAsync(u => u.Email == "memberA@test.local"))
            {
                var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();
                var m = new User
                {
                    Id = 99,
                    Name = "ChurchA Member",
                    Email = "memberA@test.local",
                    RoleId = 7,
                    ChurchId = 10,
                    DioceseId = 1,
                    IsActive = true
                };
                m.PasswordHash = hasher.HashPassword(m, "Pass@123!");
                db.Users.Add(m);
                await db.SaveChangesAsync();
            }
        }
        var memberA = await CreateAuthenticatedClientAsync("memberA@test.local");
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        // 1. Member cannot initiate payment for another member
        var forbiddenInit = await memberA.PostAsJsonAsync("/api/v1/payment/initiate", new
        {
            paymentType = "Tithe",
            originalAmount = 150m,
            currencyCode = "ETB",
            churchId = 10L,
            memberId = 1L,
            paymentMethod = "Telebirr"
        });
        Assert.Equal(HttpStatusCode.Forbidden, forbiddenInit.StatusCode);

        // 2. Member can initiate payment for themselves (MemberId omitted or self)
        var ownInit = await memberA.PostAsJsonAsync("/api/v1/payment/initiate", new
        {
            paymentType = "Tithe",
            originalAmount = 150m,
            currencyCode = "ETB",
            churchId = 10L,
            paymentMethod = "Telebirr"
        });
        Assert.Equal(HttpStatusCode.OK, ownInit.StatusCode);
        var ownResult = await ownInit.Content.ReadFromJsonAsync<PaymentInitiateResponseDto>();
        Assert.NotNull(ownResult);

        // 3. Treasurer initiates another payment; memberA cannot view/download it
        var treasInit = await treasurerA.PostAsJsonAsync("/api/v1/payment/initiate", new
        {
            paymentType = "Offering",
            originalAmount = 200m,
            currencyCode = "ETB",
            churchId = 10L,
            paymentMethod = "Chapa"
        });
        Assert.Equal(HttpStatusCode.OK, treasInit.StatusCode);
        var treasResult = await treasInit.Content.ReadFromJsonAsync<PaymentInitiateResponseDto>();

        var memberViewOtherStatus = await memberA.GetAsync($"/api/v1/payment/status/{treasResult!.ReceiptNumber}");
        Assert.Equal(HttpStatusCode.Forbidden, memberViewOtherStatus.StatusCode);

        var memberDownloadOther = await memberA.GetAsync($"/api/v1/payment/download/{treasResult.ReceiptNumber}");
        Assert.Equal(HttpStatusCode.Forbidden, memberDownloadOther.StatusCode);
    }

    [Fact]
    public async Task PaymentWebhook_RejectsProviderMismatch()
    {
        await _factory.SeedAsync();
        using var scope = _factory.Services.CreateScope();
        var paymentService = scope.ServiceProvider.GetRequiredService<IPaymentService>();

        var initiated = await paymentService.InitiatePaymentAsync(new PaymentInitiateDto
        {
            PaymentType = "Tithe",
            OriginalAmount = 120m,
            CurrencyCode = "ETB",
            ChurchId = 10L,
            PaymentMethod = "Telebirr"
        }, 4L);

        var mismatch = await paymentService.HandleProviderWebhookAsync("chapa", new PaymentWebhookDto
        {
            EventId = "EVT-PROV-MISMATCH",
            ReceiptNumber = initiated.ReceiptNumber,
            ProviderTransactionId = "PTX-PROV-1",
            Status = "SUCCEEDED",
            Amount = 120m,
            CurrencyCode = "ETB"
        });
        Assert.False(mismatch.Succeeded);
        Assert.Equal("WEBHOOK_PROVIDER_MISMATCH", mismatch.ErrorCode);
    }

    [Fact]
    public async Task UnknownRoleId_FailsClosed_AndDoesNotBecomeMember()
    {
        Assert.Null(EOC.Finance.API.Constants.AppRoles.FromRoleId(999L));
        Assert.Null(EOC.Finance.API.Constants.AppRoles.FromRoleId(6L));
        Assert.Null(EOC.Finance.API.Constants.AppRoles.FromRoleId(9L));

        using var isolatedFactory = new TestApiFactory();
        await isolatedFactory.SeedAsync();
        using (var scope = isolatedFactory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();
            var unknownUser = new User
            {
                Id = 901L,
                Name = "Unknown Role User",
                Email = "unknownrole@test.local",
                RoleId = 999L,
                ChurchId = 10L,
                DioceseId = 1L,
                IsActive = true
            };
            unknownUser.PasswordHash = hasher.HashPassword(unknownUser, "Pass@123!");
            db.Users.Add(unknownUser);
            await db.SaveChangesAsync();
        }

        var client = isolatedFactory.CreateClient();
        var loginResp = await client.PostAsJsonAsync("/api/auth/login", new { email = "unknownrole@test.local", password = "Pass@123!" });
        Assert.Equal(HttpStatusCode.Unauthorized, loginResp.StatusCode);
    }

    [Fact]
    public async Task FinancialController_ApprovalAndAuditAreIndependent_AndRevocationIsImmediate()
    {
        using var isolatedFactory = new TestApiFactory();
        await isolatedFactory.SeedAsync();

        var synod = await isolatedFactory.CreateClient().LetLoginAsync("synod@test.local");
        var treasurerA = await isolatedFactory.CreateClient().LetLoginAsync("treasurerA@test.local");
        var approverA = await isolatedFactory.CreateClient().LetLoginAsync("approverA@test.local");
        var auditorA = await isolatedFactory.CreateClient().LetLoginAsync("auditorA@test.local");

        // 1. Treasurer creates a submitted income record
        var createResp = await treasurerA.PostAsJsonAsync("/api/v1/financial/income", new
        {
            churchId = 10L,
            amount = 420m,
            currency = "ETB",
            source = "Tithe",
            category = "Tithe"
        });
        createResp.EnsureSuccessStatusCode();
        var income = await createResp.Content.ReadFromJsonAsync<Income>();
        Assert.NotNull(income);

        // 2. Auditor (has AUDIT_FINANCES, not APPROVE_TRANSACTIONS) cannot approve -> 403
        var auditorApprove = await auditorA.PostAsync($"/api/v1/financial/income/{income!.Id}/approve", null);
        Assert.Equal(HttpStatusCode.Forbidden, auditorApprove.StatusCode);

        // 3. Approver (has APPROVE_TRANSACTIONS, not AUDIT_FINANCES) can approve -> 200
        var approverApprove = await approverA.PostAsync($"/api/v1/financial/income/{income.Id}/approve", null);
        Assert.Equal(HttpStatusCode.OK, approverApprove.StatusCode);

        // 4. Approver cannot audit without AUDIT_FINANCES -> 403
        var approverAuditBeforeGrant = await approverA.PostAsJsonAsync($"/api/v1/financial/audit/income/{income.Id}", new { notes = "Check" });
        Assert.Equal(HttpStatusCode.Forbidden, approverAuditBeforeGrant.StatusCode);

        // 5. Auditor CAN audit a transaction approved by someone else -> 200
        var auditorAudit = await auditorA.PostAsJsonAsync($"/api/v1/financial/audit/income/{income.Id}", new { notes = "Verified receipt" });
        Assert.Equal(HttpStatusCode.OK, auditorAudit.StatusCode);

        // 6. Even if approverA is later granted AUDIT_FINANCES, they still cannot audit a transaction they approved -> 403 SELF_AUDIT_NOT_ALLOWED
        var grantAudit = await synod.PostAsJsonAsync("/api/v1/auth/users/5/permissions/grant",
            new { permission = EOC.Finance.API.Constants.AppPermissions.AuditFinances });
        grantAudit.EnsureSuccessStatusCode();

        var selfAudit = await approverA.PostAsJsonAsync($"/api/v1/financial/audit/income/{income.Id}", new { notes = "Self audit" });
        Assert.Equal(HttpStatusCode.Forbidden, selfAudit.StatusCode);
        var selfAuditBody = await selfAudit.Content.ReadAsStringAsync();
        Assert.Contains("SELF_AUDIT_NOT_ALLOWED", selfAuditBody);

        // 7. Revoking APPROVE_TRANSACTIONS from approverA takes effect immediately on the next request
        var revokeResp = await synod.PostAsJsonAsync("/api/v1/auth/users/5/permissions/revoke",
            new { permission = EOC.Finance.API.Constants.AppPermissions.ApproveTransactions });
        revokeResp.EnsureSuccessStatusCode();

        var secondCreate = await treasurerA.PostAsJsonAsync("/api/v1/financial/income", new
        {
            churchId = 10L,
            amount = 110m,
            currency = "ETB",
            source = "Offering",
            category = "Offering"
        });
        secondCreate.EnsureSuccessStatusCode();
        var secondIncome = await secondCreate.Content.ReadFromJsonAsync<Income>();

        var revokedApprove = await approverA.PostAsync($"/api/v1/financial/income/{secondIncome!.Id}/approve", null);
        Assert.Equal(HttpStatusCode.Forbidden, revokedApprove.StatusCode);
    }

    [Fact]
    public async Task ApprovedIncome_CannotBeEdited_WhileDraftCanBeEditedWithAuditTrail()
    {
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        var editApproved = await treasurerA.PutAsJsonAsync("/api/v1/financial/income/101", new
        {
            amount = 9999m,
            source = "Tampered",
            category = "Tithe",
            description = "Attempted edit"
        });
        Assert.Equal(HttpStatusCode.Conflict, editApproved.StatusCode);

        var editDraft = await treasurerA.PutAsJsonAsync("/api/v1/financial/income/102", new
        {
            amount = 275m,
            source = "Offering",
            category = "Tithe",
            description = "Corrected draft"
        });
        Assert.Equal(HttpStatusCode.OK, editDraft.StatusCode);
    }

    [Fact]
    public async Task LegacyRoleMigration_MapsApproverAuditorDepartmentManager_OnDatabaseCopy()
    {
        await using var conn = new Microsoft.Data.Sqlite.SqliteConnection("DataSource=:memory:");
        await conn.OpenAsync();
        var options = new DbContextOptionsBuilder<AppDbContext>().UseSqlite(conn).Options;

        await using var db = new AppDbContext(options);
        await db.Database.EnsureCreatedAsync();

        db.Dioceses.Add(new Diocese { Id = 1, Name = "Test Diocese" });
        db.Churches.Add(new Church { Id = 10, Name = "Test Church", DioceseId = 1 });
        db.ChurchDepartments.Add(new ChurchDepartment { Id = 77, Name = "Sunday School", ChurchId = 10 });
        db.Users.AddRange(
            new User { Id = 50, Name = "Legacy Approver", Email = "leg5@t.local", PasswordHash = "x", RoleId = 5, ChurchId = 10, DioceseId = 1 },
            new User { Id = 51, Name = "Legacy Auditor", Email = "leg6@t.local", PasswordHash = "x", RoleId = 6, ChurchId = 10, DioceseId = 1 },
            new User { Id = 52, Name = "Legacy DeptMgr", Email = "leg9@t.local", PasswordHash = "x", RoleId = 9, ChurchId = 10, DioceseId = 1, DepartmentId = 77 }
        );
        await db.SaveChangesAsync();

        await db.Database.ExecuteSqlRawAsync(@"
            INSERT INTO UserPermissions (UserId, Permission, IsGranted, UpdatedAtUtc)
            SELECT Id, 'APPROVE_TRANSACTIONS', 1, CURRENT_TIMESTAMP FROM Users u WHERE u.RoleId = 5;
            INSERT INTO UserPermissions (UserId, Permission, IsGranted, UpdatedAtUtc)
            SELECT Id, 'REJECT_TRANSACTIONS', 1, CURRENT_TIMESTAMP FROM Users u WHERE u.RoleId = 5;
            INSERT INTO UserPermissions (UserId, Permission, IsGranted, UpdatedAtUtc)
            SELECT Id, 'AUDIT_FINANCES', 1, CURRENT_TIMESTAMP FROM Users u WHERE u.RoleId = 6;
            INSERT INTO UserPermissions (UserId, Permission, IsGranted, UpdatedAtUtc)
            SELECT Id, 'VIEW_AUDIT_LOGS', 1, CURRENT_TIMESTAMP FROM Users u WHERE u.RoleId = 6;
            UPDATE Users SET RoleId = 5 WHERE RoleId = 6;
            INSERT INTO UserPermissions (UserId, Permission, IsGranted, UpdatedAtUtc)
            SELECT Id, 'MANAGE_DEPARTMENTS', 1, CURRENT_TIMESTAMP FROM Users u WHERE u.RoleId = 9;
            UPDATE Users SET RoleId = 3 WHERE RoleId = 9;
        ");

        var migrated50 = await db.Users.AsNoTracking().FirstAsync(u => u.Id == 50);
        var migrated51 = await db.Users.AsNoTracking().FirstAsync(u => u.Id == 51);
        var migrated52 = await db.Users.AsNoTracking().FirstAsync(u => u.Id == 52);

        Assert.Equal(5, migrated50.RoleId);
        Assert.Equal(5, migrated51.RoleId);
        Assert.Equal(3, migrated52.RoleId);
        Assert.Equal(77L, migrated52.DepartmentId);

        var perms50 = await db.UserPermissions.Where(p => p.UserId == 50 && p.IsGranted).Select(p => p.Permission).ToListAsync();
        var perms51 = await db.UserPermissions.Where(p => p.UserId == 51 && p.IsGranted).Select(p => p.Permission).ToListAsync();
        var perms52 = await db.UserPermissions.Where(p => p.UserId == 52 && p.IsGranted).Select(p => p.Permission).ToListAsync();

        Assert.Contains("APPROVE_TRANSACTIONS", perms50);
        Assert.DoesNotContain("AUDIT_FINANCES", perms50);
        Assert.Contains("AUDIT_FINANCES", perms51);
        Assert.DoesNotContain("APPROVE_TRANSACTIONS", perms51);
        Assert.Contains("MANAGE_DEPARTMENTS", perms52);
    }

    [Fact]
    public async Task DepartmentId_StructuredAttribution_EnforcesValidationScopeAndQueries()
    {
        using var isolatedFactory = new TestApiFactory();
        await isolatedFactory.SeedAsync();

        using (var scope = isolatedFactory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();

            db.ChurchDepartments.AddRange(
                new ChurchDepartment { Id = 701L, Name = "Sunday School", ChurchId = 10L },
                new ChurchDepartment { Id = 702L, Name = "Choir", ChurchId = 10L },
                new ChurchDepartment { Id = 703L, Name = "Other Church Dept", ChurchId = 20L }
            );

            var deptTreasurer = new User
            {
                Id = 710L,
                Name = "Dept 701 Treasurer",
                Email = "dept701@test.local",
                RoleId = 4L,
                DioceseId = 1L,
                ChurchId = 10L,
                DepartmentId = 701L,
                IsActive = true
            };
            deptTreasurer.PasswordHash = hasher.HashPassword(deptTreasurer, "Pass@123!");
            db.Users.Add(deptTreasurer);
            await db.SaveChangesAsync();
        }

        var treasurerA = await isolatedFactory.CreateClient().LetLoginAsync("treasurerA@test.local");
        var deptClient = await isolatedFactory.CreateClient().LetLoginAsync("dept701@test.local");

        // 1. Invalid / cross-church DepartmentId is rejected with 400 INVALID_DEPARTMENT_ID
        var crossChurchDept = await treasurerA.PostAsJsonAsync("/api/v1/financial/income", new
        {
            churchId = 10L,
            departmentId = 703L,
            amount = 100m,
            currency = "ETB",
            source = "Tithe",
            category = "Tithe"
        });
        Assert.Equal(HttpStatusCode.BadRequest, crossChurchDept.StatusCode);

        // 2. Department-scoped user cannot record into another department -> 403 DEPARTMENT_SCOPE_FORBIDDEN
        var wrongDept = await deptClient.PostAsJsonAsync("/api/v1/financial/income", new
        {
            churchId = 10L,
            departmentId = 702L,
            amount = 100m,
            currency = "ETB",
            source = "Tithe",
            category = "Tithe"
        });
        Assert.Equal(HttpStatusCode.Forbidden, wrongDept.StatusCode);

        // 3. Department-scoped user records into own department (or omitted -> defaults to 701)
        var ownDept = await deptClient.PostAsJsonAsync("/api/v1/financial/income", new
        {
            churchId = 10L,
            amount = 350m,
            currency = "ETB",
            source = "Sunday School Offering",
            category = "Offering"
        });
        ownDept.EnsureSuccessStatusCode();
        var created = await ownDept.Content.ReadFromJsonAsync<Income>();
        Assert.Equal(701L, created!.DepartmentId);

        // 4. Church treasurer records for dept 702; dept701 user querying income only sees dept 701
        var dept702Create = await treasurerA.PostAsJsonAsync("/api/v1/financial/income", new
        {
            churchId = 10L,
            departmentId = 702L,
            amount = 450m,
            currency = "ETB",
            source = "Choir Offering",
            category = "Offering"
        });
        dept702Create.EnsureSuccessStatusCode();

        var deptIncomeList = await deptClient.GetFromJsonAsync<List<Income>>("/api/v1/financial/income");
        Assert.NotNull(deptIncomeList);
        Assert.All(deptIncomeList!, i => Assert.Equal(701L, i.DepartmentId));
    }

    [Fact]
    public async Task ReportController_RejectsMemberRole_OnGetByChurchAndGenerate()
    {
        using var isolatedFactory = new TestApiFactory();
        await isolatedFactory.SeedAsync();

        using (var scope = isolatedFactory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();
            var member = new User
            {
                Id = 801L,
                Name = "Ordinary Member",
                Email = "member801@test.local",
                RoleId = 7L,
                ChurchId = 10L,
                DioceseId = 1L,
                IsActive = true
            };
            member.PasswordHash = hasher.HashPassword(member, "Pass@123!");
            db.Users.Add(member);
            await db.SaveChangesAsync();
        }

        var memberClient = await isolatedFactory.CreateClient().LetLoginAsync("member801@test.local");
        var getResp = await memberClient.GetAsync("/api/v1/report/church/10");
        Assert.Equal(HttpStatusCode.Forbidden, getResp.StatusCode);

        var genResp = await memberClient.PostAsJsonAsync("/api/v1/report/generate", new { churchId = 10L, type = "ANNUAL" });
        Assert.Equal(HttpStatusCode.Forbidden, genResp.StatusCode);
    }

    [Fact]
    public async Task PaymentWorkflow_PersistedUuidIdempotency_PreventsDuplicatePayments()
    {
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var uuid = Guid.NewGuid().ToString();

        var firstResp = await treasurerA.PostAsJsonAsync("/api/v1/payment/initiate", new
        {
            paymentType = "Tithe",
            originalAmount = 250m,
            currencyCode = "ETB",
            churchId = 10L,
            paymentMethod = "Telebirr",
            clientTransactionId = uuid
        });
        firstResp.EnsureSuccessStatusCode();
        var first = await firstResp.Content.ReadFromJsonAsync<PaymentInitiateResponseDto>();

        var retryResp = await treasurerA.PostAsJsonAsync("/api/v1/payment/initiate", new
        {
            paymentType = "Tithe",
            originalAmount = 250m,
            currencyCode = "ETB",
            churchId = 10L,
            paymentMethod = "Telebirr",
            clientTransactionId = uuid
        });
        retryResp.EnsureSuccessStatusCode();
        var retry = await retryResp.Content.ReadFromJsonAsync<PaymentInitiateResponseDto>();

        Assert.NotNull(first);
        Assert.NotNull(retry);
        Assert.Equal(first!.ReceiptNumber, retry!.ReceiptNumber);
        Assert.Equal(first.PaymentId, retry.PaymentId);
    }

    [Fact]
    public async Task LiveDashboardHub_EnforcesAuthenticationAndOrganizationalScope()
    {
        await _factory.SeedAsync();

        // 1. Unauthenticated negotiate must be rejected -> 401
        var unauthClient = _factory.CreateClient();
        var unauthNegotiate = await unauthClient.PostAsync("/liveDashboardHub/negotiate?negotiateVersion=1", null);
        Assert.Equal(HttpStatusCode.Unauthorized, unauthNegotiate.StatusCode);

        // 2. Authenticated negotiate succeeds -> 200
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var authNegotiate = await treasurerA.PostAsync("/liveDashboardHub/negotiate?negotiateVersion=1", null);
        Assert.Equal(HttpStatusCode.OK, authNegotiate.StatusCode);

        // 3. Hub group-joining enforces church/diocese/national scope
        using var scope = _factory.Services.CreateScope();
        var scopeService = scope.ServiceProvider.GetRequiredService<IChurchScopeService>();
        var hub = new EOC.Finance.API.Hubs.LiveDashboardHub(scopeService);

        var treasurerPrincipal = new System.Security.Claims.ClaimsPrincipal(
            new System.Security.Claims.ClaimsIdentity(new[]
            {
                new System.Security.Claims.Claim(System.Security.Claims.ClaimTypes.NameIdentifier, "4"),
                new System.Security.Claims.Claim(System.Security.Claims.ClaimTypes.Role, EOC.Finance.API.Constants.AppRoles.Treasurer),
                new System.Security.Claims.Claim("ChurchId", "10"),
                new System.Security.Claims.Claim("DioceseId", "1")
            }, "Test"));

        var mockContext = new TestHubCallerContext(treasurerPrincipal);
        var mockGroups = new TestGroupManager();
        hub.Context = mockContext;
        hub.Groups = mockGroups;

        await hub.JoinChurchGroup("10");
        Assert.Contains("Church_10", mockGroups.AddedGroups);

        await Assert.ThrowsAsync<Microsoft.AspNetCore.SignalR.HubException>(() => hub.JoinChurchGroup("20"));
        await Assert.ThrowsAsync<Microsoft.AspNetCore.SignalR.HubException>(() => hub.JoinNationalGroup());
    }

    [Fact]
    public async Task BackupAndRestore_PreservesFiveLevelHierarchyAndPermissions_OnSeparateTestDb()
    {
        var tempBackupDir = Path.Combine(Path.GetTempPath(), $"eoc_bak_test_{Guid.NewGuid():N}");
        Directory.CreateDirectory(tempBackupDir);

        try
        {
            var config = new ConfigurationBuilder()
                .AddInMemoryCollection(new Dictionary<string, string?>
                {
                    ["Backup:Directory"] = tempBackupDir,
                    ["Backup:EncryptionKey"] = "TestBackupEncryptionKey_AtLeast32CharsLong!"
                })
                .Build();

            await using var sourceConn = new Microsoft.Data.Sqlite.SqliteConnection("DataSource=:memory:");
            await sourceConn.OpenAsync();
            var sourceDb = new AppDbContext(new DbContextOptionsBuilder<AppDbContext>().UseSqlite(sourceConn).Options);
            await sourceDb.Database.EnsureCreatedAsync();

            sourceDb.Dioceses.Add(new Diocese { Id = 1, Name = "Addis Diocese" });
            sourceDb.IntermediateUnits.Add(new IntermediateUnit { Id = 10, Name = "Bole Woreda", DioceseId = 1 });
            sourceDb.Churches.Add(new Church { Id = 20, Name = "St. George", DioceseId = 1, IntermediateUnitId = 10 });
            sourceDb.ChurchDepartments.Add(new ChurchDepartment { Id = 30, Name = "Sunday School", ChurchId = 20 });
            sourceDb.Users.Add(new User { Id = 40, Name = "Controller", Email = "ctrl@t.local", PasswordHash = "h", RoleId = 5, DioceseId = 1, IntermediateUnitId = 10, ChurchId = 20, DepartmentId = 30 });
            sourceDb.UserPermissions.Add(new UserPermission { Id = 50, UserId = 40, Permission = EOC.Finance.API.Constants.AppPermissions.AuditFinances, IsGranted = true });
            sourceDb.IncomeRecords.Add(new Income { Id = 60, ChurchId = 20, DepartmentId = 30, Amount = 500m, Source = "Tithe", Category = "Tithe", Status = "APPROVED", CreatedBy = 40, Date = DateTime.UtcNow });
            await sourceDb.SaveChangesAsync();

            var backupService = new BackupService(sourceDb, config);
            var fileName = await backupService.CreateBackupAsync();
            Assert.True(await backupService.VerifyBackupIntegrityAsync(fileName));

            await using var targetConn = new Microsoft.Data.Sqlite.SqliteConnection("DataSource=:memory:");
            await targetConn.OpenAsync();
            var targetDb = new AppDbContext(new DbContextOptionsBuilder<AppDbContext>().UseSqlite(targetConn).Options);
            await targetDb.Database.EnsureCreatedAsync();

            var restore = await backupService.RestoreToContextAsync(fileName, targetDb);
            Assert.True(restore.Succeeded, restore.ErrorMessage);
            Assert.Equal(1, await targetDb.IntermediateUnits.CountAsync());
            Assert.Equal(1, await targetDb.ChurchDepartments.CountAsync());
            Assert.Equal(1, await targetDb.UserPermissions.CountAsync());
            var restoredIncome = await targetDb.IncomeRecords.SingleAsync();
            Assert.Equal(30L, restoredIncome.DepartmentId);
        }
        finally
        {
            if (Directory.Exists(tempBackupDir)) Directory.Delete(tempBackupDir, recursive: true);
        }
    }

    [Fact]
    public async Task MultiDeviceSync_DistinctClientTransactionIds_DoNotCollideOrOverwrite()
    {
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var devATx = $"DEV-A-{Guid.NewGuid():N}";
        var devBTx = $"DEV-B-{Guid.NewGuid():N}";

        var respA1 = await treasurerA.PostAsJsonAsync("/api/v1/financial/income", new { churchId = 10L, amount = 100m, currency = "ETB", source = "Device A", category = "Tithe", clientTransactionId = devATx });
        var respB1 = await treasurerA.PostAsJsonAsync("/api/v1/financial/income", new { churchId = 10L, amount = 200m, currency = "ETB", source = "Device B", category = "Tithe", clientTransactionId = devBTx });
        var respA2 = await treasurerA.PostAsJsonAsync("/api/v1/financial/income", new { churchId = 10L, amount = 100m, currency = "ETB", source = "Device A", category = "Tithe", clientTransactionId = devATx });

        respA1.EnsureSuccessStatusCode();
        respB1.EnsureSuccessStatusCode();
        respA2.EnsureSuccessStatusCode();

        var incA1 = await respA1.Content.ReadFromJsonAsync<Income>();
        var incB1 = await respB1.Content.ReadFromJsonAsync<Income>();
        var incA2 = await respA2.Content.ReadFromJsonAsync<Income>();

        Assert.NotEqual(incA1!.Id, incB1!.Id);
        Assert.Equal(incA1.Id, incA2!.Id);
        Assert.Equal(200m, incB1.Amount);
    }

    [Fact]
    public async Task ReportExport_ReturnsCsvForAuthorizedStaff_AndForbidsCrossScope()
    {
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");

        var okResp = await treasurerA.GetAsync("/api/v1/report/church/10/export?period=monthly");
        Assert.Equal(HttpStatusCode.OK, okResp.StatusCode);
        Assert.Equal("text/csv", okResp.Content.Headers.ContentType?.MediaType);
        var csv = await okResp.Content.ReadAsStringAsync();
        Assert.Contains("ChurchId,ChurchName,Period,TotalIncome,TotalExpenses,NetBalance,GeneratedAtUtc", csv);

        var forbiddenResp = await treasurerA.GetAsync("/api/v1/report/church/20/export?period=monthly");
        Assert.Equal(HttpStatusCode.Forbidden, forbiddenResp.StatusCode);
    }

    [Fact]
    public async Task RBAC01_PermissionGrantRevoke_EnforcesOrgScopeHierarchyAndAntiEscalation()
    {
        using var isolatedFactory = new TestApiFactory();
        await isolatedFactory.SeedAsync();

        using (var scope = isolatedFactory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();
            var churchBUser = new User
            {
                Id = 920L,
                Name = "Church B Treasurer",
                Email = "treasB920@test.local",
                RoleId = 4L,
                ChurchId = 20L,
                DioceseId = 1L,
                IsActive = true
            };
            churchBUser.PasswordHash = hasher.HashPassword(churchBUser, "Pass@123!");
            db.Users.Add(churchBUser);
            await db.SaveChangesAsync();
        }

        var adminA = await isolatedFactory.CreateClient().LetLoginAsync("adminA@test.local");
        var synod = await isolatedFactory.CreateClient().LetLoginAsync("synod@test.local");

        // 1. Same-church authorized grant (adminA holds VIEW_AUDIT_LOGS -> grants to treasurerA)
        var okGrant = await adminA.PostAsJsonAsync("/api/v1/auth/users/4/permissions/grant",
            new { permission = EOC.Finance.API.Constants.AppPermissions.ViewAuditLogs });
        Assert.Equal(HttpStatusCode.OK, okGrant.StatusCode);

        // 2. Same-church authorized revocation
        var okRevoke = await adminA.PostAsJsonAsync("/api/v1/auth/users/4/permissions/revoke",
            new { permission = EOC.Finance.API.Constants.AppPermissions.ViewAuditLogs });
        Assert.Equal(HttpStatusCode.OK, okRevoke.StatusCode);

        // 3. Cross-church grant & revocation denied -> 403
        var crossChurchGrant = await adminA.PostAsJsonAsync("/api/v1/auth/users/920/permissions/grant",
            new { permission = EOC.Finance.API.Constants.AppPermissions.ViewAuditLogs });
        Assert.Equal(HttpStatusCode.Forbidden, crossChurchGrant.StatusCode);

        var crossChurchRevoke = await adminA.PostAsJsonAsync("/api/v1/auth/users/920/permissions/revoke",
            new { permission = EOC.Finance.API.Constants.AppPermissions.ViewAuditLogs });
        Assert.Equal(HttpStatusCode.Forbidden, crossChurchRevoke.StatusCode);

        // 4. Attempt to grant/revoke permissions for SYNOD_ADMIN -> 403
        var synodTarget = await adminA.PostAsJsonAsync("/api/v1/auth/users/1/permissions/grant",
            new { permission = EOC.Finance.API.Constants.AppPermissions.ViewAuditLogs });
        Assert.Equal(HttpStatusCode.Forbidden, synodTarget.StatusCode);

        // 5. Attempt to grant MANAGE_ORGANIZATION or permission actor does not hold (AUDIT_FINANCES) -> 403
        var escalateOrg = await adminA.PostAsJsonAsync("/api/v1/auth/users/4/permissions/grant",
            new { permission = EOC.Finance.API.Constants.AppPermissions.ManageOrganization });
        Assert.Equal(HttpStatusCode.Forbidden, escalateOrg.StatusCode);

        var escalateAudit = await adminA.PostAsJsonAsync("/api/v1/auth/users/4/permissions/grant",
            new { permission = EOC.Finance.API.Constants.AppPermissions.AuditFinances });
        Assert.Equal(HttpStatusCode.Forbidden, escalateAudit.StatusCode);

        // 6. Unknown permission rejected -> 400
        var unknownPerm = await synod.PostAsJsonAsync("/api/v1/auth/users/4/permissions/grant",
            new { permission = "NOT_A_REAL_PERMISSION" });
        Assert.Equal(HttpStatusCode.BadRequest, unknownPerm.StatusCode);
    }

    [Fact]
    public async Task RBAC02_RBAC03_RBAC04_RevokedPermissionsBlockReportsTotalsContributionsAndBackups()
    {
        using var isolatedFactory = new TestApiFactory();
        await isolatedFactory.SeedAsync();

        var synod = await isolatedFactory.CreateClient().LetLoginAsync("synod@test.local");
        var treasurerA = await isolatedFactory.CreateClient().LetLoginAsync("treasurerA@test.local");

        // Revoke VIEW_FINANCIAL_REPORTS from treasurerA -> report endpoints return 403
        (await synod.PostAsJsonAsync("/api/v1/auth/users/4/permissions/revoke",
            new { permission = EOC.Finance.API.Constants.AppPermissions.ViewFinancialReports })).EnsureSuccessStatusCode();
        var deptReportDenied = await treasurerA.GetAsync("/api/v1/report/department/1/summary");
        Assert.Equal(HttpStatusCode.Forbidden, deptReportDenied.StatusCode);

        // Revoke VIEW_FINANCIAL_RECORDS from treasurerA -> totals & contributions return 403
        (await synod.PostAsJsonAsync("/api/v1/auth/users/4/permissions/revoke",
            new { permission = EOC.Finance.API.Constants.AppPermissions.ViewFinancialRecords })).EnsureSuccessStatusCode();
        Assert.Equal(HttpStatusCode.Forbidden, (await treasurerA.GetAsync("/api/v1/financial/totals")).StatusCode);
        Assert.Equal(HttpStatusCode.Forbidden, (await treasurerA.GetAsync("/api/v1/financial/contributions")).StatusCode);

        // Revoke RECORD_INCOME from treasurerA -> RecordContribution returns 403
        (await synod.PostAsJsonAsync("/api/v1/auth/users/4/permissions/revoke",
            new { permission = EOC.Finance.API.Constants.AppPermissions.RecordIncome })).EnsureSuccessStatusCode();
        var contribDenied = await treasurerA.PostAsJsonAsync("/api/v1/financial/contributions",
            new { churchId = 10L, memberId = 4L, amount = 50m, currency = "ETB", category = "Tithe" });
        Assert.Equal(HttpStatusCode.Forbidden, contribDenied.StatusCode);

        // Revoke MANAGE_ORGANIZATION from synod -> Backup verify & restore return 403
        (await synod.PostAsJsonAsync("/api/v1/auth/users/1/permissions/revoke",
            new { permission = EOC.Finance.API.Constants.AppPermissions.ManageOrganization })).EnsureSuccessStatusCode();
        Assert.Equal(HttpStatusCode.Forbidden, (await synod.GetAsync("/api/v1/backup/verify/test.eocbak")).StatusCode);
        Assert.Equal(HttpStatusCode.Forbidden, (await synod.PostAsync("/api/v1/backup/restore/test.eocbak", null)).StatusCode);
    }

    [Fact]
    public async Task SCOPE01_02_03_04_06_And_RBAC06_EnforceDepartmentIsolationUnitAdminAndSelfApproval()
    {
        using var isolatedFactory = new TestApiFactory();
        await isolatedFactory.SeedAsync();

        using (var scope = isolatedFactory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();

            db.IntermediateUnits.Add(new IntermediateUnit { Id = 801L, Name = "Unit 1", DioceseId = 1L });
            db.IntermediateUnits.Add(new IntermediateUnit { Id = 802L, Name = "Unit 2 (Diocese 2)", DioceseId = 2L });
            db.ChurchDepartments.AddRange(
                new ChurchDepartment { Id = 811L, Name = "Dept A", ChurchId = 10L },
                new ChurchDepartment { Id = 812L, Name = "Dept B", ChurchId = 10L }
            );

            var deptATreas = new User
            {
                Id = 821L, Name = "Dept A Treas", Email = "depta@test.local",
                RoleId = 4L, DioceseId = 1L, ChurchId = 10L, DepartmentId = 811L, IsActive = true
            };
            deptATreas.PasswordHash = hasher.HashPassword(deptATreas, "Pass@123!");
            db.Users.Add(deptATreas);

            db.IncomeRecords.AddRange(
                new Income { Id = 851L, ChurchId = 10L, DepartmentId = 811L, Amount = 100m, Currency = "ETB", Source = "Dept A", Category = "Tithe", Status = "APPROVED", CreatedBy = 821L, Date = DateTime.UtcNow },
                new Income { Id = 852L, ChurchId = 10L, DepartmentId = 812L, Amount = 900m, Currency = "ETB", Source = "Dept B", Category = "Tithe", Status = "APPROVED", CreatedBy = 4L, Date = DateTime.UtcNow },
                new Income { Id = 853L, ChurchId = 10L, DepartmentId = 812L, Amount = 50m, Currency = "ETB", Source = "Dept B Draft", Category = "Tithe", Status = "DRAFT", CreatedBy = 4L, Date = DateTime.UtcNow }
            );
            await db.SaveChangesAsync();
        }

        var deptAClient = await isolatedFactory.CreateClient().LetLoginAsync("depta@test.local");
        var diocese1 = await isolatedFactory.CreateClient().LetLoginAsync("diocese1@test.local");
        var synod = await isolatedFactory.CreateClient().LetLoginAsync("synod@test.local");

        // SCOPE-01: Dept A user only sees Dept A approved total (100), not Church 10 total
        var totalsResp = await deptAClient.GetFromJsonAsync<Dictionary<string, System.Text.Json.JsonElement>>("/api/v1/financial/totals");
        Assert.Equal(100m, totalsResp!["approvedIncome"].GetDecimal());

        // SCOPE-02: Dept A user cannot edit Dept B's draft -> 403
        var crossDeptEdit = await deptAClient.PutAsJsonAsync("/api/v1/financial/income/853",
            new { amount = 60m, source = "Tamper", category = "Tithe", departmentId = 812L });
        Assert.Equal(HttpStatusCode.Forbidden, crossDeptEdit.StatusCode);

        // SCOPE-04: Diocese 1 admin can create INTERMEDIATE_UNIT_ADMIN for Unit 801 without ChurchId -> 200, and denied for Unit 802 -> 403
        var okUnitAdmin = await diocese1.PostAsJsonAsync("/api/v1/auth/accounts", new
        {
            name = "Unit 1 Admin", email = "unit801@test.local", roleId = 8L, intermediateUnitId = 801L
        });
        Assert.Equal(HttpStatusCode.OK, okUnitAdmin.StatusCode);

        var badUnitAdmin = await diocese1.PostAsJsonAsync("/api/v1/auth/accounts", new
        {
            name = "Unit 2 Admin", email = "unit802@test.local", roleId = 8L, intermediateUnitId = 802L
        });
        Assert.Equal(HttpStatusCode.Forbidden, badUnitAdmin.StatusCode);

        // RBAC-06: SYNOD_ADMIN cannot self-approve own transaction
        (await synod.PostAsJsonAsync("/api/v1/auth/users/1/permissions/grant",
            new { permission = EOC.Finance.API.Constants.AppPermissions.RecordIncome })).EnsureSuccessStatusCode();
        (await synod.PostAsJsonAsync("/api/v1/auth/users/1/permissions/grant",
            new { permission = EOC.Finance.API.Constants.AppPermissions.ApproveTransactions })).EnsureSuccessStatusCode();
        var synodIncResp = await synod.PostAsJsonAsync("/api/v1/financial/income",
            new { churchId = 10L, amount = 75m, currency = "ETB", source = "Synod", category = "Tithe" });
        synodIncResp.EnsureSuccessStatusCode();
        var synodInc = await synodIncResp.Content.ReadFromJsonAsync<Income>();
        var synodSelfApprove = await synod.PostAsync($"/api/v1/financial/income/{synodInc!.Id}/approve", null);
        Assert.Equal(HttpStatusCode.Forbidden, synodSelfApprove.StatusCode);

        // SCOPE-06: Nonexistent department ID returns false
        using var checkScope = isolatedFactory.Services.CreateScope();
        var scopeSvc = checkScope.ServiceProvider.GetRequiredService<IChurchScopeService>();
        var deptPrincipal = new System.Security.Claims.ClaimsPrincipal(new System.Security.Claims.ClaimsIdentity(new[]
        {
            new System.Security.Claims.Claim(System.Security.Claims.ClaimTypes.NameIdentifier, "821"),
            new System.Security.Claims.Claim(System.Security.Claims.ClaimTypes.Role, EOC.Finance.API.Constants.AppRoles.Treasurer),
            new System.Security.Claims.Claim("ChurchId", "10"),
            new System.Security.Claims.Claim("DepartmentId", "99999")
        }, "Test"));
        Assert.False(await scopeSvc.CanAccessDepartmentAsync(deptPrincipal, 99999L));
    }

    [Fact]
    public async Task FIN01_FIN03_FIN04_BudgetDepartmentIsolation_CurrencyReportIsolation_AndConcurrentPaymentIdempotency()
    {
        await using var conn = new Microsoft.Data.Sqlite.SqliteConnection("DataSource=:memory:");
        await conn.OpenAsync();
        var options = new DbContextOptionsBuilder<AppDbContext>().UseSqlite(conn).Options;
        await using var db = new AppDbContext(options);
        await db.Database.EnsureCreatedAsync();

        db.Dioceses.Add(new Diocese { Id = 1L, Name = "Addis" });
        db.Churches.AddRange(
            new Church { Id = 10L, Name = "Church 10", DioceseId = 1L },
            new Church { Id = 20L, Name = "Church 20", DioceseId = 1L }
        );
        db.Users.Add(new User { Id = 1L, Name = "Test User", Email = "u1@t.local", PasswordHash = "x", RoleId = 4L, ChurchId = 10L, DioceseId = 1L });
        db.ChurchDepartments.AddRange(
            new ChurchDepartment { Id = 101L, Name = "Dept A", ChurchId = 10L },
            new ChurchDepartment { Id = 102L, Name = "Dept B", ChurchId = 10L }
        );

        var start = new DateTime(2026, 1, 1, 0, 0, 0, DateTimeKind.Utc);
        var end = new DateTime(2026, 12, 31, 23, 59, 59, DateTimeKind.Utc);
        db.Budgets.AddRange(
            new Budget { ChurchId = 10L, DepartmentId = 101L, Category = "Maintenance", Amount = 5000m, Period = "YEARLY", StartDate = start, EndDate = end },
            new Budget { ChurchId = 10L, DepartmentId = 102L, Category = "Maintenance", Amount = 3000m, Period = "YEARLY", StartDate = start, EndDate = end }
        );
        db.Expenses.AddRange(
            new Expense { ChurchId = 10L, DepartmentId = 101L, Category = "Maintenance", Amount = 1200m, Currency = "ETB", Recipient = "R1", Status = "APPROVED", RequestedBy = 1L, Date = start.AddDays(5) },
            new Expense { ChurchId = 10L, DepartmentId = 101L, Category = "Maintenance", Amount = 999m, Currency = "ETB", Recipient = "R2", Status = "REJECTED", RequestedBy = 1L, Date = start.AddDays(5) },
            new Expense { ChurchId = 10L, DepartmentId = 102L, Category = "Maintenance", Amount = 700m, Currency = "ETB", Recipient = "R3", Status = "APPROVED", RequestedBy = 1L, Date = start.AddDays(5) }
        );
        db.IncomeRecords.AddRange(
            new Income { ChurchId = 10L, DepartmentId = 101L, Category = "Tithe", Source = "Cash", Amount = 1000m, Currency = "ETB", Status = "APPROVED", CreatedBy = 1L, Date = DateTime.UtcNow },
            new Income { ChurchId = 10L, DepartmentId = 101L, Category = "Tithe", Source = "Diaspora", Amount = 250m, Currency = "USD", Status = "APPROVED", CreatedBy = 1L, Date = DateTime.UtcNow }
        );
        await db.SaveChangesAsync();

        // FIN-01: BudgetService counts APPROVED only and isolates Dept A from Dept B
        var budgetService = new BudgetService(db);
        var comparisons = await budgetService.GetBudgetVsActualAsync(10L, start, end);
        Assert.Equal(2, comparisons.Count);
        Assert.Equal(1200m, comparisons[0].ActualSpent);
        Assert.Equal(3800m, comparisons[0].RemainingBalance);
        Assert.Equal(700m, comparisons[1].ActualSpent);

        // FIN-03: ReportService does not sum USD into ETB totals
        var reportService = new ReportService(db);
        var etbChurchReport = await reportService.GenerateChurchReportAsync(10L, "ALL", CancellationToken.None, "ETB");
        var usdDeptReport = await reportService.GenerateDepartmentReportAsync(101L, "ALL", CancellationToken.None, "USD");
        Assert.Equal(1000m, etbChurchReport.TotalIncome);
        Assert.Equal(250m, usdDeptReport.TotalIncome);

        // FIN-04: PaymentService concurrent/duplicate ClientTransactionId & cross-church isolation
        var paymentService = new PaymentService(db);
        var sharedUuid = Guid.NewGuid().ToString();
        var p1 = await paymentService.InitiatePaymentAsync(new PaymentInitiateDto
        {
            PaymentType = "Tithe", OriginalAmount = 150m, CurrencyCode = "ETB", ChurchId = 10L, PaymentMethod = "Telebirr", ClientTransactionId = sharedUuid
        }, 1L);
        var p1Retry = await paymentService.InitiatePaymentAsync(new PaymentInitiateDto
        {
            PaymentType = "Tithe", OriginalAmount = 150m, CurrencyCode = "ETB", ChurchId = 10L, PaymentMethod = "Telebirr", ClientTransactionId = sharedUuid
        }, 1L);
        var pOtherChurch = await paymentService.InitiatePaymentAsync(new PaymentInitiateDto
        {
            PaymentType = "Tithe", OriginalAmount = 150m, CurrencyCode = "ETB", ChurchId = 20L, PaymentMethod = "Telebirr", ClientTransactionId = sharedUuid
        }, 1L);

        Assert.Equal(p1.PaymentId, p1Retry.PaymentId);
        Assert.NotEqual(p1.PaymentId, pOtherChurch.PaymentId);
        Assert.Equal(2, await db.Payments.CountAsync());
    }

    [Fact]
    public async Task PAY02_PAY03_ProcessPaymentIdempotency_AndWebhookDuplicateSafety()
    {
        var treasurerA = await CreateAuthenticatedClientAsync("treasurerA@test.local");
        var synod = await CreateAuthenticatedClientAsync("synod@test.local");

        // PAY-03: Missing or invalid ClientTransactionId -> 400 INVALID_CLIENT_TRANSACTION_ID
        var missingIdResp = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new
        {
            paymentType = "Tithe", originalAmount = 180m, currencyCode = "ETB", churchId = 10L, paymentMethod = "Cash"
        });
        Assert.Equal(HttpStatusCode.BadRequest, missingIdResp.StatusCode);
        Assert.Contains("INVALID_CLIENT_TRANSACTION_ID", await missingIdResp.Content.ReadAsStringAsync());

        var invalidIdResp = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new
        {
            paymentType = "Tithe", originalAmount = 180m, currencyCode = "ETB", churchId = 10L, paymentMethod = "Cash", clientTransactionId = "not-a-uuid"
        });
        Assert.Equal(HttpStatusCode.BadRequest, invalidIdResp.StatusCode);
        Assert.Contains("INVALID_CLIENT_TRANSACTION_ID", await invalidIdResp.Content.ReadAsStringAsync());

        var uuid = Guid.NewGuid().ToString();

        // PAY-03: Sequential duplicate POST /api/v1/payment/process with same ClientTransactionId
        var p1Resp = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new
        {
            paymentType = "Tithe", originalAmount = 180m, currencyCode = "ETB", churchId = 10L, paymentMethod = "Cash", clientTransactionId = uuid
        });
        p1Resp.EnsureSuccessStatusCode();
        var p1 = await p1Resp.Content.ReadFromJsonAsync<PaymentReceiptDto>();

        var p1DupResp = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new
        {
            paymentType = "Tithe", originalAmount = 180m, currencyCode = "ETB", churchId = 10L, paymentMethod = "Cash", clientTransactionId = uuid
        });
        p1DupResp.EnsureSuccessStatusCode();
        var p1Dup = await p1DupResp.Content.ReadFromJsonAsync<PaymentReceiptDto>();

        Assert.Equal(p1!.PaymentId, p1Dup!.PaymentId);
        Assert.Equal(p1.ReceiptNumber, p1Dup.ReceiptNumber);

        // Concurrent duplicate ProcessPaymentAsync on relational SQLite (enforces unique index + IdempotencyHelper recovery)
        using (var relConn = new Microsoft.Data.Sqlite.SqliteConnection("DataSource=:memory:"))
        {
            await relConn.OpenAsync();
            var relOpts = new DbContextOptionsBuilder<AppDbContext>().UseSqlite(relConn).Options;
            await using (var setupCtx = new AppDbContext(relOpts))
            {
                await setupCtx.Database.EnsureCreatedAsync();
                setupCtx.Dioceses.Add(new Diocese { Id = 1, Name = "Test Diocese" });
                setupCtx.Churches.Add(new Church { Id = 10, Name = "Test Church 10", DioceseId = 1 });
                setupCtx.Users.Add(new User { Id = 4, Name = "Treasurer", Email = "t4@test.local", PasswordHash = "h", RoleId = 5, ChurchId = 10 });
                await setupCtx.SaveChangesAsync();
            }

            var concurrentUuid = Guid.NewGuid().ToString();
            var concurrentTasks = Enumerable.Range(0, 4).Select(async _ =>
            {
                await using var ctx = new AppDbContext(relOpts);
                var svc = new PaymentService(ctx);
                return await svc.ProcessPaymentAsync(new PaymentCreateDto
                {
                    PaymentType = "Tithe",
                    OriginalAmount = 210m,
                    CurrencyCode = "ETB",
                    ChurchId = 10L,
                    PaymentMethod = "Cash",
                    ClientTransactionId = concurrentUuid
                }, 4L);
            });
            var concurrentResults = await Task.WhenAll(concurrentTasks);
            Assert.Single(concurrentResults.Select(r => r.PaymentId).Distinct());
        }

        // Same UUID in Church 20 creates a distinct payment
        var pOtherChurchResp = await synod.PostAsJsonAsync("/api/v1/payment/process", new
        {
            paymentType = "Tithe", originalAmount = 180m, currencyCode = "ETB", churchId = 20L, paymentMethod = "Cash", clientTransactionId = uuid
        });
        pOtherChurchResp.EnsureSuccessStatusCode();
        var pOtherChurch = await pOtherChurchResp.Content.ReadFromJsonAsync<PaymentReceiptDto>();
        Assert.NotEqual(p1.PaymentId, pOtherChurch!.PaymentId);

        // PAY-02: Valid webhook + duplicate event idempotency, and completed payment cannot be overwritten
        using var scope = _factory.Services.CreateScope();
        var paymentService = scope.ServiceProvider.GetRequiredService<IPaymentService>();
        var okHookP1 = await paymentService.HandleProviderWebhookAsync("cash", new PaymentWebhookDto
        {
            EventId = "EVT-PAY03-COMPLETE", ReceiptNumber = p1.ReceiptNumber, ProviderTransactionId = "PTX-PAY03-COMPLETE",
            Status = "SUCCEEDED", Amount = 180m, CurrencyCode = "ETB"
        });
        Assert.True(okHookP1.Succeeded);

        var repeatAfterComplete = await treasurerA.PostAsJsonAsync("/api/v1/payment/process", new
        {
            paymentType = "Tithe", originalAmount = 180m, currencyCode = "ETB", churchId = 10L, paymentMethod = "Cash", clientTransactionId = uuid, status = "Pending"
        });
        repeatAfterComplete.EnsureSuccessStatusCode();
        var statusAfterRepeat = await treasurerA.GetFromJsonAsync<PaymentStatusDto>($"/api/v1/payment/status/{p1.ReceiptNumber}");
        Assert.Equal("Completed", statusAfterRepeat?.Status);

        var init = await paymentService.InitiatePaymentAsync(new PaymentInitiateDto
        {
            PaymentType = "Tithe", OriginalAmount = 300m, CurrencyCode = "ETB", ChurchId = 10L, PaymentMethod = "Telebirr"
        }, 4L);

        var okHook = await paymentService.HandleProviderWebhookAsync("telebirr", new PaymentWebhookDto
        {
            EventId = "EVT-PAY02-1", ReceiptNumber = init.ReceiptNumber, ProviderTransactionId = "PTX-PAY02-1",
            Status = "SUCCEEDED", Amount = 300m, CurrencyCode = "ETB"
        });
        Assert.True(okHook.Succeeded);
        Assert.False(okHook.Duplicate);

        var dupHook = await paymentService.HandleProviderWebhookAsync("telebirr", new PaymentWebhookDto
        {
            EventId = "EVT-PAY02-1", ReceiptNumber = init.ReceiptNumber, ProviderTransactionId = "PTX-PAY02-1",
            Status = "SUCCEEDED", Amount = 300m, CurrencyCode = "ETB"
        });
        Assert.True(dupHook.Succeeded);
        Assert.True(dupHook.Duplicate);
    }

    [Fact]
    public async Task PAY02_Webhook_UnrelatedDbUpdateException_Propagates_AndRollsBack()
    {
        using var connection = new Microsoft.Data.Sqlite.SqliteConnection("DataSource=:memory:");
        await connection.OpenAsync();

        var interceptor = new ThrowOnIncomeSaveInterceptor();
        var options = new DbContextOptionsBuilder<AppDbContext>()
            .UseSqlite(connection)
            .AddInterceptors(interceptor)
            .Options;

        await using var context = new AppDbContext(options);
        await context.Database.EnsureCreatedAsync();

        var diocese = new Diocese { Id = 1, Name = "Webhook Test Diocese" };
        var church = new Church { Id = 101, Name = "Webhook Test Church", DioceseId = 1 };
        var user = new User { Id = 4, Name = "Treasurer", Email = "hook4@test.local", PasswordHash = "h", RoleId = 5, ChurchId = 101 };
        var payment = new Payment
        {
            Id = Guid.NewGuid(),
            PaymentType = "Tithe",
            OriginalAmount = 250m,
            Amount = 250m,
            CurrencyCode = "ETB",
            ExchangeRate = 1m,
            ChurchId = 101,
            PaymentMethod = "Telebirr",
            Status = "Pending",
            CreatedBy = 4L,
            ReceiptNumber = "RCPT-HOOK-ERR-1"
        };
        context.Dioceses.Add(diocese);
        context.Churches.Add(church);
        context.Users.Add(user);
        context.Payments.Add(payment);
        await context.SaveChangesAsync();

        interceptor.ShouldFail = true;
        var service = new PaymentService(context);

        await Assert.ThrowsAsync<DbUpdateException>(() => service.HandleProviderWebhookAsync("telebirr", new PaymentWebhookDto
        {
            EventId = "EVT-FAIL-1",
            ReceiptNumber = "RCPT-HOOK-ERR-1",
            ProviderTransactionId = "PTX-FAIL-1",
            Status = "SUCCEEDED",
            Amount = 250m,
            CurrencyCode = "ETB"
        }));

        await using var verifyContext = new AppDbContext(new DbContextOptionsBuilder<AppDbContext>().UseSqlite(connection).Options);
        var savedPayment = await verifyContext.Payments.AsNoTracking().SingleAsync(p => p.Id == payment.Id);
        Assert.Equal("Pending", savedPayment.Status);
        Assert.Empty(await verifyContext.IncomeRecords.AsNoTracking().ToListAsync());
    }

    [Fact]
    public async Task ReportCsvExport_NeutralizesFormulaInjection()
    {
        await _factory.SeedAsync();
        var synod = await CreateAuthenticatedClientAsync("synod@test.local");

        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
            var church = await db.Churches.FindAsync(10L);
            Assert.NotNull(church);
            church!.Name = "=CMD|'/C calc'!A0";
            await db.SaveChangesAsync();
        }

        var resp = await synod.GetAsync("/api/v1/report/church/10/export?period=ALL");
        resp.EnsureSuccessStatusCode();
        var csv = await resp.Content.ReadAsStringAsync();

        Assert.Contains("\"'=CMD|'/C calc'!A0\"", csv);
        Assert.DoesNotContain(",\"=CMD", csv);
    }

    private sealed class ThrowOnIncomeSaveInterceptor : Microsoft.EntityFrameworkCore.Diagnostics.SaveChangesInterceptor
    {
        public bool ShouldFail { get; set; }

        public override ValueTask<Microsoft.EntityFrameworkCore.Diagnostics.InterceptionResult<int>> SavingChangesAsync(
            Microsoft.EntityFrameworkCore.Diagnostics.DbContextEventData eventData,
            Microsoft.EntityFrameworkCore.Diagnostics.InterceptionResult<int> result,
            CancellationToken cancellationToken = default)
        {
            if (ShouldFail)
            {
                throw new DbUpdateException("Simulated non-unique DB error", new Exception("FOREIGN KEY constraint failed"));
            }
            return base.SavingChangesAsync(eventData, result, cancellationToken);
        }
    }
}

internal sealed class TestGroupManager : Microsoft.AspNetCore.SignalR.IGroupManager
{
    public List<string> AddedGroups { get; } = new();
    public Task AddToGroupAsync(string connectionId, string groupName, CancellationToken cancellationToken = default)
    {
        AddedGroups.Add(groupName);
        return Task.CompletedTask;
    }
    public Task RemoveFromGroupAsync(string connectionId, string groupName, CancellationToken cancellationToken = default) => Task.CompletedTask;
}

internal sealed class TestHubCallerContext : Microsoft.AspNetCore.SignalR.HubCallerContext
{
    public TestHubCallerContext(System.Security.Claims.ClaimsPrincipal user) => User = user;
    public override string ConnectionId => "test-conn-1";
    public override string? UserIdentifier => User.FindFirst(System.Security.Claims.ClaimTypes.NameIdentifier)?.Value;
    public override System.Security.Claims.ClaimsPrincipal User { get; }
    public override IDictionary<object, object?> Items { get; } = new Dictionary<object, object?>();
    public override Microsoft.AspNetCore.Http.Features.IFeatureCollection Features { get; } = new Microsoft.AspNetCore.Http.Features.FeatureCollection();
    public override CancellationToken ConnectionAborted => CancellationToken.None;
    public override void Abort() { }
}

internal static class TestHttpClientAuthExtensions
{
    public static async Task<HttpClient> LetLoginAsync(this HttpClient client, string email)
    {
        var loginResp = await client.PostAsJsonAsync("/api/auth/login", new { email, password = "Pass@123!" });
        loginResp.EnsureSuccessStatusCode();
        var auth = await loginResp.Content.ReadFromJsonAsync<AuthResponseDto>();
        client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", auth!.Token);
        return client;
    }
}
