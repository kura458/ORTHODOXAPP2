using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace EOCFinanceAPI.Migrations
{
    /// <inheritdoc />
    public partial class AddDepartmentIdForeignKeys : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.AddColumn<long>(
                name: "DepartmentId",
                table: "IncomeRecords",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "DepartmentId",
                table: "Expenses",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "DepartmentId",
                table: "Budgets",
                type: "bigint",
                nullable: true);

            migrationBuilder.CreateIndex(
                name: "IX_IncomeRecords_DepartmentId",
                table: "IncomeRecords",
                column: "DepartmentId");

            migrationBuilder.CreateIndex(
                name: "IX_Expenses_DepartmentId",
                table: "Expenses",
                column: "DepartmentId");

            migrationBuilder.CreateIndex(
                name: "IX_Budgets_DepartmentId",
                table: "Budgets",
                column: "DepartmentId");

            migrationBuilder.AddForeignKey(
                name: "FK_Budgets_ChurchDepartments_DepartmentId",
                table: "Budgets",
                column: "DepartmentId",
                principalTable: "ChurchDepartments",
                principalColumn: "Id",
                onDelete: ReferentialAction.NoAction);

            migrationBuilder.AddForeignKey(
                name: "FK_Expenses_ChurchDepartments_DepartmentId",
                table: "Expenses",
                column: "DepartmentId",
                principalTable: "ChurchDepartments",
                principalColumn: "Id",
                onDelete: ReferentialAction.NoAction);

            migrationBuilder.AddForeignKey(
                name: "FK_IncomeRecords_ChurchDepartments_DepartmentId",
                table: "IncomeRecords",
                column: "DepartmentId",
                principalTable: "ChurchDepartments",
                principalColumn: "Id",
                onDelete: ReferentialAction.NoAction);

            // Preserve existing department-attributed records that used [DEPT:{id}] tags in Description
            if (ActiveProvider == "Microsoft.EntityFrameworkCore.SqlServer")
            {
                migrationBuilder.Sql(@"
                    UPDATE i
                    SET i.DepartmentId = d.Id
                    FROM IncomeRecords i
                    INNER JOIN ChurchDepartments d ON d.ChurchId = i.ChurchId
                    WHERE i.DepartmentId IS NULL
                      AND i.Description LIKE '%[DEPT:' + CAST(d.Id AS varchar(20)) + ']%';

                    UPDATE e
                    SET e.DepartmentId = d.Id
                    FROM Expenses e
                    INNER JOIN ChurchDepartments d ON d.ChurchId = e.ChurchId
                    WHERE e.DepartmentId IS NULL
                      AND e.Description LIKE '%[DEPT:' + CAST(d.Id AS varchar(20)) + ']%';
                ");
            }
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropForeignKey(
                name: "FK_Budgets_ChurchDepartments_DepartmentId",
                table: "Budgets");

            migrationBuilder.DropForeignKey(
                name: "FK_Expenses_ChurchDepartments_DepartmentId",
                table: "Expenses");

            migrationBuilder.DropForeignKey(
                name: "FK_IncomeRecords_ChurchDepartments_DepartmentId",
                table: "IncomeRecords");

            migrationBuilder.DropIndex(
                name: "IX_IncomeRecords_DepartmentId",
                table: "IncomeRecords");

            migrationBuilder.DropIndex(
                name: "IX_Expenses_DepartmentId",
                table: "Expenses");

            migrationBuilder.DropIndex(
                name: "IX_Budgets_DepartmentId",
                table: "Budgets");

            migrationBuilder.DropColumn(
                name: "DepartmentId",
                table: "IncomeRecords");

            migrationBuilder.DropColumn(
                name: "DepartmentId",
                table: "Expenses");

            migrationBuilder.DropColumn(
                name: "DepartmentId",
                table: "Budgets");
        }
    }
}
