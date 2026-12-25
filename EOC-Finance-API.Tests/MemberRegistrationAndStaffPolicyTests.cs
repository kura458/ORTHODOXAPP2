using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.DTOs;
using EOC.Finance.API.Models;
using EOC.Finance.API.Services;
using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Xunit;

namespace EOC.Finance.API.Tests;

public class MemberRegistrationAndStaffPolicyTests
{
    private static AppDbContext CreateInMemoryDb(string name)
    {
        var opts = new DbContextOptionsBuilder<AppDbContext>()
            .UseInMemoryDatabase(name)
            .Options;
        return new AppDbContext(opts);
    }

    private static async Task<(Organization patriarchate, Organization diocese1, Organization woreda1, Organization church1, Organization church2)> SeedHierarchyAsync(AppDbContext db)
    {
        var p = new Organization { Id = 1, Name = "Patriarchate", OrganizationType = OrganizationTypes.Patriarchate };
        var d1 = new Organization { Id = 2, Name = "Addis Diocese", OrganizationType = OrganizationTypes.Diocese, ParentOrganizationId = 1, LegacyDioceseId = 1 };
        var d2 = new Organization { Id = 3, Name = "Bahir Dar Diocese", OrganizationType = OrganizationTypes.Diocese, ParentOrganizationId = 1, LegacyDioceseId = 2 };
        var w1 = new Organization { Id = 4, Name = "Bole Woreda", OrganizationType = OrganizationTypes.Woreda, ParentOrganizationId = 2, LegacyIntermediateUnitId = 1 };
        var c1 = new Organization { Id = 5, Name = "Bole Medhanealem", OrganizationType = OrganizationTypes.LocalChurch, ParentOrganizationId = 4, LegacyChurchId = 1 };
        var c2 = new Organization { Id = 6, Name = "St. George Bahir Dar", OrganizationType = OrganizationTypes.LocalChurch, ParentOrganizationId = 3, LegacyChurchId = 2 };

        db.Organizations.AddRange(p, d1, d2, w1, c1, c2);
        db.Dioceses.AddRange(
            new Diocese { Id = 1, Name = "Addis Diocese" },
            new Diocese { Id = 2, Name = "Bahir Dar Diocese" });
        db.IntermediateUnits.Add(new IntermediateUnit { Id = 1, Name = "Bole Woreda", DioceseId = 1 });
        db.Churches.AddRange(
            new Church { Id = 1, Name = "Bole Medhanealem", DioceseId = 1, IntermediateUnitId = 1, Status = "ACTIVE" },
            new Church { Id = 2, Name = "St. George Bahir Dar", DioceseId = 2, Status = "ACTIVE" });
        await db.SaveChangesAsync();
        return (p, d1, w1, c1, c2);
    }

    [Fact]
    public async Task MemberSelfRegistration_OtpVerification_PendingLoginBlocked_AndStaffApproval_WorksEndToEnd()
    {
        await using var db = CreateInMemoryDb(nameof(MemberSelfRegistration_OtpVerification_PendingLoginBlocked_AndStaffApproval_WorksEndToEnd));
        var (_, _, _, c1, _) = await SeedHierarchyAsync(db);
        var config = new ConfigurationBuilder()
            .AddInMemoryCollection(new Dictionary<string, string?>
            {
                ["Jwt:Key"] = "ThisIsATestSecretKeyWithMoreThan32BytesLength!",
                ["Jwt:Issuer"] = "test-issuer",
                ["Jwt:Audience"] = "test-audience"
            })
            .Build();
        var auth = new AuthService(db, config, new PasswordHasher<User>());

        // 1. Public self-registration creates MEMBER directly in PENDING_VERIFICATION (no OTP required)
        var reg = await auth.RegisterMemberAsync(new MemberRegisterDto
        {
            FullName = "Abebe Kebede",
            Phone = "0911223344",
            Address = "Bole, Addis Ababa",
            ChurchId = 1,
            Password = "Password123",
            ConfirmPassword = "Password123"
        }, isDevelopment: true);

        Assert.True(reg.Succeeded);
        Assert.NotNull(reg.Response);
        Assert.Equal("PENDING_VERIFICATION", reg.Response!.VerificationStatus);

        var createdUser = await db.Users.FirstAsync(u => u.Id == reg.Response.UserId);
        Assert.Equal(4L, createdUser.RoleId); // Strictly MEMBER
        Assert.False(createdUser.IsActive);
        Assert.Equal(1L, createdUser.DioceseId); // Derived from Church 1
        Assert.Equal(1L, createdUser.IntermediateUnitId); // Derived from Church 1

        // 2. Duplicate phone rejected with 409
        var dup = await auth.RegisterMemberAsync(new MemberRegisterDto
        {
            FullName = "Duplicate Phone",
            Phone = "0911223344",
            Address = "Bole",
            ChurchId = 1,
            Password = "Password123",
            ConfirmPassword = "Password123"
        }, isDevelopment: true);
        Assert.False(dup.Succeeded);
        Assert.Equal(409, dup.StatusCode);

        // 3. Login blocked while PENDING_VERIFICATION
        var loginPendingApproval = await auth.LoginDetailedAsync("0911223344", "Password123");
        Assert.False(loginPendingApproval.Succeeded);
        Assert.Equal(403, loginPendingApproval.StatusCode);

        // 6. Unauthorized Church 2 Admin cannot approve Church 1 member
        var church2Admin = new UserScope(99, AppRoles.Admin, ChurchId: 2, DioceseId: 2, OrganizationId: 6, OrganizationType: OrganizationTypes.LocalChurch);
        var denyCrossChurch = await auth.ApproveMemberAsync(createdUser.Id, church2Admin);
        Assert.False(denyCrossChurch.Succeeded);
        Assert.Equal(403, denyCrossChurch.StatusCode);

        // 7. Authorized Church 1 Admin sees pending member and approves
        var church1Admin = new UserScope(50, AppRoles.Admin, ChurchId: 1, DioceseId: 1, IntermediateUnitId: 1, OrganizationId: c1.Id, OrganizationType: OrganizationTypes.LocalChurch);
        var pendingList = await auth.GetPendingMembersAsync(church1Admin);
        Assert.Single(pendingList);
        Assert.Equal(createdUser.Id, pendingList[0].Id);

        var approve = await auth.ApproveMemberAsync(createdUser.Id, church1Admin);
        Assert.True(approve.Succeeded);

        // 8. Login now succeeds and returns MEMBER role
        var loginOk = await auth.LoginDetailedAsync("0911223344", "Password123");
        Assert.True(loginOk.Succeeded);
        Assert.Equal(AppRoles.Member, loginOk.Response!.User.RoleName);
    }

    [Fact]
    public async Task MemberRejection_BlocksLogin_AndRequiresReason()
    {
        await using var db = CreateInMemoryDb(nameof(MemberRejection_BlocksLogin_AndRequiresReason));
        var (_, _, _, c1, _) = await SeedHierarchyAsync(db);
        var auth = new AuthService(db, new ConfigurationBuilder().Build(), new PasswordHasher<User>());

        var reg = await auth.RegisterMemberAsync(new MemberRegisterDto
        {
            FullName = "Tigist Tesfaye",
            Phone = "0922334455",
            Address = "Bole",
            ChurchId = 1,
            Password = "Password123",
            ConfirmPassword = "Password123"
        }, isDevelopment: true);

        var church1Admin = new UserScope(50, AppRoles.Admin, ChurchId: 1, DioceseId: 1, OrganizationId: c1.Id, OrganizationType: OrganizationTypes.LocalChurch);
        var noReason = await auth.RejectMemberAsync(reg.Response!.UserId, "   ", church1Admin);
        Assert.False(noReason.Succeeded);
        Assert.Equal(400, noReason.StatusCode);

        var rejected = await auth.RejectMemberAsync(reg.Response.UserId, "Unknown parishioner", church1Admin);
        Assert.True(rejected.Succeeded);

        var loginRejected = await auth.LoginDetailedAsync("0922334455", "Password123");
        Assert.False(loginRejected.Succeeded);
        Assert.Equal(403, loginRejected.StatusCode);
    }

    [Fact]
    public async Task StaffAccountCreation_EnforcesScope_RoleEscalation_AndDuplicatePhone()
    {
        await using var db = CreateInMemoryDb(nameof(StaffAccountCreation_EnforcesScope_RoleEscalation_AndDuplicatePhone));
        var (_, _, _, c1, _) = await SeedHierarchyAsync(db);
        var auth = new AuthService(db, new ConfigurationBuilder().Build(), new PasswordHasher<User>());

        var church1Admin = new UserScope(50, AppRoles.Admin, ChurchId: 1, DioceseId: 1, IntermediateUnitId: 1, OrganizationId: c1.Id, OrganizationType: OrganizationTypes.LocalChurch);
        var cashierScope = new UserScope(51, AppRoles.Cashier, ChurchId: 1, DioceseId: 1, IntermediateUnitId: 1, OrganizationId: c1.Id, OrganizationType: OrganizationTypes.LocalChurch);

        // Cashier cannot create any account (403)
        var cashierAttempt = await auth.CreateManagedAccountAsync(new CreateAccountDto
        {
            Name = "Unauthorized",
            Email = "unauth@eoc.et",
            RoleId = 2,
            ChurchId = 1
        }, cashierScope);
        Assert.False(cashierAttempt.Succeeded);
        Assert.Equal(403, cashierAttempt.StatusCode);

        // Local Church Admin cannot promote/create another ADMIN (403)
        var escalationAttempt = await auth.CreateManagedAccountAsync(new CreateAccountDto
        {
            Name = "Rogue Admin",
            Email = "rogue@eoc.et",
            RoleId = 1,
            ChurchId = 1
        }, church1Admin);
        Assert.False(escalationAttempt.Succeeded);
        Assert.Equal(403, escalationAttempt.StatusCode);

        // Local Church Admin cannot create staff in Church 2 (403)
        var crossChurchAttempt = await auth.CreateManagedAccountAsync(new CreateAccountDto
        {
            Name = "Other Church Cashier",
            Email = "other@eoc.et",
            RoleId = 2,
            ChurchId = 2
        }, church1Admin);
        Assert.False(crossChurchAttempt.Succeeded);
        Assert.Equal(403, crossChurchAttempt.StatusCode);

        // Authorized Local Church Admin creates Cashier in Church 1 (200)
        var validCashier = await auth.CreateManagedAccountAsync(new CreateAccountDto
        {
            Name = "Valid Cashier",
            Email = "cashier1@eoc.et",
            Phone = "0933445566",
            RoleId = 2,
            ChurchId = 1
        }, church1Admin);
        Assert.True(validCashier.Succeeded);

        // Duplicate phone blocked (409)
        var dupPhone = await auth.CreateManagedAccountAsync(new CreateAccountDto
        {
            Name = "Dup Phone Cashier",
            Email = "cashier2@eoc.et",
            Phone = "0933445566",
            RoleId = 2,
            ChurchId = 1
        }, church1Admin);
        Assert.False(dupPhone.Succeeded);
        Assert.Equal(409, dupPhone.StatusCode);
    }
}
