using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace EOCFinanceAPI.Migrations
{
    /// <inheritdoc />
    public partial class AddFiveLevelChurchHierarchy : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.AddColumn<long>(
                name: "DepartmentId",
                table: "Users",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "IntermediateUnitId",
                table: "Users",
                type: "bigint",
                nullable: true);

            migrationBuilder.AddColumn<long>(
                name: "IntermediateUnitId",
                table: "Churches",
                type: "bigint",
                nullable: true);

            migrationBuilder.CreateTable(
                name: "ChurchDepartments",
                columns: table => new
                {
                    Id = table.Column<long>(type: "bigint", nullable: false)
                        .Annotation("SqlServer:Identity", "1, 1"),
                    Name = table.Column<string>(type: "nvarchar(max)", nullable: false),
                    ChurchId = table.Column<long>(type: "bigint", nullable: false),
                    ManagerName = table.Column<string>(type: "nvarchar(max)", nullable: true),
                    Description = table.Column<string>(type: "nvarchar(max)", nullable: true),
                    Status = table.Column<string>(type: "nvarchar(max)", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_ChurchDepartments", x => x.Id);
                    table.ForeignKey(
                        name: "FK_ChurchDepartments_Churches_ChurchId",
                        column: x => x.ChurchId,
                        principalTable: "Churches",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                });

            migrationBuilder.CreateTable(
                name: "IntermediateUnits",
                columns: table => new
                {
                    Id = table.Column<long>(type: "bigint", nullable: false)
                        .Annotation("SqlServer:Identity", "1, 1"),
                    Name = table.Column<string>(type: "nvarchar(max)", nullable: false),
                    DioceseId = table.Column<long>(type: "bigint", nullable: false),
                    AdministratorName = table.Column<string>(type: "nvarchar(max)", nullable: true),
                    Description = table.Column<string>(type: "nvarchar(max)", nullable: true),
                    Status = table.Column<string>(type: "nvarchar(max)", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_IntermediateUnits", x => x.Id);
                    table.ForeignKey(
                        name: "FK_IntermediateUnits_Dioceses_DioceseId",
                        column: x => x.DioceseId,
                        principalTable: "Dioceses",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Restrict);
                });

            migrationBuilder.CreateIndex(
                name: "IX_Users_DepartmentId",
                table: "Users",
                column: "DepartmentId");

            migrationBuilder.CreateIndex(
                name: "IX_Users_IntermediateUnitId",
                table: "Users",
                column: "IntermediateUnitId");

            migrationBuilder.CreateIndex(
                name: "IX_Churches_IntermediateUnitId",
                table: "Churches",
                column: "IntermediateUnitId");

            migrationBuilder.CreateIndex(
                name: "IX_ChurchDepartments_ChurchId",
                table: "ChurchDepartments",
                column: "ChurchId");

            migrationBuilder.CreateIndex(
                name: "IX_IntermediateUnits_DioceseId",
                table: "IntermediateUnits",
                column: "DioceseId");

            migrationBuilder.AddForeignKey(
                name: "FK_Churches_IntermediateUnits_IntermediateUnitId",
                table: "Churches",
                column: "IntermediateUnitId",
                principalTable: "IntermediateUnits",
                principalColumn: "Id",
                onDelete: ReferentialAction.SetNull);

            migrationBuilder.AddForeignKey(
                name: "FK_Users_ChurchDepartments_DepartmentId",
                table: "Users",
                column: "DepartmentId",
                principalTable: "ChurchDepartments",
                principalColumn: "Id");

            migrationBuilder.AddForeignKey(
                name: "FK_Users_IntermediateUnits_IntermediateUnitId",
                table: "Users",
                column: "IntermediateUnitId",
                principalTable: "IntermediateUnits",
                principalColumn: "Id");
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropForeignKey(
                name: "FK_Churches_IntermediateUnits_IntermediateUnitId",
                table: "Churches");

            migrationBuilder.DropForeignKey(
                name: "FK_Users_ChurchDepartments_DepartmentId",
                table: "Users");

            migrationBuilder.DropForeignKey(
                name: "FK_Users_IntermediateUnits_IntermediateUnitId",
                table: "Users");

            migrationBuilder.DropTable(
                name: "ChurchDepartments");

            migrationBuilder.DropTable(
                name: "IntermediateUnits");

            migrationBuilder.DropIndex(
                name: "IX_Users_DepartmentId",
                table: "Users");

            migrationBuilder.DropIndex(
                name: "IX_Users_IntermediateUnitId",
                table: "Users");

            migrationBuilder.DropIndex(
                name: "IX_Churches_IntermediateUnitId",
                table: "Churches");

            migrationBuilder.DropColumn(
                name: "DepartmentId",
                table: "Users");

            migrationBuilder.DropColumn(
                name: "IntermediateUnitId",
                table: "Users");

            migrationBuilder.DropColumn(
                name: "IntermediateUnitId",
                table: "Churches");
        }
    }
}
