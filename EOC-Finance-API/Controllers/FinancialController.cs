using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using EOC.Finance.API.Services;
using EOC.Finance.API.Models;
using EOC.Finance.API.Data;
using Microsoft.EntityFrameworkCore;
using System.Security.Claims;

namespace EOC.Finance.API.Controllers
{
    [Authorize]
    [ApiController]
    [Route("api/[controller]")]
    public class FinancialController : ControllerBase
    {
        private readonly AppDbContext _context;

        public FinancialController(AppDbContext context)
        {
            _context = context;
        }

        // --- INCOME ENDPOINTS ---

        [HttpGet("income")]
        public async Task<IActionResult> GetIncome()
        {
            var userRole = User.FindFirst(ClaimTypes.Role)?.Value;
            var userChurchIdClaim = User.FindFirst("ChurchId")?.Value;

            IQueryable<Income> query = _context.IncomeRecords;

            // Enforce Church-level data isolation for local church roles
            if (userRole != "SYNOD_ADMIN" && userRole != "DIOCESE_ADMIN")
            {
                if (long.TryParse(userChurchIdClaim, out var churchId))
                {
                    query = query.Where(i => i.ChurchId == churchId);
                }
            }

            var list = await query.ToListAsync();
            return Ok(list);
        }

        [HttpPost("income")]
        public async Task<IActionResult> RecordIncome([FromBody] Income income)
        {
            var userIdClaim = User.FindFirst(ClaimTypes.NameIdentifier)?.Value;
            if (long.TryParse(userIdClaim, out var userId))
            {
                income.CreatedBy = userId;
            }

            income.Date = DateTime.UtcNow;
            income.Status = "SUBMITTED";

            _context.IncomeRecords.Add(income);
            await _context.SaveChangesAsync();

            return Ok(income);
        }

        [HttpPost("income/{id}/approve")]
        [Authorize(Roles = "APPROVER,CHURCH_ADMIN,DIOCESE_ADMIN,SYNOD_ADMIN")]
        public async Task<IActionResult> ApproveIncome(long id)
        {
            var income = await _context.IncomeRecords.FindAsync(id);
            if (income == null) return NotFound(new { message = "Income record not found." });

            var userIdClaim = User.FindFirst(ClaimTypes.NameIdentifier)?.Value;
            if (long.TryParse(userIdClaim, out var approverId))
            {
                // Day 7 Financial Rule: Creator cannot approve their own transaction
                if (income.CreatedBy == approverId && User.FindFirst(ClaimTypes.Role)?.Value != "SYNOD_ADMIN")
                {
                    return BadRequest(new { message = "Separation of duties violation: Creator cannot approve their own transaction." });
                }
                income.ApprovedBy = approverId;
            }

            income.Status = "APPROVED";
            await _context.SaveChangesAsync();

            return Ok(new { message = "Income record approved successfully.", income });
        }

        [HttpPost("income/{id}/reject")]
        [Authorize(Roles = "APPROVER,CHURCH_ADMIN,DIOCESE_ADMIN,SYNOD_ADMIN")]
        public async Task<IActionResult> RejectIncome(long id, [FromBody] RejectRequest request)
        {
            var income = await _context.IncomeRecords.FindAsync(id);
            if (income == null) return NotFound(new { message = "Income record not found." });

            income.Status = "REJECTED";
            await _context.SaveChangesAsync();

            return Ok(new { message = "Income record rejected.", reason = request?.Reason });
        }

        // --- EXPENSE ENDPOINTS ---

        [HttpGet("expenses")]
        public async Task<IActionResult> GetExpenses()
        {
            var userRole = User.FindFirst(ClaimTypes.Role)?.Value;
            var userChurchIdClaim = User.FindFirst("ChurchId")?.Value;

            IQueryable<Expense> query = _context.Expenses;

            if (userRole != "SYNOD_ADMIN" && userRole != "DIOCESE_ADMIN")
            {
                if (long.TryParse(userChurchIdClaim, out var churchId))
                {
                    query = query.Where(e => e.ChurchId == churchId);
                }
            }

            var list = await query.ToListAsync();
            return Ok(list);
        }

        [HttpPost("expenses")]
        public async Task<IActionResult> RecordExpense([FromBody] Expense expense)
        {
            var userIdClaim = User.FindFirst(ClaimTypes.NameIdentifier)?.Value;
            if (long.TryParse(userIdClaim, out var userId))
            {
                expense.RequestedBy = userId;
            }

            expense.Date = DateTime.UtcNow;
            expense.Status = "SUBMITTED";

            _context.Expenses.Add(expense);
            await _context.SaveChangesAsync();

            return Ok(expense);
        }

        [HttpPost("expenses/{id}/approve")]
        [Authorize(Roles = "APPROVER,CHURCH_ADMIN,DIOCESE_ADMIN,SYNOD_ADMIN")]
        public async Task<IActionResult> ApproveExpense(long id)
        {
            var expense = await _context.Expenses.FindAsync(id);
            if (expense == null) return NotFound(new { message = "Expense record not found." });

            var userIdClaim = User.FindFirst(ClaimTypes.NameIdentifier)?.Value;
            if (long.TryParse(userIdClaim, out var approverId))
            {
                // Day 7 Financial Rule: Creator cannot approve their own transaction
                if (expense.RequestedBy == approverId && User.FindFirst(ClaimTypes.Role)?.Value != "SYNOD_ADMIN")
                {
                    return BadRequest(new { message = "Separation of duties violation: Creator cannot approve their own transaction." });
                }
                expense.ApprovedBy = approverId;
            }

            expense.Status = "APPROVED";
            await _context.SaveChangesAsync();

            return Ok(new { message = "Expense record approved successfully.", expense });
        }

        [HttpPost("expenses/{id}/reject")]
        [Authorize(Roles = "APPROVER,CHURCH_ADMIN,DIOCESE_ADMIN,SYNOD_ADMIN")]
        public async Task<IActionResult> RejectExpense(long id, [FromBody] RejectRequest request)
        {
            var expense = await _context.Expenses.FindAsync(id);
            if (expense == null) return NotFound(new { message = "Expense record not found." });

            expense.Status = "REJECTED";
            await _context.SaveChangesAsync();

            return Ok(new { message = "Expense record rejected.", reason = request?.Reason });
        }
    }

    public class RejectRequest
    {
        public string Reason { get; set; } = "Transaction rejected during financial review.";
    }
}
