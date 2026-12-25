using Microsoft.EntityFrameworkCore;
using EOC.Finance.API.Models;

namespace EOC.Finance.API.Data
{
    public class AppDbContext : DbContext
    {
        public AppDbContext(DbContextOptions<AppDbContext> options) : base(options) { }

        public DbSet<User> Users { get; set; }
        public DbSet<UserPermission> UserPermissions { get; set; }
        public DbSet<PasswordResetChallenge> PasswordResetChallenges { get; set; }
        public DbSet<Organization> Organizations { get; set; }
        public DbSet<Diocese> Dioceses { get; set; }
        public DbSet<IntermediateUnit> IntermediateUnits { get; set; }
        public DbSet<Church> Churches { get; set; }
        public DbSet<ChurchDepartment> ChurchDepartments { get; set; }
        public DbSet<Income> IncomeRecords { get; set; }
        public DbSet<Expense> Expenses { get; set; }
        public DbSet<MemberContribution> MemberContributions { get; set; }
        public DbSet<AuditLog> AuditLogs { get; set; }
        public DbSet<Payment> Payments { get; set; }
        public DbSet<CurrencyRate> CurrencyRates { get; set; }
        public DbSet<Budget> Budgets { get; set; }
        public DbSet<Document> Documents { get; set; }
        public DbSet<ChurchAsset> ChurchAssets { get; set; }
        public DbSet<Notification> Notifications { get; set; }
        public DbSet<Donor> Donors { get; set; }
        public DbSet<SystemLog> SystemLogs { get; set; }
        public DbSet<LoginHistory> LoginHistory { get; set; }

        protected override void OnModelCreating(ModelBuilder modelBuilder)
        {
            base.OnModelCreating(modelBuilder);

            // Configure SQL Server specific constraints
            modelBuilder.Entity<User>()
                .HasIndex(u => u.Email)
                .IsUnique();

            modelBuilder.Entity<UserPermission>()
                .HasIndex(p => new { p.UserId, p.Permission })
                .IsUnique();

            modelBuilder.Entity<UserPermission>()
                .HasOne(p => p.User)
                .WithMany()
                .HasForeignKey(p => p.UserId)
                .OnDelete(DeleteBehavior.Cascade);

            // Set up unified 4-level Organization hierarchy (Patriarchate -> Diocese -> Woreda -> LocalChurch)
            modelBuilder.Entity<Organization>()
                .HasOne(o => o.ParentOrganization)
                .WithMany(o => o.Children)
                .HasForeignKey(o => o.ParentOrganizationId)
                .OnDelete(DeleteBehavior.Restrict);

            modelBuilder.Entity<Organization>()
                .HasIndex(o => new { o.OrganizationType, o.ParentOrganizationId });

            modelBuilder.Entity<User>()
                .HasOne(u => u.Organization)
                .WithMany()
                .HasForeignKey(u => u.OrganizationId)
                .OnDelete(DeleteBehavior.NoAction);

            // Legacy hierarchy tables retained for non-destructive migration compatibility
            modelBuilder.Entity<IntermediateUnit>()
                .HasOne(u => u.Diocese)
                .WithMany()
                .HasForeignKey(u => u.DioceseId)
                .OnDelete(DeleteBehavior.Restrict);

            modelBuilder.Entity<Church>()
                .HasOne<Diocese>()
                .WithMany()
                .HasForeignKey(c => c.DioceseId);

            modelBuilder.Entity<Church>()
                .HasOne(c => c.IntermediateUnit)
                .WithMany()
                .HasForeignKey(c => c.IntermediateUnitId)
                .OnDelete(DeleteBehavior.SetNull);

            modelBuilder.Entity<ChurchDepartment>()
                .HasOne(d => d.Church)
                .WithMany()
                .HasForeignKey(d => d.ChurchId)
                .OnDelete(DeleteBehavior.Cascade);

            modelBuilder.Entity<Income>()
                .HasOne(i => i.Department)
                .WithMany()
                .HasForeignKey(i => i.DepartmentId)
                .OnDelete(DeleteBehavior.NoAction);

            modelBuilder.Entity<Expense>()
                .HasOne(e => e.Department)
                .WithMany()
                .HasForeignKey(e => e.DepartmentId)
                .OnDelete(DeleteBehavior.NoAction);

            modelBuilder.Entity<Budget>()
                .HasOne(b => b.Department)
                .WithMany()
                .HasForeignKey(b => b.DepartmentId)
                .OnDelete(DeleteBehavior.NoAction);

            // Enforce idempotency key uniqueness per church when ClientTransactionId is provided
            modelBuilder.Entity<Income>()
                .HasIndex(i => new { i.ChurchId, i.ClientTransactionId })
                .IsUnique()
                .HasFilter("[ClientTransactionId] IS NOT NULL");

            modelBuilder.Entity<Expense>()
                .HasIndex(e => new { e.ChurchId, e.ClientTransactionId })
                .IsUnique()
                .HasFilter("[ClientTransactionId] IS NOT NULL");

            modelBuilder.Entity<MemberContribution>()
                .HasOne(c => c.Member)
                .WithMany()
                .HasForeignKey(c => c.MemberId)
                .OnDelete(DeleteBehavior.NoAction);

            modelBuilder.Entity<MemberContribution>()
                .HasIndex(c => new { c.ChurchId, c.ClientTransactionId })
                .IsUnique()
                .HasFilter("[ClientTransactionId] IS NOT NULL");

            modelBuilder.Entity<PasswordResetChallenge>()
                .HasIndex(c => new { c.Email, c.IsUsed });

            modelBuilder.Entity<Payment>()
                .HasIndex(p => new { p.ChurchId, p.ReferenceNumber })
                .IsUnique()
                .HasFilter("[ReferenceNumber] IS NOT NULL");

            modelBuilder.Entity<Payment>()
                .HasIndex(p => new { p.ChurchId, p.ClientTransactionId })
                .IsUnique()
                .HasFilter("[ClientTransactionId] IS NOT NULL");

            modelBuilder.Entity<Payment>()
                .HasIndex(p => p.ProviderEventId)
                .IsUnique()
                .HasFilter("[ProviderEventId] IS NOT NULL");

            modelBuilder.Entity<Payment>()
                .HasIndex(p => p.ProviderTransactionId)
                .IsUnique()
                .HasFilter("[ProviderTransactionId] IS NOT NULL");
        }
    }
}
