
using Microsoft.AspNetCore.Identity;
using EOC.Finance.API.Models;
using Microsoft.EntityFrameworkCore;
using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.IdentityModel.Tokens;
using System.Text;
using System.Security.Claims;
using System.Threading.RateLimiting;
using Microsoft.AspNetCore.Diagnostics;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;
using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.Services;
using EOC.Finance.API.Hubs;
using EOC.Finance.API.Middleware;
using EOC.Finance.API.Validators;
using EOC.Finance.API.Workers;
using FluentValidation;

var builder = WebApplication.CreateBuilder(args);

// Add services to the container.
builder.Services.AddControllers(options =>
{
    options.Filters.Add<FluentValidationActionFilter>();
});
builder.Services.AddValidatorsFromAssemblyContaining<LoginDtoValidator>();
builder.Services.AddProblemDetails();
builder.Services.AddRateLimiter(options =>
{
    options.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
    var loginLimit = builder.Configuration.GetValue<int?>("RateLimiting:LoginPermitLimit") ?? 10;
    options.AddPolicy("login", httpContext =>
        RateLimitPartition.GetFixedWindowLimiter(
            partitionKey: httpContext.Connection.RemoteIpAddress?.ToString() ?? "unknown",
            factory: _ => new FixedWindowRateLimiterOptions
            {
                PermitLimit = loginLimit,
                Window = TimeSpan.FromMinutes(1),
                QueueLimit = 0
            }));
});
builder.Services.AddEndpointsApiExplorer();
builder.Services.AddSwaggerGen();

// Configure DB Connection
builder.Services.AddDbContext<AppDbContext>(options =>
    options.UseSqlServer(builder.Configuration.GetConnectionString("DefaultConnection")));
builder.Services.AddScoped<IPasswordHasher<User>, PasswordHasher<User>>();  

// Register all 17 Ecclesiastical Services
builder.Services.AddHttpClient();
builder.Services.AddScoped<IEmailSender, SmtpEmailSender>();
builder.Services.AddScoped<IAuthService, AuthService>();
builder.Services.AddScoped<IGatewaySignatureService, GatewaySignatureService>();
builder.Services.AddScoped<IPaymentGatewayRouter, HttpPaymentGatewayRouter>();
builder.Services.AddScoped<IPaymentService, PaymentService>();
builder.Services.AddScoped<IAdvancedAnalyticsService, AdvancedAnalyticsService>();
builder.Services.AddScoped<IAdvancedSecurityService, AdvancedSecurityService>();
builder.Services.AddScoped<IApprovalWorkflowService, ApprovalWorkflowService>();
builder.Services.AddScoped<IAssetService, AssetService>();
builder.Services.AddScoped<IBackupService, BackupService>();
builder.Services.AddScoped<IBudgetService, BudgetService>();
builder.Services.AddScoped<ICurrencyService, CurrencyService>();
builder.Services.AddScoped<IDocumentService, DocumentService>();
builder.Services.AddScoped<IDonorService, DonorService>();
builder.Services.AddScoped<ILegalComplianceService, LegalComplianceService>();
builder.Services.AddScoped<INotificationService, NotificationService>();
builder.Services.AddScoped<IReceiptService, ReceiptService>();
builder.Services.AddScoped<IReportService, ReportService>();
builder.Services.AddScoped<ISmartAnalyticsService, SmartAnalyticsService>();
builder.Services.AddScoped<ISyncConflictService, SyncConflictService>();

builder.Services.AddScoped<IChurchScopeService, ChurchScopeService>();
builder.Services.AddScoped<IPermissionService, PermissionService>();
builder.Services.AddSingleton<BackgroundLogService>();
builder.Services.AddSingleton<IBackgroundLogQueue>(sp => sp.GetRequiredService<BackgroundLogService>());
builder.Services.AddHostedService(sp => sp.GetRequiredService<BackgroundLogService>());

// Register Live SignalR Hubs
builder.Services.AddSignalR();

// Register Background Backup Workers
builder.Services.AddHostedService<DailyBackupWorker>();


// Configure JWT Authentication
var jwtKey = builder.Configuration["Jwt:Key"];
var jwtIssuer = builder.Configuration["Jwt:Issuer"];
var jwtAudience = builder.Configuration["Jwt:Audience"];

if (string.IsNullOrWhiteSpace(jwtKey) ||
    string.IsNullOrWhiteSpace(jwtIssuer) ||
    string.IsNullOrWhiteSpace(jwtAudience))
{
    throw new InvalidOperationException(
        "JWT Key, Issuer, and Audience must be configured.");
}

var key = Encoding.UTF8.GetBytes(jwtKey);

if (key.Length < 32)
{
    throw new InvalidOperationException(
        "JWT signing key must contain at least 32 bytes.");
}

if (builder.Environment.IsProduction())
{
    if (string.IsNullOrWhiteSpace(builder.Configuration.GetConnectionString("DefaultConnection")))
    {
        throw new InvalidOperationException(
            "Production ConnectionStrings:DefaultConnection must be supplied via environment variables or secret store.");
    }

    if (string.IsNullOrWhiteSpace(builder.Configuration["Backup:EncryptionKey"]))
    {
        throw new InvalidOperationException(
            "Production Backup:EncryptionKey must be supplied via environment variables or secret store.");
    }
}

builder.Services.AddAuthentication(options =>
{
    options.DefaultAuthenticateScheme =
        JwtBearerDefaults.AuthenticationScheme;

    options.DefaultChallengeScheme =
        JwtBearerDefaults.AuthenticationScheme;
})
.AddJwtBearer(options =>
{
    options.TokenValidationParameters =
        new TokenValidationParameters
        {
            ValidateIssuerSigningKey = true,
            IssuerSigningKey =
                new SymmetricSecurityKey(key),

            ValidateIssuer = true,
            ValidIssuer = jwtIssuer,

            ValidateAudience = true,
            ValidAudience = jwtAudience,

            ValidateLifetime = true,
            RequireExpirationTime = true,

            ClockSkew = TimeSpan.Zero,

            NameClaimType = ClaimTypes.Name,
            RoleClaimType = ClaimTypes.Role
        };

    options.Events = new JwtBearerEvents
    {
        OnTokenValidated = async context =>
        {
            var userIdStr = context.Principal?.FindFirstValue(ClaimTypes.NameIdentifier);
            var tokenVersionStr = context.Principal?.FindFirstValue("token_version");
            if (!long.TryParse(userIdStr, out var userId) || !int.TryParse(tokenVersionStr, out var tokenVersion))
            {
                return;
            }

            var db = context.HttpContext.RequestServices.GetRequiredService<AppDbContext>();
            var currentVersion = await db.Users
                .Where(u => u.Id == userId && u.IsActive)
                .Select(u => (int?)u.TokenVersion)
                .FirstOrDefaultAsync();

            if (!currentVersion.HasValue || currentVersion.Value != tokenVersion)
            {
                context.Fail("Session has been invalidated. Please sign in again.");
            }
        }
    };
});

// Register Authorization & Configure Role-Based & Fallback Policies
builder.Services.AddAuthorization(options =>
{
    options.AddPolicy("ChurchAdminPolicy", policy => policy.RequireRole(AppRoles.ChurchAdmin, AppRoles.SynodAdmin));
    options.AddPolicy("TreasurerPolicy", policy => policy.RequireRole(AppRoles.Treasurer, AppRoles.ChurchAdmin, AppRoles.SynodAdmin));
    options.AddPolicy("ApproverPolicy", policy => policy.RequireRole(AppRoles.FinancialController, AppRoles.ChurchAdmin, AppRoles.IntermediateUnitAdmin, AppRoles.DioceseAdmin, AppRoles.SynodAdmin));
    options.AddPolicy("AuditorPolicy", policy => policy.RequireRole(AppRoles.FinancialController, AppRoles.ChurchAdmin, AppRoles.IntermediateUnitAdmin, AppRoles.DioceseAdmin, AppRoles.SynodAdmin));
    options.AddPolicy("SynodCrossScopePolicy", policy => policy.RequireRole(AppRoles.SynodAdmin));

    // Fallback policy: Require authentication for all endpoints by default
    options.FallbackPolicy = new Microsoft.AspNetCore.Authorization.AuthorizationPolicyBuilder()
        .RequireAuthenticatedUser()
        .Build();
});

var app = builder.Build();

app.UseExceptionHandler(exceptionApp =>
{
    exceptionApp.Run(async context =>
    {
        context.Response.StatusCode = StatusCodes.Status500InternalServerError;
        context.Response.ContentType = "application/problem+json";

        var problem = new ProblemDetails
        {
            Status = StatusCodes.Status500InternalServerError,
            Title = "An unexpected error occurred.",
            Instance = context.Request.Path
        };
        problem.Extensions["traceId"] = context.TraceIdentifier;

        await context.Response.WriteAsJsonAsync(problem);
    });
});

// Configure the HTTP request pipeline.
if (app.Environment.IsDevelopment())
{
    app.UseSwagger();
    app.UseSwaggerUI();
}

if (!app.Environment.IsDevelopment())
{
    app.UseHttpsRedirection();
}

// Custom database-backed Logging Middleware
app.UseMiddleware<LoggingMiddleware>();

app.UseAuthentication();
app.UseRateLimiter();
app.UseAuthorization();

// Route Controllers and SignalR Hubs
app.MapControllers();
app.MapHub<LiveDashboardHub>("/liveDashboardHub");

// Seed clean Ethiopian Orthodox sample hierarchy, bishop/role accounts, and transactions in Development.
if (app.Environment.IsDevelopment())
{
    using var scope = app.Services.CreateScope();
    var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
    var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<User>>();
    await DbSeeder.SeedDevelopmentDataAsync(db, hasher, app.Configuration);
}

app.Run();

public partial class Program { }
