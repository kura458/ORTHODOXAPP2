using System.Security.Claims;
using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using EOC.Finance.API.Services;
using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Xunit;

namespace EOC.Finance.API.Tests;

public class HierarchicalAccessAndPasswordResetTests
{
    private static AppDbContext CreateInMemoryDb(string dbName)
    {
        var options = new DbContextOptionsBuilder<AppDbContext>()
            .UseInMemoryDatabase(dbName)
            .Options;
        return new AppDbContext(options);
    }

    private static ClaimsPrincipal BuildPrincipal(
        long userId,
        string role,
        long orgId,
        string orgType,
        long? dioceseId = null,
        long? intermediateUnitId = null,
        long? churchId = null)
    {
        var claims = new List<Claim>
        {
            new(ClaimTypes.NameIdentifier, userId.ToString()),
            new(ClaimTypes.Role, role),
            new("OrganizationId", orgId.ToString()),
            new("OrganizationType", orgType)
        };
        if (dioceseId.HasValue) claims.Add(new("DioceseId", dioceseId.Value.ToString()));
        if (intermediateUnitId.HasValue) claims.Add(new("IntermediateUnitId", intermediateUnitId.Value.ToString()));
        if (churchId.HasValue) claims.Add(new("ChurchId", churchId.Value.ToString()));
        return new ClaimsPrincipal(new ClaimsIdentity(claims, "TestAuth"));
    }

    private static async Task<(Organization patriarchate, Organization diocese1, Organization diocese2, Organization woreda1, Organization woreda2, Organization church1, Organization church2, Organization church3)> SeedFourLevelTreeAsync(AppDbContext db)
    {
        var patriarchate = new Organization { Id = 1, Name = "EOTC Patriarchate", OrganizationType = OrganizationTypes.Patriarchate };
        var diocese1 = new Organization { Id = 2, Name = "Addis Ababa Diocese", OrganizationType = OrganizationTypes.Diocese, ParentOrganizationId = 1, LegacyDioceseId = 1 };
        var diocese2 = new Organization { Id = 3, Name = "Bahir Dar Diocese", OrganizationType = OrganizationTypes.Diocese, ParentOrganizationId = 1, LegacyDioceseId = 2 };
        var woreda1 = new Organization { Id = 4, Name = "Bole Woreda", OrganizationType = OrganizationTypes.Woreda, ParentOrganizationId = 2, LegacyIntermediateUnitId = 1 };
        var woreda2 = new Organization { Id = 5, Name = "Yeka Woreda", OrganizationType = OrganizationTypes.Woreda, ParentOrganizationId = 2, LegacyIntermediateUnitId = 2 };
        var church1 = new Organization { Id = 6, Name = "Bole Medhanealem", OrganizationType = OrganizationTypes.LocalChurch, ParentOrganizationId = 4, LegacyChurchId = 1 };
        var church2 = new Organization { Id = 7, Name = "Yeka Michael", OrganizationType = OrganizationTypes.LocalChurch, ParentOrganizationId = 5, LegacyChurchId = 2 };
        var church3 = new Organization { Id = 8, Name = "Bahir Dar St. George", OrganizationType = OrganizationTypes.LocalChurch, ParentOrganizationId = 3, LegacyChurchId = 3 };

        db.Organizations.AddRange(patriarchate, diocese1, diocese2, woreda1, woreda2, church1, church2, church3);
        db.Dioceses.AddRange(
            new Diocese { Id = 1, Name = "Addis Ababa Diocese" },
            new Diocese { Id = 2, Name = "Bahir Dar Diocese" });
        db.Churches.AddRange(
            new Church { Id = 1, Name = "Bole Medhanealem", DioceseId = 1, IntermediateUnitId = 1 },
            new Church { Id = 2, Name = "Yeka Michael", DioceseId = 1, IntermediateUnitId = 2 },
            new Church { Id = 3, Name = "Bahir Dar St. George", DioceseId = 2 });
        await db.SaveChangesAsync();

        return (patriarchate, diocese1, diocese2, woreda1, woreda2, church1, church2, church3);
    }

    [Fact]
    public void OrganizationTypes_ContainsStrictlyFourLevels_NoIntermediateUnit()
    {
        Assert.Equal(4, OrganizationTypes.OrderedLevels.Count);
        Assert.Equal(new[] { "PATRIARCHATE", "DIOCESE", "WOREDA", "LOCAL_CHURCH" }, OrganizationTypes.OrderedLevels);
        Assert.False(OrganizationTypes.IsValid("INTERMEDIATE_UNIT"));
    }

    [Fact]
    public async Task HierarchicalScope_EnforcesStrictFourLevelAccess()
    {
        await using var db = CreateInMemoryDb(nameof(HierarchicalScope_EnforcesStrictFourLevelAccess));
        var (p, d1, d2, w1, w2, c1, c2, c3) = await SeedFourLevelTreeAsync(db);
        var scopeService = new ChurchScopeService(db);

        var patriarchateAdmin = BuildPrincipal(10, AppRoles.Admin, p.Id, OrganizationTypes.Patriarchate);
        var diocese1Admin = BuildPrincipal(11, AppRoles.Admin, d1.Id, OrganizationTypes.Diocese, dioceseId: 1);
        var woreda1Admin = BuildPrincipal(12, AppRoles.Admin, w1.Id, OrganizationTypes.Woreda, dioceseId: 1, intermediateUnitId: 1);
        var church1Admin = BuildPrincipal(13, AppRoles.Admin, c1.Id, OrganizationTypes.LocalChurch, dioceseId: 1, intermediateUnitId: 1, churchId: 1);

        // Patriarchate Admin sees all 4 levels and passes IsPatriarchateStaff
        Assert.True(scopeService.IsPatriarchateStaff(patriarchateAdmin));
        foreach (var orgId in new[] { p.Id, d1.Id, d2.Id, w1.Id, w2.Id, c1.Id, c2.Id, c3.Id })
        {
            Assert.True(await scopeService.CanAccessOrganizationAsync(patriarchateAdmin, orgId));
        }

        // Diocese Admin sees own Diocese + its Woredas & Churches, NOT Diocese 2 or Patriarchate, and is NOT Patriarchate staff
        Assert.False(scopeService.IsPatriarchateStaff(diocese1Admin));
        Assert.True(scopeService.IsDioceseOrPatriarchateStaff(diocese1Admin));
        Assert.True(await scopeService.CanAccessOrganizationAsync(diocese1Admin, d1.Id));
        Assert.True(await scopeService.CanAccessOrganizationAsync(diocese1Admin, w1.Id));
        Assert.True(await scopeService.CanAccessOrganizationAsync(diocese1Admin, c1.Id));
        Assert.False(await scopeService.CanAccessOrganizationAsync(diocese1Admin, d2.Id));
        Assert.False(await scopeService.CanAccessOrganizationAsync(diocese1Admin, c3.Id));
        Assert.False(await scopeService.CanAccessOrganizationAsync(diocese1Admin, p.Id));

        // Woreda Admin sees own Woreda + its Church, NOT other Woreda, Diocese, or Patriarchate
        Assert.False(scopeService.IsPatriarchateStaff(woreda1Admin));
        Assert.False(scopeService.IsDioceseOrPatriarchateStaff(woreda1Admin));
        Assert.True(await scopeService.CanAccessOrganizationAsync(woreda1Admin, w1.Id));
        Assert.True(await scopeService.CanAccessOrganizationAsync(woreda1Admin, c1.Id));
        Assert.False(await scopeService.CanAccessOrganizationAsync(woreda1Admin, w2.Id));
        Assert.False(await scopeService.CanAccessOrganizationAsync(woreda1Admin, c2.Id));
        Assert.False(await scopeService.CanAccessOrganizationAsync(woreda1Admin, d1.Id));

        // Local Church Admin sees ONLY own Church
        Assert.False(scopeService.IsPatriarchateStaff(church1Admin));
        Assert.True(await scopeService.CanAccessOrganizationAsync(church1Admin, c1.Id));
        Assert.False(await scopeService.CanAccessOrganizationAsync(church1Admin, c2.Id));
        Assert.False(await scopeService.CanAccessOrganizationAsync(church1Admin, w1.Id));
        Assert.False(await scopeService.CanAccessOrganizationAsync(church1Admin, d1.Id));
    }

    [Fact]
    public async Task WoredaAdmin_PasswordReset_IsStrictlyScopedToOwnWoredaAndChildChurches()
    {
        await using var db = CreateInMemoryDb(nameof(WoredaAdmin_PasswordReset_IsStrictlyScopedToOwnWoredaAndChildChurches));
        var (_, d1, d2, w1, w2, c1, c2, c3) = await SeedFourLevelTreeAsync(db);

        var config = new ConfigurationBuilder().AddInMemoryCollection().Build();
        var hasher = new PasswordHasher<User>();
        var authService = new AuthService(db, config, hasher);

        var woreda1Cashier = new User { Id = 101, Name = "W1 Cashier", Email = "w1c@eoc.et", PasswordHash = "x", RoleId = 2, OrganizationId = w1.Id, DioceseId = 1, IntermediateUnitId = 1 };
        var church1Member = new User { Id = 102, Name = "C1 Member", Email = "c1m@eoc.et", PasswordHash = "x", RoleId = 4, OrganizationId = c1.Id, DioceseId = 1, IntermediateUnitId = 1, ChurchId = 1 };
        var otherWoredaUser = new User { Id = 103, Name = "W2 Cashier", Email = "w2c@eoc.et", PasswordHash = "x", RoleId = 2, OrganizationId = w2.Id, DioceseId = 1, IntermediateUnitId = 2 };
        var otherWoredaChurchUser = new User { Id = 104, Name = "C2 Member", Email = "c2m@eoc.et", PasswordHash = "x", RoleId = 4, OrganizationId = c2.Id, DioceseId = 1, IntermediateUnitId = 2, ChurchId = 2 };
        var otherDioceseChurchUser = new User { Id = 105, Name = "C3 Member", Email = "c3m@eoc.et", PasswordHash = "x", RoleId = 4, OrganizationId = c3.Id, DioceseId = 2, ChurchId = 3 };
        var dioceseAdminUser = new User { Id = 106, Name = "D1 Admin", Email = "d1a@eoc.et", PasswordHash = "x", RoleId = 1, OrganizationId = d1.Id, DioceseId = 1 };

        db.Users.AddRange(woreda1Cashier, church1Member, otherWoredaUser, otherWoredaChurchUser, otherDioceseChurchUser, dioceseAdminUser);
        await db.SaveChangesAsync();

        var woreda1AdminScope = new UserScope(
            UserId: 99,
            Role: AppRoles.Admin,
            ChurchId: null,
            DioceseId: 1,
            IntermediateUnitId: 1,
            DepartmentId: null,
            OrganizationId: w1.Id,
            OrganizationType: OrganizationTypes.Woreda);

        // Allowed: own Woreda staff & child Local Church user
        var ok1 = await authService.AdminResetPasswordAsync(woreda1Cashier.Id, "123456", woreda1AdminScope);
        Assert.True(ok1.Succeeded);
        var ok2 = await authService.AdminResetPasswordAsync(church1Member.Id, "123456", woreda1AdminScope);
        Assert.True(ok2.Succeeded);

        // Denied (403): other Woreda, other Woreda's Church, other Diocese's Church, Diocese Admin
        var deny1 = await authService.AdminResetPasswordAsync(otherWoredaUser.Id, "123456", woreda1AdminScope);
        Assert.False(deny1.Succeeded);
        Assert.Equal(403, deny1.StatusCode);

        var deny2 = await authService.AdminResetPasswordAsync(otherWoredaChurchUser.Id, "123456", woreda1AdminScope);
        Assert.False(deny2.Succeeded);
        Assert.Equal(403, deny2.StatusCode);

        var deny3 = await authService.AdminResetPasswordAsync(otherDioceseChurchUser.Id, "123456", woreda1AdminScope);
        Assert.False(deny3.Succeeded);
        Assert.Equal(403, deny3.StatusCode);

        var deny4 = await authService.AdminResetPasswordAsync(dioceseAdminUser.Id, "123456", woreda1AdminScope);
        Assert.False(deny4.Succeeded);
        Assert.Equal(403, deny4.StatusCode);
    }
}
