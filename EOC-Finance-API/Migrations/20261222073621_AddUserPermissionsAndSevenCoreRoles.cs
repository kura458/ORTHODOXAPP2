using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace EOCFinanceAPI.Migrations
{
    /// <inheritdoc />
    public partial class AddUserPermissionsAndSevenCoreRoles : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.CreateTable(
                name: "UserPermissions",
                columns: table => new
                {
                    Id = table.Column<long>(type: "bigint", nullable: false)
                        .Annotation("SqlServer:Identity", "1, 1"),
                    UserId = table.Column<long>(type: "bigint", nullable: false),
                    Permission = table.Column<string>(type: "nvarchar(64)", maxLength: 64, nullable: false),
                    IsGranted = table.Column<bool>(type: "bit", nullable: false),
                    GrantedByUserId = table.Column<long>(type: "bigint", nullable: true),
                    UpdatedAtUtc = table.Column<DateTime>(type: "datetime2", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_UserPermissions", x => x.Id);
                    table.ForeignKey(
                        name: "FK_UserPermissions_Users_UserId",
                        column: x => x.UserId,
                        principalTable: "Users",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                });

            migrationBuilder.CreateIndex(
                name: "IX_UserPermissions_UserId_Permission",
                table: "UserPermissions",
                columns: new[] { "UserId", "Permission" },
                unique: true);

            // Migrate legacy roles to the 7 core roles + explicit permissions without deleting role records:
            // - Legacy APPROVER (RoleId = 5) -> FINANCIAL_CONTROLLER (5) + APPROVE_TRANSACTIONS, REJECT_TRANSACTIONS
            // - Legacy AUDITOR (RoleId = 6) -> FINANCIAL_CONTROLLER (5) + AUDIT_FINANCES, VIEW_AUDIT_LOGS
            // - Legacy DEPARTMENT_MANAGER (RoleId = 9) -> CHURCH_ADMIN (3) + MANAGE_DEPARTMENTS (preserving DepartmentId scope)
            migrationBuilder.Sql(@"
                INSERT INTO UserPermissions (UserId, Permission, IsGranted, UpdatedAtUtc)
                SELECT Id, 'APPROVE_TRANSACTIONS', 1, CURRENT_TIMESTAMP
                FROM Users u
                WHERE u.RoleId = 5
                  AND NOT EXISTS (SELECT 1 FROM UserPermissions p WHERE p.UserId = u.Id AND p.Permission = 'APPROVE_TRANSACTIONS');

                INSERT INTO UserPermissions (UserId, Permission, IsGranted, UpdatedAtUtc)
                SELECT Id, 'REJECT_TRANSACTIONS', 1, CURRENT_TIMESTAMP
                FROM Users u
                WHERE u.RoleId = 5
                  AND NOT EXISTS (SELECT 1 FROM UserPermissions p WHERE p.UserId = u.Id AND p.Permission = 'REJECT_TRANSACTIONS');

                INSERT INTO UserPermissions (UserId, Permission, IsGranted, UpdatedAtUtc)
                SELECT Id, 'AUDIT_FINANCES', 1, CURRENT_TIMESTAMP
                FROM Users u
                WHERE u.RoleId = 6
                  AND NOT EXISTS (SELECT 1 FROM UserPermissions p WHERE p.UserId = u.Id AND p.Permission = 'AUDIT_FINANCES');

                INSERT INTO UserPermissions (UserId, Permission, IsGranted, UpdatedAtUtc)
                SELECT Id, 'VIEW_AUDIT_LOGS', 1, CURRENT_TIMESTAMP
                FROM Users u
                WHERE u.RoleId = 6
                  AND NOT EXISTS (SELECT 1 FROM UserPermissions p WHERE p.UserId = u.Id AND p.Permission = 'VIEW_AUDIT_LOGS');

                UPDATE Users SET RoleId = 5 WHERE RoleId = 6;

                INSERT INTO UserPermissions (UserId, Permission, IsGranted, UpdatedAtUtc)
                SELECT Id, 'MANAGE_DEPARTMENTS', 1, CURRENT_TIMESTAMP
                FROM Users u
                WHERE u.RoleId = 9
                  AND NOT EXISTS (SELECT 1 FROM UserPermissions p WHERE p.UserId = u.Id AND p.Permission = 'MANAGE_DEPARTMENTS');

                UPDATE Users SET RoleId = 3 WHERE RoleId = 9;
            ");
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropTable(
                name: "UserPermissions");
        }
    }
}
