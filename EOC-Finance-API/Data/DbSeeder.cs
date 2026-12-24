using EOC.Finance.API.Models;
using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Data;

public static class DbSeeder
{
    public static async Task SeedDevelopmentDataAsync(
        AppDbContext db,
        IPasswordHasher<User> hasher,
        IConfiguration config)
    {
        if (!db.Database.IsRelational())
        {
            return;
        }

        if (await db.Dioceses.AnyAsync() || await db.Users.AnyAsync())
        {
            return;
        }

        // 1. Dioceses with Assigned Bishops (2 clean dioceses)
        var addisDiocese = new Diocese
        {
            Name = "Addis Ababa Diocese",
            BishopName = "Abune Melketsedek",
            Description = "Archdiocese of Addis Ababa"
        };
        var bahirDarDiocese = new Diocese
        {
            Name = "Bahir Dar Diocese",
            BishopName = "Abune Abraham",
            Description = "West Gojjam & Bahir Dar Diocese"
        };
        db.Dioceses.AddRange(addisDiocese, bahirDarDiocese);
        await db.SaveChangesAsync();

        // 2. Intermediate Units (Wereda Betekihinet)
        var boleUnit = new IntermediateUnit
        {
            Name = "Bole Wereda Betekihinet",
            DioceseId = addisDiocese.Id,
            AdministratorName = "Keshi Dawit",
            Description = "Bole Sub-Diocese Administrative Unit",
            Status = "ACTIVE"
        };
        var bahirDarUnit = new IntermediateUnit
        {
            Name = "Bahir Dar Wereda Betekihinet",
            DioceseId = bahirDarDiocese.Id,
            AdministratorName = "Keshi Girma",
            Description = "Bahir Dar Administrative Unit",
            Status = "ACTIVE"
        };
        db.IntermediateUnits.AddRange(boleUnit, bahirDarUnit);
        await db.SaveChangesAsync();

        // 3. Churches (distinct Ethiopian Orthodox names)
        var boleMedhanealem = new Church
        {
            Name = "Bole Medhanealem",
            Location = "Bole, Addis Ababa",
            Latitude = 8.9974,
            Longitude = 38.7868,
            DioceseId = addisDiocese.Id,
            IntermediateUnitId = boleUnit.Id,
            Status = "ACTIVE"
        };
        var stGeorgeBahirDar = new Church
        {
            Name = "St. George Bahir Dar",
            Location = "Bahir Dar, Amhara",
            Latitude = 11.5936,
            Longitude = 37.3908,
            DioceseId = bahirDarDiocese.Id,
            IntermediateUnitId = bahirDarUnit.Id,
            Status = "ACTIVE"
        };
        db.Churches.AddRange(boleMedhanealem, stGeorgeBahirDar);
        await db.SaveChangesAsync();

        // 4. Church Departments
        var sundaySchoolDept = new ChurchDepartment
        {
            Name = "Senbet Timihirt Bet",
            ChurchId = boleMedhanealem.Id,
            ManagerName = "Dn. Yosef",
            Description = "Sunday School & Youth Ministry",
            Status = "ACTIVE"
        };
        var choirDept = new ChurchDepartment
        {
            Name = "Mezmur Choir",
            ChurchId = stGeorgeBahirDar.Id,
            ManagerName = "Zemari Solomon",
            Description = "Parish Liturgical Choir",
            Status = "ACTIVE"
        };
        db.ChurchDepartments.AddRange(sundaySchoolDept, choirDept);
        await db.SaveChangesAsync();

        // 5. Users (all 7 roles + assigned Bishops, password: 123456)
        var synodEmail = (config["SeedAdmin:Email"]?.Trim() is { Length: > 0 } cfgEmail ? cfgEmail : "abune@eoc.et").ToLowerInvariant();
        var synodName = config["SeedAdmin:Name"]?.Trim() is { Length: > 0 } cfgName ? cfgName : "Abune Mathias";
        var defaultPassword = config["SeedAdmin:Password"] is { Length: >= 6 } cfgPass ? cfgPass : "123456";

        User MakeUser(string name, string email, long roleId, long? dioceseId = null, long? unitId = null, long? churchId = null, long? deptId = null)
        {
            var u = new User
            {
                Name = name,
                Email = email.ToLowerInvariant(),
                RoleId = roleId,
                DioceseId = dioceseId,
                IntermediateUnitId = unitId,
                ChurchId = churchId,
                DepartmentId = deptId,
                IsActive = true,
                MustSetPassword = false
            };
            u.PasswordHash = hasher.HashPassword(u, defaultPassword);
            return u;
        }

        var synodAdmin = MakeUser(synodName, synodEmail, 1);
        var bishopAddis = MakeUser("Abune Melketsedek", "bishop.aa@eoc.et", 2, dioceseId: addisDiocese.Id);
        var bishopBahirDar = MakeUser("Abune Abraham", "bishop.bd@eoc.et", 2, dioceseId: bahirDarDiocese.Id);
        var weredaAdmin = MakeUser("Keshi Dawit", "wereda@eoc.et", 8, dioceseId: addisDiocese.Id, unitId: boleUnit.Id);
        var churchAdmin = MakeUser("Aleka Tekle", "church@eoc.et", 3, dioceseId: addisDiocese.Id, unitId: boleUnit.Id, churchId: boleMedhanealem.Id);
        var treasurer = MakeUser("Dn. Kidane", "treasurer@eoc.et", 4, dioceseId: addisDiocese.Id, unitId: boleUnit.Id, churchId: boleMedhanealem.Id);
        var auditor = MakeUser("Memhir Berhanu", "auditor@eoc.et", 5, dioceseId: addisDiocese.Id, unitId: boleUnit.Id, churchId: boleMedhanealem.Id);
        var member = MakeUser("Selamawit Tadesse", "member@eoc.et", 7, dioceseId: addisDiocese.Id, churchId: boleMedhanealem.Id);

        db.Users.AddRange(
            synodAdmin,
            bishopAddis,
            bishopBahirDar,
            weredaAdmin,
            churchAdmin,
            treasurer,
            auditor,
            member);
        await db.SaveChangesAsync();

        var now = DateTime.UtcNow;

        // 6. Currency Rates (Birr / ETB only)
        db.CurrencyRates.AddRange(
            new CurrencyRate { CurrencyCode = "ETB", RateToEtb = 1.0000m, Source = "SERVER_AUTHORIZED", IsActive = true, LastUpdated = now }
        );

        // 7. Income Records (APPROVED, SUBMITTED, DRAFT, REJECTED)
        db.IncomeRecords.AddRange(
            new Income
            {
                Amount = 45000m,
                Currency = "ETB",
                OriginalAmount = 45000m,
                OriginalCurrency = "ETB",
                Source = "Sunday Liturgy Offering",
                Category = "Offering",
                Date = now.AddDays(-5),
                Status = "APPROVED",
                ChurchId = boleMedhanealem.Id,
                DepartmentId = sundaySchoolDept.Id,
                CreatedBy = treasurer.Id,
                ApprovedBy = auditor.Id,
                Description = "Weekly Sunday service offering",
                PaymentMethod = "Cash"
            },
            new Income
            {
                Amount = 25000m,
                Currency = "ETB",
                OriginalAmount = 25000m,
                OriginalCurrency = "ETB",
                Source = "Asrat (Tithe) Collection",
                Category = "Tithe",
                Date = now.AddDays(-2),
                Status = "SUBMITTED",
                ChurchId = boleMedhanealem.Id,
                DepartmentId = choirDept.Id,
                CreatedBy = treasurer.Id,
                Description = "Pending controller approval",
                PaymentMethod = "Bank Transfer"
            },
            new Income
            {
                Amount = 12000m,
                Currency = "ETB",
                OriginalAmount = 12000m,
                OriginalCurrency = "ETB",
                Source = "Youth Bible Study Contribution",
                Category = "Donation",
                Date = now.AddDays(-1),
                Status = "DRAFT",
                ChurchId = boleMedhanealem.Id,
                DepartmentId = sundaySchoolDept.Id,
                CreatedBy = treasurer.Id,
                Description = "Draft entry awaiting receipt verification",
                PaymentMethod = "Cash"
            },
            new Income
            {
                Amount = 8000m,
                Currency = "ETB",
                OriginalAmount = 8000m,
                OriginalCurrency = "ETB",
                Source = "Duplicate Cash Entry",
                Category = "Offering",
                Date = now.AddDays(-4),
                Status = "REJECTED",
                ChurchId = boleMedhanealem.Id,
                CreatedBy = treasurer.Id,
                ApprovedBy = auditor.Id,
                Description = "Returned for missing bank deposit slip",
                PaymentMethod = "Cash"
            },
            new Income
            {
                Amount = 60000m,
                Currency = "ETB",
                OriginalAmount = 60000m,
                OriginalCurrency = "ETB",
                Source = "Feast Day Donation",
                Category = "Donation",
                Date = now.AddDays(-3),
                Status = "APPROVED",
                ChurchId = stGeorgeBahirDar.Id,
                DepartmentId = choirDept.Id,
                CreatedBy = synodAdmin.Id,
                ApprovedBy = bishopBahirDar.Id,
                Description = "Regional feast day contribution",
                PaymentMethod = "Telebirr"
            });

        // 8. Expenses (APPROVED, SUBMITTED, DRAFT, REJECTED)
        db.Expenses.AddRange(
            new Expense
            {
                Amount = 12000m,
                Currency = "ETB",
                Recipient = "Clergy & Deacons Stipend",
                Category = "Salary",
                Date = now.AddDays(-4),
                Status = "APPROVED",
                ChurchId = boleMedhanealem.Id,
                DepartmentId = sundaySchoolDept.Id,
                RequestedBy = treasurer.Id,
                ApprovedBy = auditor.Id,
                Description = "Monthly parish servant stipend",
                PaymentMethod = "Bank Transfer"
            },
            new Expense
            {
                Amount = 8500m,
                Currency = "ETB",
                Recipient = "Church Maintenance & Incense",
                Category = "Maintenance",
                Date = now.AddDays(-1),
                Status = "SUBMITTED",
                ChurchId = boleMedhanealem.Id,
                RequestedBy = treasurer.Id,
                Description = "Sanctuary supplies and repair (Pending)",
                PaymentMethod = "Cash"
            },
            new Expense
            {
                Amount = 4200m,
                Currency = "ETB",
                Recipient = "Sunday School Books",
                Category = "Projects",
                Date = now,
                Status = "DRAFT",
                ChurchId = boleMedhanealem.Id,
                DepartmentId = sundaySchoolDept.Id,
                RequestedBy = treasurer.Id,
                Description = "Draft request for youth textbooks",
                PaymentMethod = "Cash"
            },
            new Expense
            {
                Amount = 15000m,
                Currency = "ETB",
                Recipient = "Unverified Contractor Quote",
                Category = "Maintenance",
                Date = now.AddDays(-3),
                Status = "REJECTED",
                ChurchId = boleMedhanealem.Id,
                RequestedBy = treasurer.Id,
                ApprovedBy = auditor.Id,
                RejectionReason = "Requires three vendor quotations",
                Description = "Roof repair quote",
                PaymentMethod = "Bank Transfer"
            });

        // 9. Member Contributions (APPROVED, SUBMITTED, REJECTED)
        db.MemberContributions.AddRange(
            new MemberContribution
            {
                ChurchId = boleMedhanealem.Id,
                MemberId = member.Id,
                Amount = 1500m,
                Currency = "ETB",
                Category = "Tithe",
                Date = now.AddDays(-6),
                Status = "APPROVED",
                CreatedBy = treasurer.Id,
                ApprovedBy = auditor.Id,
                Notes = "Monthly Asrat"
            },
            new MemberContribution
            {
                ChurchId = boleMedhanealem.Id,
                MemberId = member.Id,
                Amount = 500m,
                Currency = "ETB",
                Category = "Charity",
                Date = now.AddDays(-1),
                Status = "SUBMITTED",
                CreatedBy = member.Id,
                Notes = "Holiday charity offering (Pending)"
            },
            new MemberContribution
            {
                ChurchId = boleMedhanealem.Id,
                MemberId = member.Id,
                Amount = 300m,
                Currency = "ETB",
                Category = "BuildingFund",
                Date = now.AddDays(-5),
                Status = "REJECTED",
                CreatedBy = member.Id,
                ApprovedBy = auditor.Id,
                RejectionReason = "Unmatched transfer reference",
                Notes = "Resubmit with receipt"
            });

        // 10. Budgets
        db.Budgets.AddRange(
            new Budget
            {
                ChurchId = boleMedhanealem.Id,
                DepartmentId = sundaySchoolDept.Id,
                Category = "Education & Youth",
                Amount = 30000m,
                Period = "MONTHLY",
                StartDate = new DateTime(now.Year, now.Month, 1, 0, 0, 0, DateTimeKind.Utc),
                EndDate = new DateTime(now.Year, now.Month, 1, 0, 0, 0, DateTimeKind.Utc).AddMonths(1).AddDays(-1)
            },
            new Budget
            {
                ChurchId = boleMedhanealem.Id,
                Category = "Maintenance",
                Amount = 50000m,
                Period = "MONTHLY",
                StartDate = new DateTime(now.Year, now.Month, 1, 0, 0, 0, DateTimeKind.Utc),
                EndDate = new DateTime(now.Year, now.Month, 1, 0, 0, 0, DateTimeKind.Utc).AddMonths(1).AddDays(-1)
            });

        // 11. Payments (Completed + Pending)
        db.Payments.AddRange(
            new Payment
            {
                PaymentType = "Tithe",
                Amount = 2500m,
                OriginalAmount = 2500m,
                CurrencyCode = "ETB",
                ExchangeRate = 1.0000m,
                PaymentDate = now.AddDays(-2),
                ChurchId = boleMedhanealem.Id,
                MemberId = member.Id,
                PaymentMethod = "Telebirr",
                ReferenceNumber = "TB-2026-0001",
                Status = "Completed",
                ReceiptNumber = "RCP-EOC-1001",
                VerifiedAtUtc = now.AddDays(-2),
                CreatedBy = member.Id
            },
            new Payment
            {
                PaymentType = "BuildingFund",
                Amount = 12500m,
                OriginalAmount = 12500m,
                CurrencyCode = "ETB",
                ExchangeRate = 1.0000m,
                PaymentDate = now.AddHours(-6),
                ChurchId = boleMedhanealem.Id,
                MemberId = member.Id,
                PaymentMethod = "BankTransfer",
                ReferenceNumber = "CBE-2026-0042",
                Status = "Pending",
                ReceiptNumber = "RCP-EOC-1002",
                CreatedBy = treasurer.Id
            });

        // 12. Donors & Church Assets
        db.Donors.AddRange(
            new Donor
            {
                Name = "Ato Dawit Bekele",
                Email = "dawit.bekele@example.et",
                Phone = "+251911223344",
                TotalDonatedAmount = 25000m,
                FirstDonationDate = now.AddMonths(-6),
                LastDonationDate = now.AddDays(-5),
                ChurchId = boleMedhanealem.Id,
                DonorTier = "Gold"
            },
            new Donor
            {
                Name = "Anonymous",
                IsAnonymous = true,
                TotalDonatedAmount = 10000m,
                FirstDonationDate = now.AddMonths(-2),
                LastDonationDate = now.AddDays(-1),
                ChurchId = boleMedhanealem.Id,
                DonorTier = "Silver"
            });

        db.ChurchAssets.AddRange(
            new ChurchAsset
            {
                ChurchId = boleMedhanealem.Id,
                AssetType = "Building",
                Name = "Parish Assembly Hall",
                Description = "Main Sebeka Gubae meeting hall",
                PurchaseValue = 2500000m,
                CurrentEstimatedValue = 3200000m,
                AcquisitionDate = now.AddYears(-5),
                Status = "ACTIVE"
            },
            new ChurchAsset
            {
                ChurchId = boleMedhanealem.Id,
                AssetType = "Equipment",
                Name = "Liturgical Sound System",
                Description = "Outdoor & sanctuary PA equipment",
                PurchaseValue = 180000m,
                CurrentEstimatedValue = 145000m,
                AcquisitionDate = now.AddYears(-2),
                Status = "ACTIVE"
            });

        // 13. Notifications & Audit Logs
        db.Notifications.AddRange(
            new Notification
            {
                UserId = auditor.Id,
                ChurchId = boleMedhanealem.Id,
                Title = "Pending Approvals",
                Message = "2 transactions (Asrat collection & maintenance expense) await controller approval.",
                Type = "EXPENSE_APPROVAL",
                IsRead = false,
                CreatedAt = now.AddHours(-2)
            },
            new Notification
            {
                UserId = bishopAddis.Id,
                Title = "Diocese Monthly Summary",
                Message = "Addis Ababa Diocese financial summary is ready for review.",
                Type = "REMINDER",
                IsRead = false,
                CreatedAt = now.AddHours(-4)
            });

        db.AuditLogs.AddRange(
            new AuditLog
            {
                UserId = synodAdmin.Id,
                Action = "SYSTEM_SEED",
                TableName = "Users",
                Details = "Initialized clean Ethiopian Orthodox hierarchy, bishops, and workflow samples",
                Timestamp = now.AddDays(-6)
            },
            new AuditLog
            {
                UserId = auditor.Id,
                Action = "INCOME_APPROVED",
                TableName = "IncomeRecords",
                Details = "Approved Sunday Liturgy Offering (45,000 ETB)",
                Timestamp = now.AddDays(-5)
            });

        await db.SaveChangesAsync();
    }
}
