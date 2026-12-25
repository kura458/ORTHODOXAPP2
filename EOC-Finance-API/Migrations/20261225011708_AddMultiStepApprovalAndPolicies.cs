using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace EOCFinanceAPI.Migrations
{
    /// <inheritdoc />
    public partial class AddMultiStepApprovalAndPolicies : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.AddColumn<string>(
                name: "CorrectionReason",
                table: "MemberContributions",
                type: "nvarchar(max)",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "OrganizationId",
                table: "MemberContributions",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<DateTime>(
                name: "ReturnedAtUtc",
                table: "MemberContributions",
                type: "datetime2",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "ReturnedBy",
                table: "MemberContributions",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<DateTime>(
                name: "VerifiedAtUtc",
                table: "MemberContributions",
                type: "datetime2",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "VerifiedBy",
                table: "MemberContributions",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "CorrectionReason",
                table: "IncomeRecords",
                type: "nvarchar(max)",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "OrganizationId",
                table: "IncomeRecords",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<DateTime>(
                name: "ReturnedAtUtc",
                table: "IncomeRecords",
                type: "datetime2",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "ReturnedBy",
                table: "IncomeRecords",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<DateTime>(
                name: "VerifiedAtUtc",
                table: "IncomeRecords",
                type: "datetime2",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "VerifiedBy",
                table: "IncomeRecords",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "CorrectionReason",
                table: "Expenses",
                type: "nvarchar(max)",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "OrganizationId",
                table: "Expenses",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "PaidBy",
                table: "Expenses",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<DateTime>(
                name: "PaidDate",
                table: "Expenses",
                type: "datetime2",
                nullable: true);

            migrationBuilder.AddColumn<DateTime>(
                name: "ReturnedAtUtc",
                table: "Expenses",
                type: "datetime2",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "ReturnedBy",
                table: "Expenses",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<DateTime>(
                name: "VerifiedAtUtc",
                table: "Expenses",
                type: "datetime2",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "VerifiedBy",
                table: "Expenses",
                type: "bigint",
                nullable: true);

            migrationBuilder.CreateTable(
                name: "ApprovalPolicies",
                columns: table => new
                {
                    Id = table.Column<long>(type: "bigint", nullable: false)
                        .Annotation("SqlServer:Identity", "1, 1"),
                    OrganizationId = table.Column<long>(type: "bigint", nullable: true),
                    PolicyName = table.Column<string>(type: "nvarchar(100)", maxLength: 100, nullable: false),
                    RequireControllerVerification = table.Column<bool>(type: "bit", nullable: false),
                    AllowControllerApproveSmallExpense = table.Column<bool>(type: "bit", nullable: false),
                    RequireReasonOnRejectionOrReturn = table.Column<bool>(type: "bit", nullable: false),
                    AllowOfflineDraftEntry = table.Column<bool>(type: "bit", nullable: false),
                    IsActive = table.Column<bool>(type: "bit", nullable: false),
                    UpdatedAtUtc = table.Column<DateTime>(type: "datetime2", nullable: false),
                    UpdatedBy = table.Column<long>(type: "bigint", nullable: true)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_ApprovalPolicies", x => x.Id);
                    table.ForeignKey(
                        name: "FK_ApprovalPolicies_Organizations_OrganizationId",
                        column: x => x.OrganizationId,
                        principalTable: "Organizations",
                        principalColumn: "Id");
                });

            migrationBuilder.CreateTable(
                name: "Approvals",
                columns: table => new
                {
                    Id = table.Column<long>(type: "bigint", nullable: false)
                        .Annotation("SqlServer:Identity", "1, 1"),
                    EntityType = table.Column<string>(type: "nvarchar(40)", maxLength: 40, nullable: false),
                    EntityId = table.Column<long>(type: "bigint", nullable: false),
                    OrganizationId = table.Column<long>(type: "bigint", nullable: true),
                    Action = table.Column<string>(type: "nvarchar(40)", maxLength: 40, nullable: false),
                    PreviousStatus = table.Column<string>(type: "nvarchar(40)", maxLength: 40, nullable: true),
                    NewStatus = table.Column<string>(type: "nvarchar(40)", maxLength: 40, nullable: false),
                    ActorUserId = table.Column<long>(type: "bigint", nullable: false),
                    ActorRole = table.Column<string>(type: "nvarchar(30)", maxLength: 30, nullable: false),
                    Comment = table.Column<string>(type: "nvarchar(500)", maxLength: 500, nullable: true),
                    TimestampUtc = table.Column<DateTime>(type: "datetime2", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_Approvals", x => x.Id);
                });

            migrationBuilder.CreateTable(
                name: "ApprovalThresholds",
                columns: table => new
                {
                    Id = table.Column<long>(type: "bigint", nullable: false)
                        .Annotation("SqlServer:Identity", "1, 1"),
                    ApprovalPolicyId = table.Column<long>(type: "bigint", nullable: false),
                    TierName = table.Column<string>(type: "nvarchar(30)", maxLength: 30, nullable: false),
                    MinAmountEtb = table.Column<decimal>(type: "decimal(18,2)", nullable: false),
                    MaxAmountEtb = table.Column<decimal>(type: "decimal(18,2)", nullable: true),
                    RequiredApproverRole = table.Column<string>(type: "nvarchar(30)", maxLength: 30, nullable: false),
                    RequiresControllerVerificationFirst = table.Column<bool>(type: "bit", nullable: false),
                    RequiresAdditionalLeadershipApproval = table.Column<bool>(type: "bit", nullable: false),
                    UpdatedAtUtc = table.Column<DateTime>(type: "datetime2", nullable: false),
                    UpdatedBy = table.Column<long>(type: "bigint", nullable: true)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_ApprovalThresholds", x => x.Id);
                    table.ForeignKey(
                        name: "FK_ApprovalThresholds_ApprovalPolicies_ApprovalPolicyId",
                        column: x => x.ApprovalPolicyId,
                        principalTable: "ApprovalPolicies",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                });

            migrationBuilder.CreateIndex(
                name: "IX_ApprovalPolicies_OrganizationId",
                table: "ApprovalPolicies",
                column: "OrganizationId");

            migrationBuilder.CreateIndex(
                name: "IX_ApprovalThresholds_ApprovalPolicyId",
                table: "ApprovalThresholds",
                column: "ApprovalPolicyId");
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropTable(
                name: "Approvals");

            migrationBuilder.DropTable(
                name: "ApprovalThresholds");

            migrationBuilder.DropTable(
                name: "ApprovalPolicies");

            migrationBuilder.DropColumn(
                name: "CorrectionReason",
                table: "MemberContributions");

            migrationBuilder.DropColumn(
                name: "OrganizationId",
                table: "MemberContributions");

            migrationBuilder.DropColumn(
                name: "ReturnedAtUtc",
                table: "MemberContributions");

            migrationBuilder.DropColumn(
                name: "ReturnedBy",
                table: "MemberContributions");

            migrationBuilder.DropColumn(
                name: "VerifiedAtUtc",
                table: "MemberContributions");

            migrationBuilder.DropColumn(
                name: "VerifiedBy",
                table: "MemberContributions");

            migrationBuilder.DropColumn(
                name: "CorrectionReason",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "OrganizationId",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "ReturnedAtUtc",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "ReturnedBy",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "VerifiedAtUtc",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "VerifiedBy",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "CorrectionReason",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "OrganizationId",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "PaidBy",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "PaidDate",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "ReturnedAtUtc",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "ReturnedBy",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "VerifiedAtUtc",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "VerifiedBy",
                table: "Expenses");
        }
    }
}
