using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.DTOs;
using EOC.Finance.API.Models;
using EOC.Finance.API.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Controllers;

[Authorize]
[ApiController]
[Route("api/[controller]")]
[Route("api/v1/[controller]")]
public class FinancialController : ControllerBase
{
    private readonly AppDbContext _context;
    private readonly IChurchScopeService _scopeService;

    public FinancialController(AppDbContext context, IChurchScopeService scopeService)
    {
        _context = context;
        _scopeService = scopeService;
    }

    // --- INCOME ENDPOINTS ---

    [HttpGet("income")]
    public async Task<IActionResult> GetIncome(
        [FromQuery] string? status = null,
        [FromQuery] string? category = null,
        [FromQuery] int page = 1,
        [FromQuery] int pageSize = 50,
        CancellationToken ct = default)
    {
        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        IQueryable<Income> query = _context.IncomeRecords.AsNoTracking();

        if (scopedChurchIds != null)
        {
            if (scopedChurchIds.Count == 0)
            {
                return Ok(Array.Empty<Income>());
            }
            query = query.Where(i => scopedChurchIds.Contains(i.ChurchId));
        }

        if (!string.IsNullOrWhiteSpace(status))
        {
            query = query.Where(i => i.Status == status.Trim().ToUpperInvariant());
        }

        if (!string.IsNullOrWhiteSpace(category))
        {
            query = query.Where(i => i.Category == category.Trim());
        }

        page = Math.Max(1, page);
        pageSize = Math.Clamp(pageSize, 1, 200);

        var list = await query
            .OrderByDescending(i => i.Date)
            .ThenByDescending(i => i.Id)
            .Skip((page - 1) * pageSize)
            .Take(pageSize)
            .ToListAsync(ct);

        return Ok(list);
    }

    [HttpPost("income")]
    [Authorize(Roles = $"{AppRoles.Treasurer},{AppRoles.ChurchAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RecordIncome([FromBody] CreateIncomeRequest request, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (request.Amount <= 0)
        {
            return BadRequest(new { code = "INVALID_AMOUNT", message = "Amount must be greater than zero." });
        }

        if (!await _scopeService.CanAccessChurchAsync(User, request.ChurchId, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "CHURCH_SCOPE_FORBIDDEN",
                message = "You are not authorized to record income for this church."
            });
        }

        string? normalizedKey = null;
        if (!string.IsNullOrWhiteSpace(request.ClientTransactionId))
        {
            normalizedKey = request.ClientTransactionId.Trim();
            var existing = await _context.IncomeRecords.AsNoTracking()
                .FirstOrDefaultAsync(i => i.ChurchId == request.ChurchId && i.ClientTransactionId == normalizedKey, ct);
            if (existing != null)
            {
                return Ok(existing);
            }
        }

        var initialStatus = string.Equals(request.Status, "DRAFT", StringComparison.OrdinalIgnoreCase)
            ? "DRAFT"
            : "SUBMITTED";

        var income = new Income
        {
            ChurchId = request.ChurchId,
            Amount = request.Amount,
            Currency = string.IsNullOrWhiteSpace(request.Currency) ? "ETB" : request.Currency.Trim().ToUpperInvariant(),
            OriginalAmount = request.OriginalAmount,
            OriginalCurrency = request.OriginalCurrency,
            Source = request.Source.Trim(),
            Category = request.Category.Trim(),
            Description = request.Description,
            PaymentMethod = request.PaymentMethod,
            ReferenceNumber = request.ReferenceNumber,
            ClientTransactionId = normalizedKey,
            CreatedBy = scope.UserId,
            ApprovedBy = null,
            Date = DateTime.UtcNow,
            Status = initialStatus
        };

        _context.IncomeRecords.Add(income);
        await _context.SaveChangesAsync(ct);

        _context.AuditLogs.Add(new AuditLog
        {
            UserId = scope.UserId,
            Action = $"INCOME_{initialStatus}",
            TableName = "IncomeRecords",
            RecordId = income.Id,
            Details = $"Role={scope.Role}; ChurchId={income.ChurchId}; Amount={income.Amount} {income.Currency}",
            Timestamp = DateTime.UtcNow
        });
        await _context.SaveChangesAsync(ct);

        return Ok(income);
    }

    [HttpPost("income/{id}/submit")]
    [Authorize(Roles = $"{AppRoles.Treasurer},{AppRoles.ChurchAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> SubmitIncome(long id, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var income = await _context.IncomeRecords.FindAsync(new object[] { id }, ct);
        if (income == null) return NotFound(new { message = "Income record not found." });

        if (!await _scopeService.CanAccessChurchAsync(User, income.ChurchId, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "CHURCH_SCOPE_FORBIDDEN",
                message = "You are not authorized to submit income for this church."
            });
        }

        if (!string.Equals(income.Status, "DRAFT", StringComparison.OrdinalIgnoreCase))
        {
            return Conflict(new
            {
                code = "INVALID_TRANSACTION_STATE",
                message = $"Only DRAFT records can be submitted. Current status: {income.Status}."
            });
        }

        income.Status = "SUBMITTED";
        _context.AuditLogs.Add(new AuditLog
        {
            UserId = scope.UserId,
            Action = "INCOME_SUBMITTED",
            TableName = "IncomeRecords",
            RecordId = income.Id,
            Details = $"Role={scope.Role}; ChurchId={income.ChurchId}",
            Timestamp = DateTime.UtcNow
        });

        await _context.SaveChangesAsync(ct);
        return Ok(income);
    }

    [HttpPost("income/{id}/approve")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> ApproveIncome(long id, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var income = await _context.IncomeRecords.FindAsync(new object[] { id }, ct);
        if (income == null) return NotFound(new { message = "Income record not found." });

        if (!await _scopeService.CanAccessChurchAsync(User, income.ChurchId, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "CHURCH_SCOPE_FORBIDDEN",
                message = "You are not authorized to approve income for this church."
            });
        }

        if (!string.Equals(income.Status, "SUBMITTED", StringComparison.OrdinalIgnoreCase))
        {
            return Conflict(new
            {
                code = "INVALID_TRANSACTION_STATE",
                message = $"Only SUBMITTED records can be approved. Current status: {income.Status}."
            });
        }

        if (income.CreatedBy == scope.UserId && scope.Role != AppRoles.SynodAdmin)
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "SELF_APPROVAL_NOT_ALLOWED",
                message = "Separation of duties violation: Creator cannot approve their own transaction."
            });
        }

        income.ApprovedBy = scope.UserId;
        income.Status = "APPROVED";

        _context.AuditLogs.Add(new AuditLog
        {
            UserId = scope.UserId,
            Action = "INCOME_APPROVED",
            TableName = "IncomeRecords",
            RecordId = income.Id,
            Details = $"Role={scope.Role}; ChurchId={income.ChurchId}; Amount={income.Amount} {income.Currency}",
            Timestamp = DateTime.UtcNow
        });

        try
        {
            await _context.SaveChangesAsync(ct);
        }
        catch (DbUpdateConcurrencyException)
        {
            return Conflict(new { code = "CONCURRENT_MODIFICATION", message = "This income record was modified by another user." });
        }
        return Ok(new { message = "Income record approved successfully.", income });
    }

    [HttpPost("income/{id}/reject")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RejectIncome(long id, [FromBody] RejectRequest? request, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (request == null || string.IsNullOrWhiteSpace(request.Reason))
        {
            return BadRequest(new
            {
                code = "REJECTION_REASON_REQUIRED",
                message = "A non-empty rejection reason is required."
            });
        }

        var income = await _context.IncomeRecords.FindAsync(new object[] { id }, ct);
        if (income == null) return NotFound(new { message = "Income record not found." });

        if (!await _scopeService.CanAccessChurchAsync(User, income.ChurchId, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "CHURCH_SCOPE_FORBIDDEN",
                message = "You are not authorized to reject income for this church."
            });
        }

        if (!string.Equals(income.Status, "SUBMITTED", StringComparison.OrdinalIgnoreCase))
        {
            return Conflict(new
            {
                code = "INVALID_TRANSACTION_STATE",
                message = $"Only SUBMITTED records can be rejected. Current status: {income.Status}."
            });
        }

        var trimmedReason = request.Reason.Trim();
        income.Status = "REJECTED";

        _context.AuditLogs.Add(new AuditLog
        {
            UserId = scope.UserId,
            Action = "INCOME_REJECTED",
            TableName = "IncomeRecords",
            RecordId = income.Id,
            Details = $"Role={scope.Role}; ChurchId={income.ChurchId}; Reason={trimmedReason}",
            Timestamp = DateTime.UtcNow
        });

        await _context.SaveChangesAsync(ct);
        return Ok(new { message = "Income record rejected.", reason = trimmedReason });
    }

    // --- EXPENSE ENDPOINTS ---

    [HttpGet("expenses")]
    public async Task<IActionResult> GetExpenses(
        [FromQuery] string? status = null,
        [FromQuery] string? category = null,
        [FromQuery] int page = 1,
        [FromQuery] int pageSize = 50,
        CancellationToken ct = default)
    {
        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        IQueryable<Expense> query = _context.Expenses.AsNoTracking();

        if (scopedChurchIds != null)
        {
            if (scopedChurchIds.Count == 0)
            {
                return Ok(Array.Empty<Expense>());
            }
            query = query.Where(e => scopedChurchIds.Contains(e.ChurchId));
        }

        if (!string.IsNullOrWhiteSpace(status))
        {
            query = query.Where(e => e.Status == status.Trim().ToUpperInvariant());
        }

        if (!string.IsNullOrWhiteSpace(category))
        {
            query = query.Where(e => e.Category == category.Trim());
        }

        page = Math.Max(1, page);
        pageSize = Math.Clamp(pageSize, 1, 200);

        var list = await query
            .OrderByDescending(e => e.Date)
            .ThenByDescending(e => e.Id)
            .Skip((page - 1) * pageSize)
            .Take(pageSize)
            .ToListAsync(ct);

        return Ok(list);
    }

    [HttpPost("expenses")]
    [Authorize(Roles = $"{AppRoles.Treasurer},{AppRoles.ChurchAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RecordExpense([FromBody] CreateExpenseRequest request, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (request.Amount <= 0)
        {
            return BadRequest(new { code = "INVALID_AMOUNT", message = "Amount must be greater than zero." });
        }

        if (!await _scopeService.CanAccessChurchAsync(User, request.ChurchId, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "CHURCH_SCOPE_FORBIDDEN",
                message = "You are not authorized to record expenses for this church."
            });
        }

        string? normalizedKey = null;
        if (!string.IsNullOrWhiteSpace(request.ClientTransactionId))
        {
            normalizedKey = request.ClientTransactionId.Trim();
            var existing = await _context.Expenses.AsNoTracking()
                .FirstOrDefaultAsync(e => e.ChurchId == request.ChurchId && e.ClientTransactionId == normalizedKey, ct);
            if (existing != null)
            {
                return Ok(existing);
            }
        }

        var initialStatus = string.Equals(request.Status, "DRAFT", StringComparison.OrdinalIgnoreCase)
            ? "DRAFT"
            : "SUBMITTED";

        var expense = new Expense
        {
            ChurchId = request.ChurchId,
            Amount = request.Amount,
            Currency = string.IsNullOrWhiteSpace(request.Currency) ? "ETB" : request.Currency.Trim().ToUpperInvariant(),
            Recipient = request.Recipient.Trim(),
            Category = request.Category.Trim(),
            Description = request.Description,
            PaymentMethod = request.PaymentMethod,
            ReferenceNumber = request.ReferenceNumber,
            ClientTransactionId = normalizedKey,
            RequestedBy = scope.UserId,
            ApprovedBy = null,
            RejectionReason = null,
            Date = DateTime.UtcNow,
            Status = initialStatus
        };

        _context.Expenses.Add(expense);
        await _context.SaveChangesAsync(ct);

        _context.AuditLogs.Add(new AuditLog
        {
            UserId = scope.UserId,
            Action = $"EXPENSE_{initialStatus}",
            TableName = "Expenses",
            RecordId = expense.Id,
            Details = $"Role={scope.Role}; ChurchId={expense.ChurchId}; Amount={expense.Amount} {expense.Currency}",
            Timestamp = DateTime.UtcNow
        });
        await _context.SaveChangesAsync(ct);

        return Ok(expense);
    }

    [HttpPost("expenses/{id}/submit")]
    [Authorize(Roles = $"{AppRoles.Treasurer},{AppRoles.ChurchAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> SubmitExpense(long id, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var expense = await _context.Expenses.FindAsync(new object[] { id }, ct);
        if (expense == null) return NotFound(new { message = "Expense record not found." });

        if (!await _scopeService.CanAccessChurchAsync(User, expense.ChurchId, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "CHURCH_SCOPE_FORBIDDEN",
                message = "You are not authorized to submit expenses for this church."
            });
        }

        if (!string.Equals(expense.Status, "DRAFT", StringComparison.OrdinalIgnoreCase))
        {
            return Conflict(new
            {
                code = "INVALID_TRANSACTION_STATE",
                message = $"Only DRAFT records can be submitted. Current status: {expense.Status}."
            });
        }

        expense.Status = "SUBMITTED";
        _context.AuditLogs.Add(new AuditLog
        {
            UserId = scope.UserId,
            Action = "EXPENSE_SUBMITTED",
            TableName = "Expenses",
            RecordId = expense.Id,
            Details = $"Role={scope.Role}; ChurchId={expense.ChurchId}",
            Timestamp = DateTime.UtcNow
        });

        await _context.SaveChangesAsync(ct);
        return Ok(expense);
    }

    [HttpPost("expenses/{id}/approve")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> ApproveExpense(long id, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var expense = await _context.Expenses.FindAsync(new object[] { id }, ct);
        if (expense == null) return NotFound(new { message = "Expense record not found." });

        if (!await _scopeService.CanAccessChurchAsync(User, expense.ChurchId, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "CHURCH_SCOPE_FORBIDDEN",
                message = "You are not authorized to approve expenses for this church."
            });
        }

        if (!string.Equals(expense.Status, "SUBMITTED", StringComparison.OrdinalIgnoreCase))
        {
            return Conflict(new
            {
                code = "INVALID_TRANSACTION_STATE",
                message = $"Only SUBMITTED records can be approved. Current status: {expense.Status}."
            });
        }

        if (expense.RequestedBy == scope.UserId && scope.Role != AppRoles.SynodAdmin)
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "SELF_APPROVAL_NOT_ALLOWED",
                message = "Separation of duties violation: Creator cannot approve their own transaction."
            });
        }

        expense.ApprovedBy = scope.UserId;
        expense.Status = "APPROVED";

        _context.AuditLogs.Add(new AuditLog
        {
            UserId = scope.UserId,
            Action = "EXPENSE_APPROVED",
            TableName = "Expenses",
            RecordId = expense.Id,
            Details = $"Role={scope.Role}; ChurchId={expense.ChurchId}; Amount={expense.Amount} {expense.Currency}",
            Timestamp = DateTime.UtcNow
        });

        await _context.SaveChangesAsync(ct);
        return Ok(new { message = "Expense record approved successfully.", expense });
    }

    [HttpPost("expenses/{id}/reject")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RejectExpense(long id, [FromBody] RejectRequest? request, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (request == null || string.IsNullOrWhiteSpace(request.Reason))
        {
            return BadRequest(new
            {
                code = "REJECTION_REASON_REQUIRED",
                message = "A non-empty rejection reason is required."
            });
        }

        var expense = await _context.Expenses.FindAsync(new object[] { id }, ct);
        if (expense == null) return NotFound(new { message = "Expense record not found." });

        if (!await _scopeService.CanAccessChurchAsync(User, expense.ChurchId, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "CHURCH_SCOPE_FORBIDDEN",
                message = "You are not authorized to reject expenses for this church."
            });
        }

        if (!string.Equals(expense.Status, "SUBMITTED", StringComparison.OrdinalIgnoreCase))
        {
            return Conflict(new
            {
                code = "INVALID_TRANSACTION_STATE",
                message = $"Only SUBMITTED records can be rejected. Current status: {expense.Status}."
            });
        }

        var trimmedReason = request.Reason.Trim();
        expense.Status = "REJECTED";
        expense.RejectionReason = trimmedReason;

        _context.AuditLogs.Add(new AuditLog
        {
            UserId = scope.UserId,
            Action = "EXPENSE_REJECTED",
            TableName = "Expenses",
            RecordId = expense.Id,
            Details = $"Role={scope.Role}; ChurchId={expense.ChurchId}; Reason={trimmedReason}",
            Timestamp = DateTime.UtcNow
        });

        await _context.SaveChangesAsync(ct);
        return Ok(new { message = "Expense record rejected.", reason = trimmedReason });
    }

    // --- APPROVED DASHBOARD TOTALS ---

    [HttpGet("totals")]
    public async Task<IActionResult> GetApprovedTotals([FromQuery] string currency = "ETB", CancellationToken ct = default)
    {
        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        var normalizedCurrency = string.IsNullOrWhiteSpace(currency) ? "ETB" : currency.Trim().ToUpperInvariant();

        var incomeQuery = _context.IncomeRecords.AsNoTracking()
            .Where(i => i.Status == "APPROVED" && i.Currency == normalizedCurrency);
        var expenseQuery = _context.Expenses.AsNoTracking()
            .Where(e => e.Status == "APPROVED" && e.Currency == normalizedCurrency);

        if (scopedChurchIds != null)
        {
            if (scopedChurchIds.Count == 0)
            {
                return Ok(new { currency = normalizedCurrency, approvedIncome = 0m, approvedExpenses = 0m, approvedBalance = 0m });
            }
            incomeQuery = incomeQuery.Where(i => scopedChurchIds.Contains(i.ChurchId));
            expenseQuery = expenseQuery.Where(e => scopedChurchIds.Contains(e.ChurchId));
        }

        var approvedIncome = await incomeQuery.SumAsync(i => (decimal?)i.Amount, ct) ?? 0m;
        var approvedExpenses = await expenseQuery.SumAsync(e => (decimal?)e.Amount, ct) ?? 0m;

        return Ok(new
        {
            currency = normalizedCurrency,
            approvedIncome,
            approvedExpenses,
            approvedBalance = approvedIncome - approvedExpenses
        });
    }

    // --- MEMBER CONTRIBUTION ENDPOINTS (FR-009) ---

    [HttpGet("contributions")]
    public async Task<IActionResult> GetContributions(
        [FromQuery] string? status = null,
        [FromQuery] long? memberId = null,
        [FromQuery] int page = 1,
        [FromQuery] int pageSize = 50,
        CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        IQueryable<MemberContribution> query = _context.MemberContributions.AsNoTracking();

        if (scopedChurchIds != null)
        {
            if (scopedChurchIds.Count == 0)
            {
                return Ok(Array.Empty<MemberContribution>());
            }
            query = query.Where(c => scopedChurchIds.Contains(c.ChurchId));
        }

        // Regular members can only view their own contribution history
        if (scope.Role == AppRoles.Member)
        {
            query = query.Where(c => c.MemberId == scope.UserId);
        }
        else if (memberId.HasValue)
        {
            query = query.Where(c => c.MemberId == memberId.Value);
        }

        if (!string.IsNullOrWhiteSpace(status))
        {
            query = query.Where(c => c.Status == status.Trim().ToUpperInvariant());
        }

        page = Math.Max(1, page);
        pageSize = Math.Clamp(pageSize, 1, 200);

        var list = await query
            .OrderByDescending(c => c.Date)
            .ThenByDescending(c => c.Id)
            .Skip((page - 1) * pageSize)
            .Take(pageSize)
            .ToListAsync(ct);

        return Ok(list);
    }

    [HttpPost("contributions")]
    [Authorize(Roles = $"{AppRoles.Treasurer},{AppRoles.ChurchAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RecordContribution([FromBody] CreateContributionRequest request, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (request.Amount <= 0)
        {
            return BadRequest(new { code = "INVALID_AMOUNT", message = "Amount must be greater than zero." });
        }

        if (!await _scopeService.CanAccessChurchAsync(User, request.ChurchId, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "CHURCH_SCOPE_FORBIDDEN",
                message = "You are not authorized to record contributions for this church."
            });
        }

        var memberValid = await _context.Users.AnyAsync(
            u => u.Id == request.MemberId && u.ChurchId == request.ChurchId,
            ct);
        if (!memberValid)
        {
            return BadRequest(new { code = "INVALID_MEMBER", message = "Member does not belong to the specified church." });
        }

        string? normalizedKey = null;
        if (!string.IsNullOrWhiteSpace(request.ClientTransactionId))
        {
            normalizedKey = request.ClientTransactionId.Trim();
            var existing = await _context.MemberContributions.AsNoTracking()
                .FirstOrDefaultAsync(c => c.ChurchId == request.ChurchId && c.ClientTransactionId == normalizedKey, ct);
            if (existing != null)
            {
                return Ok(existing);
            }
        }

        var initialStatus = string.Equals(request.Status, "DRAFT", StringComparison.OrdinalIgnoreCase)
            ? "DRAFT"
            : "SUBMITTED";

        var contribution = new MemberContribution
        {
            ChurchId = request.ChurchId,
            MemberId = request.MemberId,
            Amount = request.Amount,
            Currency = string.IsNullOrWhiteSpace(request.Currency) ? "ETB" : request.Currency.Trim().ToUpperInvariant(),
            Category = request.Category.Trim(),
            ReferenceNumber = request.ReferenceNumber,
            Notes = request.Notes,
            ClientTransactionId = normalizedKey,
            CreatedBy = scope.UserId,
            ApprovedBy = null,
            RejectionReason = null,
            Date = DateTime.UtcNow,
            Status = initialStatus
        };

        _context.MemberContributions.Add(contribution);
        await _context.SaveChangesAsync(ct);

        _context.AuditLogs.Add(new AuditLog
        {
            UserId = scope.UserId,
            Action = $"CONTRIBUTION_{initialStatus}",
            TableName = "MemberContributions",
            RecordId = contribution.Id,
            Details = $"Role={scope.Role}; ChurchId={contribution.ChurchId}; MemberId={contribution.MemberId}; Amount={contribution.Amount} {contribution.Currency}",
            Timestamp = DateTime.UtcNow
        });
        await _context.SaveChangesAsync(ct);

        return Ok(contribution);
    }

    [HttpPost("contributions/{id}/approve")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> ApproveContribution(long id, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var contribution = await _context.MemberContributions.FindAsync(new object[] { id }, ct);
        if (contribution == null) return NotFound(new { message = "Contribution record not found." });

        if (!await _scopeService.CanAccessChurchAsync(User, contribution.ChurchId, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "CHURCH_SCOPE_FORBIDDEN",
                message = "You are not authorized to approve contributions for this church."
            });
        }

        if (!string.Equals(contribution.Status, "SUBMITTED", StringComparison.OrdinalIgnoreCase))
        {
            return Conflict(new
            {
                code = "INVALID_TRANSACTION_STATE",
                message = $"Only SUBMITTED records can be approved. Current status: {contribution.Status}."
            });
        }

        if (contribution.CreatedBy == scope.UserId && scope.Role != AppRoles.SynodAdmin)
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "SELF_APPROVAL_NOT_ALLOWED",
                message = "Separation of duties violation: Creator cannot approve their own transaction."
            });
        }

        contribution.ApprovedBy = scope.UserId;
        contribution.Status = "APPROVED";

        _context.AuditLogs.Add(new AuditLog
        {
            UserId = scope.UserId,
            Action = "CONTRIBUTION_APPROVED",
            TableName = "MemberContributions",
            RecordId = contribution.Id,
            Details = $"Role={scope.Role}; ChurchId={contribution.ChurchId}; MemberId={contribution.MemberId}; Amount={contribution.Amount} {contribution.Currency}",
            Timestamp = DateTime.UtcNow
        });

        await _context.SaveChangesAsync(ct);
        return Ok(new { message = "Contribution approved successfully.", contribution });
    }

    [HttpPost("contributions/{id}/reject")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RejectContribution(long id, [FromBody] RejectRequest? request, CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        if (request == null || string.IsNullOrWhiteSpace(request.Reason))
        {
            return BadRequest(new
            {
                code = "REJECTION_REASON_REQUIRED",
                message = "A non-empty rejection reason is required."
            });
        }

        var contribution = await _context.MemberContributions.FindAsync(new object[] { id }, ct);
        if (contribution == null) return NotFound(new { message = "Contribution record not found." });

        if (!await _scopeService.CanAccessChurchAsync(User, contribution.ChurchId, ct))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "CHURCH_SCOPE_FORBIDDEN",
                message = "You are not authorized to reject contributions for this church."
            });
        }

        if (!string.Equals(contribution.Status, "SUBMITTED", StringComparison.OrdinalIgnoreCase))
        {
            return Conflict(new
            {
                code = "INVALID_TRANSACTION_STATE",
                message = $"Only SUBMITTED records can be rejected. Current status: {contribution.Status}."
            });
        }

        var trimmedReason = request.Reason.Trim();
        contribution.Status = "REJECTED";
        contribution.RejectionReason = trimmedReason;

        _context.AuditLogs.Add(new AuditLog
        {
            UserId = scope.UserId,
            Action = "CONTRIBUTION_REJECTED",
            TableName = "MemberContributions",
            RecordId = contribution.Id,
            Details = $"Role={scope.Role}; ChurchId={contribution.ChurchId}; Reason={trimmedReason}",
            Timestamp = DateTime.UtcNow
        });

        await _context.SaveChangesAsync(ct);
        return Ok(new { message = "Contribution rejected.", reason = trimmedReason });
    }

    // --- AUDIT LOG VIEWING (FR-019) ---

    [HttpGet("audit-logs")]
    [Authorize(Roles = $"{AppRoles.Auditor},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> GetAuditLogs(
        [FromQuery] int page = 1,
        [FromQuery] int pageSize = 50,
        CancellationToken ct = default)
    {
        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        IQueryable<AuditLog> query = _context.AuditLogs.AsNoTracking();

        if (scopedChurchIds != null)
        {
            if (scopedChurchIds.Count == 0)
            {
                return Ok(Array.Empty<AuditLog>());
            }

            var scopedUserIds = await _context.Users.AsNoTracking()
                .Where(u => u.ChurchId.HasValue && scopedChurchIds.Contains(u.ChurchId.Value))
                .Select(u => u.Id)
                .ToListAsync(ct);

            query = query.Where(a => a.UserId.HasValue && scopedUserIds.Contains(a.UserId.Value));
        }

        page = Math.Max(1, page);
        pageSize = Math.Clamp(pageSize, 1, 200);

        var logs = await query
            .OrderByDescending(a => a.Timestamp)
            .ThenByDescending(a => a.Id)
            .Skip((page - 1) * pageSize)
            .Take(pageSize)
            .ToListAsync(ct);

        return Ok(logs);
    }
}

public class RejectRequest
{
    public string Reason { get; set; } = string.Empty;
}
