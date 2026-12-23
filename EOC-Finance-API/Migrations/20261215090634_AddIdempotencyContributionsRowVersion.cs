using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace EOCFinanceAPI.Migrations
{
    /// <inheritdoc />
    public partial class AddIdempotencyContributionsRowVersion : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropIndex(
                name: "IX_IncomeRecords_ChurchId",
                table: "IncomeRecords");

            migrationBuilder.DropIndex(
                name: "IX_Expenses_ChurchId",
                table: "Expenses");

            migrationBuilder.AlterColumn<decimal>(
                name: "Amount",
                table: "IncomeRecords",
                type: "decimal(18,2)",
                nullable: false,
                oldClrType: typeof(double),
                oldType: "float");

            migrationBuilder.AddColumn<long>(
                name: "ApprovedBy",
                table: "IncomeRecords",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "ClientTransactionId",
                table: "IncomeRecords",
                type: "nvarchar(64)",
                maxLength: 64,
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "Currency",
                table: "IncomeRecords",
                type: "nvarchar(max)",
                nullable: false,
                defaultValue: "");

            migrationBuilder.AddColumn<string>(
                name: "Description",
                table: "IncomeRecords",
                type: "nvarchar(max)",
                nullable: true);

            migrationBuilder.AddColumn<decimal>(
                name: "OriginalAmount",
                table: "IncomeRecords",
                type: "decimal(18,2)",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "OriginalCurrency",
                table: "IncomeRecords",
                type: "nvarchar(max)",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "PaymentMethod",
                table: "IncomeRecords",
                type: "nvarchar(max)",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "ReferenceNumber",
                table: "IncomeRecords",
                type: "nvarchar(max)",
                nullable: true);

            migrationBuilder.AddColumn<byte[]>(
                name: "RowVersion",
                table: "IncomeRecords",
                type: "rowversion",
                rowVersion: true,
                nullable: true);

            migrationBuilder.AlterColumn<decimal>(
                name: "Amount",
                table: "Expenses",
                type: "decimal(18,2)",
                nullable: false,
                oldClrType: typeof(double),
                oldType: "float");

            migrationBuilder.AddColumn<string>(
                name: "ClientTransactionId",
                table: "Expenses",
                type: "nvarchar(64)",
                maxLength: 64,
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "Currency",
                table: "Expenses",
                type: "nvarchar(max)",
                nullable: false,
                defaultValue: "");

            migrationBuilder.AddColumn<string>(
                name: "Description",
                table: "Expenses",
                type: "nvarchar(max)",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "PaymentMethod",
                table: "Expenses",
                type: "nvarchar(max)",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "ReferenceNumber",
                table: "Expenses",
                type: "nvarchar(max)",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "RejectionReason",
                table: "Expenses",
                type: "nvarchar(max)",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "RequestedBy",
                table: "Expenses",
                type: "bigint",
                nullable: false,
                defaultValue: 0L);

            migrationBuilder.AddColumn<byte[]>(
                name: "RowVersion",
                table: "Expenses",
                type: "rowversion",
                rowVersion: true,
                nullable: true);

            migrationBuilder.CreateTable(
                name: "MemberContributions",
                columns: table => new
                {
                    Id = table.Column<long>(type: "bigint", nullable: false)
                        .Annotation("SqlServer:Identity", "1, 1"),
                    ChurchId = table.Column<long>(type: "bigint", nullable: false),
                    MemberId = table.Column<long>(type: "bigint", nullable: false),
                    Amount = table.Column<decimal>(type: "decimal(18,2)", nullable: false),
                    Currency = table.Column<string>(type: "nvarchar(max)", nullable: false),
                    Category = table.Column<string>(type: "nvarchar(max)", nullable: false),
                    Date = table.Column<DateTime>(type: "datetime2", nullable: false),
                    Status = table.Column<string>(type: "nvarchar(max)", nullable: false),
                    CreatedBy = table.Column<long>(type: "bigint", nullable: false),
                    ApprovedBy = table.Column<long>(type: "bigint", nullable: true),
                    ReferenceNumber = table.Column<string>(type: "nvarchar(max)", nullable: true),
                    Notes = table.Column<string>(type: "nvarchar(max)", nullable: true),
                    RejectionReason = table.Column<string>(type: "nvarchar(max)", nullable: true),
                    ClientTransactionId = table.Column<string>(type: "nvarchar(64)", maxLength: 64, nullable: true),
                    RowVersion = table.Column<byte[]>(type: "rowversion", rowVersion: true, nullable: true)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_MemberContributions", x => x.Id);
                    table.ForeignKey(
                        name: "FK_MemberContributions_Churches_ChurchId",
                        column: x => x.ChurchId,
                        principalTable: "Churches",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                    table.ForeignKey(
                        name: "FK_MemberContributions_Users_ApprovedBy",
                        column: x => x.ApprovedBy,
                        principalTable: "Users",
                        principalColumn: "Id");
                    table.ForeignKey(
                        name: "FK_MemberContributions_Users_CreatedBy",
                        column: x => x.CreatedBy,
                        principalTable: "Users",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                    table.ForeignKey(
                        name: "FK_MemberContributions_Users_MemberId",
                        column: x => x.MemberId,
                        principalTable: "Users",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.NoAction);
                });

            migrationBuilder.CreateIndex(
                name: "IX_IncomeRecords_ApprovedBy",
                table: "IncomeRecords",
                column: "ApprovedBy");

            migrationBuilder.CreateIndex(
                name: "IX_IncomeRecords_ChurchId_ClientTransactionId",
                table: "IncomeRecords",
                columns: new[] { "ChurchId", "ClientTransactionId" },
                unique: true,
                filter: "[ClientTransactionId] IS NOT NULL");

            migrationBuilder.CreateIndex(
                name: "IX_Expenses_ApprovedBy",
                table: "Expenses",
                column: "ApprovedBy");

            migrationBuilder.CreateIndex(
                name: "IX_Expenses_ChurchId_ClientTransactionId",
                table: "Expenses",
                columns: new[] { "ChurchId", "ClientTransactionId" },
                unique: true,
                filter: "[ClientTransactionId] IS NOT NULL");

            migrationBuilder.CreateIndex(
                name: "IX_Expenses_RequestedBy",
                table: "Expenses",
                column: "RequestedBy");

            migrationBuilder.CreateIndex(
                name: "IX_MemberContributions_ApprovedBy",
                table: "MemberContributions",
                column: "ApprovedBy");

            migrationBuilder.CreateIndex(
                name: "IX_MemberContributions_ChurchId_ClientTransactionId",
                table: "MemberContributions",
                columns: new[] { "ChurchId", "ClientTransactionId" },
                unique: true,
                filter: "[ClientTransactionId] IS NOT NULL");

            migrationBuilder.CreateIndex(
                name: "IX_MemberContributions_CreatedBy",
                table: "MemberContributions",
                column: "CreatedBy");

            migrationBuilder.CreateIndex(
                name: "IX_MemberContributions_MemberId",
                table: "MemberContributions",
                column: "MemberId");

            migrationBuilder.AddForeignKey(
                name: "FK_Expenses_Users_ApprovedBy",
                table: "Expenses",
                column: "ApprovedBy",
                principalTable: "Users",
                principalColumn: "Id");

            migrationBuilder.AddForeignKey(
                name: "FK_Expenses_Users_RequestedBy",
                table: "Expenses",
                column: "RequestedBy",
                principalTable: "Users",
                principalColumn: "Id",
                onDelete: ReferentialAction.Cascade);

            migrationBuilder.AddForeignKey(
                name: "FK_IncomeRecords_Users_ApprovedBy",
                table: "IncomeRecords",
                column: "ApprovedBy",
                principalTable: "Users",
                principalColumn: "Id");
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropForeignKey(
                name: "FK_Expenses_Users_ApprovedBy",
                table: "Expenses");

            migrationBuilder.DropForeignKey(
                name: "FK_Expenses_Users_RequestedBy",
                table: "Expenses");

            migrationBuilder.DropForeignKey(
                name: "FK_IncomeRecords_Users_ApprovedBy",
                table: "IncomeRecords");

            migrationBuilder.DropTable(
                name: "MemberContributions");

            migrationBuilder.DropIndex(
                name: "IX_IncomeRecords_ApprovedBy",
                table: "IncomeRecords");

            migrationBuilder.DropIndex(
                name: "IX_IncomeRecords_ChurchId_ClientTransactionId",
                table: "IncomeRecords");

            migrationBuilder.DropIndex(
                name: "IX_Expenses_ApprovedBy",
                table: "Expenses");

            migrationBuilder.DropIndex(
                name: "IX_Expenses_ChurchId_ClientTransactionId",
                table: "Expenses");

            migrationBuilder.DropIndex(
                name: "IX_Expenses_RequestedBy",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "ApprovedBy",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "ClientTransactionId",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "Currency",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "Description",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "OriginalAmount",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "OriginalCurrency",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "PaymentMethod",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "ReferenceNumber",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "RowVersion",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "ClientTransactionId",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "Currency",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "Description",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "PaymentMethod",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "ReferenceNumber",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "RejectionReason",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "RequestedBy",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "RowVersion",
                table: "Expenses");

            migrationBuilder.AlterColumn<double>(
                name: "Amount",
                table: "IncomeRecords",
                type: "float",
                nullable: false,
                oldClrType: typeof(decimal),
                oldType: "decimal(18,2)");

            migrationBuilder.AlterColumn<double>(
                name: "Amount",
                table: "Expenses",
                type: "float",
                nullable: false,
                oldClrType: typeof(decimal),
                oldType: "decimal(18,2)");

            migrationBuilder.CreateIndex(
                name: "IX_IncomeRecords_ChurchId",
                table: "IncomeRecords",
                column: "ChurchId");

            migrationBuilder.CreateIndex(
                name: "IX_Expenses_ChurchId",
                table: "Expenses",
                column: "ChurchId");
        }
    }
}
