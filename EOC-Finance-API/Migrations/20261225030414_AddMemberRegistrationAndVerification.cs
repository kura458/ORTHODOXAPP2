using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace EOCFinanceAPI.Migrations
{
    /// <inheritdoc />
    public partial class AddMemberRegistrationAndVerification : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.AddColumn<string>(
                name: "Address",
                table: "Users",
                type: "nvarchar(250)",
                maxLength: 250,
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "MemberCode",
                table: "Users",
                type: "nvarchar(50)",
                maxLength: 50,
                nullable: true);

            migrationBuilder.AddColumn<DateTime>(
                name: "PhoneVerifiedAtUtc",
                table: "Users",
                type: "datetime2",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "RejectionReason",
                table: "Users",
                type: "nvarchar(500)",
                maxLength: 500,
                nullable: true);

            migrationBuilder.AddColumn<DateTime>(
                name: "ReviewedAtUtc",
                table: "Users",
                type: "datetime2",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "ReviewedByUserId",
                table: "Users",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "VerificationStatus",
                table: "Users",
                type: "nvarchar(30)",
                maxLength: 30,
                nullable: false,
                defaultValue: "APPROVED");
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropColumn(name: "Address", table: "Users");
            migrationBuilder.DropColumn(name: "MemberCode", table: "Users");
            migrationBuilder.DropColumn(name: "PhoneVerifiedAtUtc", table: "Users");
            migrationBuilder.DropColumn(name: "RejectionReason", table: "Users");
            migrationBuilder.DropColumn(name: "ReviewedAtUtc", table: "Users");
            migrationBuilder.DropColumn(name: "ReviewedByUserId", table: "Users");
            migrationBuilder.DropColumn(name: "VerificationStatus", table: "Users");
        }
    }
}
