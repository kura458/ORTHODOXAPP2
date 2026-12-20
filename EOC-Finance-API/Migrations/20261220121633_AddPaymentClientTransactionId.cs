using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace EOCFinanceAPI.Migrations
{
    /// <inheritdoc />
    public partial class AddPaymentClientTransactionId : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.AddColumn<string>(
                name: "ClientTransactionId",
                table: "Payments",
                type: "nvarchar(64)",
                maxLength: 64,
                nullable: true);

            migrationBuilder.CreateIndex(
                name: "IX_Payments_ChurchId_ClientTransactionId",
                table: "Payments",
                columns: new[] { "ChurchId", "ClientTransactionId" },
                unique: true,
                filter: "[ClientTransactionId] IS NOT NULL");
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropIndex(
                name: "IX_Payments_ChurchId_ClientTransactionId",
                table: "Payments");

            migrationBuilder.DropColumn(
                name: "ClientTransactionId",
                table: "Payments");
        }
    }
}
