
using Microsoft.AspNetCore.Identity;
using EOC.Finance.API.Models;
using Microsoft.EntityFrameworkCore;
using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.IdentityModel.Tokens;
using System.Text;
using System.Security.Claims;
using EOC.Finance.API.Data;
using EOC.Finance.API.Services;
using EOC.Finance.API.Hubs;
using EOC.Finance.API.Middleware;
using EOC.Finance.API.Workers;

var builder = WebApplication.CreateBuilder(args);

// Add services to the container.
builder.Services.AddControllers();
builder.Services.AddEndpointsApiExplorer();
builder.Services.AddSwaggerGen();

// Configure DB Connection
builder.Services.AddDbContext<AppDbContext>(options =>
    options.UseSqlServer(builder.Configuration.GetConnectionString("DefaultConnection")));
builder.Services.AddScoped<IPasswordHasher<User>, PasswordHasher<User>>();  

// Register all 17 Ecclesiastical Services
builder.Services.AddScoped<IAuthService, AuthService>();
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
});

// Register Authorization & Configure Day 3 Role-Based & Fallback Policies
builder.Services.AddAuthorization(options =>
{
    options.AddPolicy("ChurchAdminPolicy", policy => policy.RequireRole("CHURCH_ADMIN", "SYNOD_ADMIN"));
    options.AddPolicy("TreasurerPolicy", policy => policy.RequireRole("TREASURER", "CHURCH_ADMIN", "SYNOD_ADMIN"));
    options.AddPolicy("ApproverPolicy", policy => policy.RequireRole("APPROVER", "DIOCESE_ADMIN", "SYNOD_ADMIN"));
    options.AddPolicy("AuditorPolicy", policy => policy.RequireRole("AUDITOR", "CHURCH_ADMIN", "DIOCESE_ADMIN", "SYNOD_ADMIN"));

    // Fallback policy: Require authentication for all endpoints by default
    options.FallbackPolicy = new Microsoft.AspNetCore.Authorization.AuthorizationPolicyBuilder()
        .RequireAuthenticatedUser()
        .Build();
});

var app = builder.Build();

// Configure the HTTP request pipeline.
if (app.Environment.IsDevelopment())
{
    app.UseSwagger();
    app.UseSwaggerUI();
}

app.UseHttpsRedirection();

// Custom database-backed Logging Middleware
app.UseMiddleware<LoggingMiddleware>();

app.UseAuthentication();
app.UseAuthorization();

// Route Controllers and SignalR Hubs
app.MapControllers();
app.MapHub<LiveDashboardHub>("/liveDashboardHub");

app.Run();
