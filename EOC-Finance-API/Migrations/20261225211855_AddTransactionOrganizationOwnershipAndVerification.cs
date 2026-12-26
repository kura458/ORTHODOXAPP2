using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace EOCFinanceAPI.Migrations
{
    /// <inheritdoc />
    public partial class AddTransactionOrganizationOwnershipAndVerification : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropForeignKey(
                name: "FK_Expenses_Churches_ChurchId",
                table: "Expenses");

            migrationBuilder.DropForeignKey(
                name: "FK_IncomeRecords_Churches_ChurchId",
                table: "IncomeRecords");

            migrationBuilder.AlterColumn<long>(
                name: "ChurchId",
                table: "IncomeRecords",
                type: "bigint",
                nullable: true,
                oldClrType: typeof(long),
                oldType: "bigint");

            migrationBuilder.AlterColumn<long>(
                name: "ChurchId",
                table: "Expenses",
                type: "bigint",
                nullable: true,
                oldClrType: typeof(long),
                oldType: "bigint");

            migrationBuilder.CreateIndex(
                name: "IX_MemberContributions_OrganizationId",
                table: "MemberContributions",
                column: "OrganizationId");

            migrationBuilder.CreateIndex(
                name: "IX_MemberContributions_VerifiedBy",
                table: "MemberContributions",
                column: "VerifiedBy");

            migrationBuilder.CreateIndex(
                name: "IX_IncomeRecords_OrganizationId",
                table: "IncomeRecords",
                column: "OrganizationId");

            migrationBuilder.CreateIndex(
                name: "IX_IncomeRecords_VerifiedBy",
                table: "IncomeRecords",
                column: "VerifiedBy");

            migrationBuilder.CreateIndex(
                name: "IX_Expenses_OrganizationId",
                table: "Expenses",
                column: "OrganizationId");

            migrationBuilder.CreateIndex(
                name: "IX_Expenses_VerifiedBy",
                table: "Expenses",
                column: "VerifiedBy");

            migrationBuilder.AddForeignKey(
                name: "FK_Expenses_Churches_ChurchId",
                table: "Expenses",
                column: "ChurchId",
                principalTable: "Churches",
                principalColumn: "Id");

            migrationBuilder.AddForeignKey(
                name: "FK_Expenses_Organizations_OrganizationId",
                table: "Expenses",
                column: "OrganizationId",
                principalTable: "Organizations",
                principalColumn: "Id");

            migrationBuilder.AddForeignKey(
                name: "FK_Expenses_Users_VerifiedBy",
                table: "Expenses",
                column: "VerifiedBy",
                principalTable: "Users",
                principalColumn: "Id");

            migrationBuilder.AddForeignKey(
                name: "FK_IncomeRecords_Churches_ChurchId",
                table: "IncomeRecords",
                column: "ChurchId",
                principalTable: "Churches",
                principalColumn: "Id");

            migrationBuilder.AddForeignKey(
                name: "FK_IncomeRecords_Organizations_OrganizationId",
                table: "IncomeRecords",
                column: "OrganizationId",
                principalTable: "Organizations",
                principalColumn: "Id");

            migrationBuilder.AddForeignKey(
                name: "FK_IncomeRecords_Users_VerifiedBy",
                table: "IncomeRecords",
                column: "VerifiedBy",
                principalTable: "Users",
                principalColumn: "Id");

            migrationBuilder.AddForeignKey(
                name: "FK_MemberContributions_Organizations_OrganizationId",
                table: "MemberContributions",
                column: "OrganizationId",
                principalTable: "Organizations",
                principalColumn: "Id");

            migrationBuilder.AddForeignKey(
                name: "FK_MemberContributions_Users_VerifiedBy",
                table: "MemberContributions",
                column: "VerifiedBy",
                principalTable: "Users",
                principalColumn: "Id");

            migrationBuilder.Sql(@"
                UPDATE i
                SET i.OrganizationId = o.Id
                FROM dbo.IncomeRecords i
                INNER JOIN dbo.Organizations o ON o.LegacyChurchId = i.ChurchId AND o.OrganizationType = 'LOCAL_CHURCH'
                WHERE i.OrganizationId IS NULL AND i.ChurchId IS NOT NULL;

                UPDATE e
                SET e.OrganizationId = o.Id
                FROM dbo.Expenses e
                INNER JOIN dbo.Organizations o ON o.LegacyChurchId = e.ChurchId AND o.OrganizationType = 'LOCAL_CHURCH'
                WHERE e.OrganizationId IS NULL AND e.ChurchId IS NOT NULL;

                UPDATE c
                SET c.OrganizationId = o.Id
                FROM dbo.MemberContributions c
                INNER JOIN dbo.Organizations o ON o.LegacyChurchId = c.ChurchId AND o.OrganizationType = 'LOCAL_CHURCH'
                WHERE c.OrganizationId IS NULL;
            ");
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropForeignKey(
                name: "FK_Expenses_Churches_ChurchId",
                table: "Expenses");

            migrationBuilder.DropForeignKey(
                name: "FK_Expenses_Organizations_OrganizationId",
                table: "Expenses");

            migrationBuilder.DropForeignKey(
                name: "FK_Expenses_Users_VerifiedBy",
                table: "Expenses");

            migrationBuilder.DropForeignKey(
                name: "FK_IncomeRecords_Churches_ChurchId",
                table: "IncomeRecords");

            migrationBuilder.DropForeignKey(
                name: "FK_IncomeRecords_Organizations_OrganizationId",
                table: "IncomeRecords");

            migrationBuilder.DropForeignKey(
                name: "FK_IncomeRecords_Users_VerifiedBy",
                table: "IncomeRecords");

            migrationBuilder.DropForeignKey(
                name: "FK_MemberContributions_Organizations_OrganizationId",
                table: "MemberContributions");

            migrationBuilder.DropForeignKey(
                name: "FK_MemberContributions_Users_VerifiedBy",
                table: "MemberContributions");

            migrationBuilder.DropIndex(
                name: "IX_MemberContributions_OrganizationId",
                table: "MemberContributions");

            migrationBuilder.DropIndex(
                name: "IX_MemberContributions_VerifiedBy",
                table: "MemberContributions");

            migrationBuilder.DropIndex(
                name: "IX_IncomeRecords_OrganizationId",
                table: "IncomeRecords");

            migrationBuilder.DropIndex(
                name: "IX_IncomeRecords_VerifiedBy",
                table: "IncomeRecords");

            migrationBuilder.DropIndex(
                name: "IX_Expenses_OrganizationId",
                table: "Expenses");

            migrationBuilder.DropIndex(
                name: "IX_Expenses_VerifiedBy",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "OrganizationId",
                table: "MemberContributions");

            migrationBuilder.DropColumn(
                name: "VerifiedAtUtc",
                table: "MemberContributions");

            migrationBuilder.DropColumn(
                name: "VerifiedBy",
                table: "MemberContributions");

            migrationBuilder.DropColumn(
                name: "OrganizationId",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "VerifiedAtUtc",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "VerifiedBy",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "OrganizationId",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "VerifiedAtUtc",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "VerifiedBy",
                table: "Expenses");

            migrationBuilder.AlterColumn<long>(
                name: "ChurchId",
                table: "IncomeRecords",
                type: "bigint",
                nullable: false,
                defaultValue: 0L,
                oldClrType: typeof(long),
                oldType: "bigint",
                oldNullable: true);

            migrationBuilder.AlterColumn<long>(
                name: "ChurchId",
                table: "Expenses",
                type: "bigint",
                nullable: false,
                defaultValue: 0L,
                oldClrType: typeof(long),
                oldType: "bigint",
                oldNullable: true);

            migrationBuilder.AddForeignKey(
                name: "FK_Expenses_Churches_ChurchId",
                table: "Expenses",
                column: "ChurchId",
                principalTable: "Churches",
                principalColumn: "Id",
                onDelete: ReferentialAction.Cascade);

            migrationBuilder.AddForeignKey(
                name: "FK_IncomeRecords_Churches_ChurchId",
                table: "IncomeRecords",
                column: "ChurchId",
                principalTable: "Churches",
                principalColumn: "Id",
                onDelete: ReferentialAction.Cascade);
        }
    }
}
