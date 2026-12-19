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
    [Authorize(Roles = AppRoles.FinancialReadRoles)]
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
            if (scopedChurchIds.Count == 0) return Ok(Array.Empty<Income>());
            query = query.Where(i => scopedChurchIds.Contains(i.ChurchId));
        }

        if (!string.IsNullOrWhiteSpace(status))
            query = query.Where(i => i.Status == status.Trim().ToUpperInvariant());

        if (!string.IsNullOrWhiteSpace(category))
            query = query.Where(i => i.Category == category.Trim());

        var (safePage, safeSize) = NormalizePagination(page, pageSize);
        var list = await query
            .OrderByDescending(i => i.Date)
            .ThenByDescending(i => i.Id)
            .Skip((safePage - 1) * safeSize)
            .Take(safeSize)
            .ToListAsync(ct);

        return Ok(list);
    }

    [HttpPost("income")]
    [Authorize(Roles = $"{AppRoles.Treasurer},{AppRoles.ChurchAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RecordIncome([FromBody] CreateIncomeRequest request, CancellationToken ct = default)
    {
        var (scope, error) = await ValidateCreateScopeAsync(request.ChurchId, request.Amount, "record income", ct);
        if (error != null) return error;

        var normalizedKey = NormalizeKey(request.ClientTransactionId);
        if (normalizedKey != null)
        {
            var existing = await _context.IncomeRecords.AsNoTracking()
                .FirstOrDefaultAsync(i => i.ChurchId == request.ChurchId && i.ClientTransactionId == normalizedKey, ct);
            if (existing != null) return Ok(existing);
        }

        var initialStatus = ResolveInitialStatus(request.Status);
        var income = new Income
        {
            ChurchId = request.ChurchId,
            Amount = request.Amount,
            Currency = NormalizeCurrency(request.Currency),
            OriginalAmount = request.OriginalAmount,
            OriginalCurrency = request.OriginalCurrency,
            Source = request.Source.Trim(),
            Category = request.Category.Trim(),
            Description = request.Description,
            PaymentMethod = request.PaymentMethod,
            ReferenceNumber = request.ReferenceNumber,
            ClientTransactionId = normalizedKey,
            CreatedBy = scope!.UserId,
            ApprovedBy = null,
            Date = DateTime.UtcNow,
            Status = initialStatus
        };

        _context.IncomeRecords.Add(income);
        await _context.SaveChangesAsync(ct);

        AddAuditLog(scope.UserId, $"INCOME_{initialStatus}", "IncomeRecords", income.Id,
            $"Role={scope.Role}; ChurchId={income.ChurchId}; Amount={income.Amount} {income.Currency}");
        await _context.SaveChangesAsync(ct);

        return Ok(income);
    }

    [HttpPost("income/{id}/submit")]
    [Authorize(Roles = $"{AppRoles.Treasurer},{AppRoles.ChurchAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> SubmitIncome(long id, CancellationToken ct = default)
    {
        var income = await _context.IncomeRecords.FindAsync(new object[] { id }, ct);
        if (income == null) return NotFound(new { message = "Income record not found." });

        var (scope, error) = await ValidateSubmitAsync(income.ChurchId, income.Status, "income", ct);
        if (error != null) return error;

        income.Status = TransactionStatuses.Submitted;
        AddAuditLog(scope!.UserId, "INCOME_SUBMITTED", "IncomeRecords", income.Id,
            $"Role={scope.Role}; ChurchId={income.ChurchId}");

        await _context.SaveChangesAsync(ct);
        return Ok(income);
    }

    [HttpPost("income/{id}/approve")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> ApproveIncome(long id, CancellationToken ct = default)
    {
        var income = await _context.IncomeRecords.FindAsync(new object[] { id }, ct);
        if (income == null) return NotFound(new { message = "Income record not found." });

        var (scope, error) = await ValidateApproveAsync(income.ChurchId, income.Status, income.CreatedBy, "income", ct);
        if (error != null) return error;

        income.ApprovedBy = scope!.UserId;
        income.Status = TransactionStatuses.Approved;
        AddAuditLog(scope.UserId, "INCOME_APPROVED", "IncomeRecords", income.Id,
            $"Role={scope.Role}; ChurchId={income.ChurchId}; Amount={income.Amount} {income.Currency}");

        var concurrencyError = await SaveWithConcurrencyAsync("This income record was modified by another user.", ct);
        if (concurrencyError != null) return concurrencyError;

        return Ok(new { message = "Income record approved successfully.", income });
    }

    [HttpPost("income/{id}/reject")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RejectIncome(long id, [FromBody] RejectRequest? request, CancellationToken ct = default)
    {
        var income = await _context.IncomeRecords.FindAsync(new object[] { id }, ct);
        if (income == null) return NotFound(new { message = "Income record not found." });

        var (scope, trimmedReason, error) = await ValidateRejectAsync(income.ChurchId, income.Status, request, "income", ct);
        if (error != null) return error;

        income.Status = TransactionStatuses.Rejected;
        AddAuditLog(scope!.UserId, "INCOME_REJECTED", "IncomeRecords", income.Id,
            $"Role={scope.Role}; ChurchId={income.ChurchId}; Reason={trimmedReason}");

        var concurrencyError = await SaveWithConcurrencyAsync("This income record was modified by another user.", ct);
        if (concurrencyError != null) return concurrencyError;

        return Ok(new { message = "Income record rejected.", reason = trimmedReason });
    }

    // --- EXPENSE ENDPOINTS ---

    [HttpGet("expenses")]
    [Authorize(Roles = AppRoles.FinancialReadRoles)]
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
            if (scopedChurchIds.Count == 0) return Ok(Array.Empty<Expense>());
            query = query.Where(e => scopedChurchIds.Contains(e.ChurchId));
        }

        if (!string.IsNullOrWhiteSpace(status))
            query = query.Where(e => e.Status == status.Trim().ToUpperInvariant());

        if (!string.IsNullOrWhiteSpace(category))
            query = query.Where(e => e.Category == category.Trim());

        var (safePage, safeSize) = NormalizePagination(page, pageSize);
        var list = await query
            .OrderByDescending(e => e.Date)
            .ThenByDescending(e => e.Id)
            .Skip((safePage - 1) * safeSize)
            .Take(safeSize)
            .ToListAsync(ct);

        return Ok(list);
    }

    [HttpPost("expenses")]
    [Authorize(Roles = $"{AppRoles.Treasurer},{AppRoles.ChurchAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RecordExpense([FromBody] CreateExpenseRequest request, CancellationToken ct = default)
    {
        var (scope, error) = await ValidateCreateScopeAsync(request.ChurchId, request.Amount, "record expenses", ct);
        if (error != null) return error;

        var normalizedKey = NormalizeKey(request.ClientTransactionId);
        if (normalizedKey != null)
        {
            var existing = await _context.Expenses.AsNoTracking()
                .FirstOrDefaultAsync(e => e.ChurchId == request.ChurchId && e.ClientTransactionId == normalizedKey, ct);
            if (existing != null) return Ok(existing);
        }

        var initialStatus = ResolveInitialStatus(request.Status);
        var expense = new Expense
        {
            ChurchId = request.ChurchId,
            Amount = request.Amount,
            Currency = NormalizeCurrency(request.Currency),
            Recipient = request.Recipient.Trim(),
            Category = request.Category.Trim(),
            Description = request.Description,
            PaymentMethod = request.PaymentMethod,
            ReferenceNumber = request.ReferenceNumber,
            ClientTransactionId = normalizedKey,
            RequestedBy = scope!.UserId,
            ApprovedBy = null,
            RejectionReason = null,
            Date = DateTime.UtcNow,
            Status = initialStatus
        };

        _context.Expenses.Add(expense);
        await _context.SaveChangesAsync(ct);

        AddAuditLog(scope.UserId, $"EXPENSE_{initialStatus}", "Expenses", expense.Id,
            $"Role={scope.Role}; ChurchId={expense.ChurchId}; Amount={expense.Amount} {expense.Currency}");
        await _context.SaveChangesAsync(ct);

        return Ok(expense);
    }

    [HttpPost("expenses/{id}/submit")]
    [Authorize(Roles = $"{AppRoles.Treasurer},{AppRoles.ChurchAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> SubmitExpense(long id, CancellationToken ct = default)
    {
        var expense = await _context.Expenses.FindAsync(new object[] { id }, ct);
        if (expense == null) return NotFound(new { message = "Expense record not found." });

        var (scope, error) = await ValidateSubmitAsync(expense.ChurchId, expense.Status, "expenses", ct);
        if (error != null) return error;

        expense.Status = TransactionStatuses.Submitted;
        AddAuditLog(scope!.UserId, "EXPENSE_SUBMITTED", "Expenses", expense.Id,
            $"Role={scope.Role}; ChurchId={expense.ChurchId}");

        await _context.SaveChangesAsync(ct);
        return Ok(expense);
    }

    [HttpPost("expenses/{id}/approve")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> ApproveExpense(long id, CancellationToken ct = default)
    {
        var expense = await _context.Expenses.FindAsync(new object[] { id }, ct);
        if (expense == null) return NotFound(new { message = "Expense record not found." });

        var (scope, error) = await ValidateApproveAsync(expense.ChurchId, expense.Status, expense.RequestedBy, "expenses", ct);
        if (error != null) return error;

        expense.ApprovedBy = scope!.UserId;
        expense.Status = TransactionStatuses.Approved;
        AddAuditLog(scope.UserId, "EXPENSE_APPROVED", "Expenses", expense.Id,
            $"Role={scope.Role}; ChurchId={expense.ChurchId}; Amount={expense.Amount} {expense.Currency}");

        var concurrencyError = await SaveWithConcurrencyAsync("This expense record was modified by another user.", ct);
        if (concurrencyError != null) return concurrencyError;

        return Ok(new { message = "Expense record approved successfully.", expense });
    }

    [HttpPost("expenses/{id}/reject")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RejectExpense(long id, [FromBody] RejectRequest? request, CancellationToken ct = default)
    {
        var expense = await _context.Expenses.FindAsync(new object[] { id }, ct);
        if (expense == null) return NotFound(new { message = "Expense record not found." });

        var (scope, trimmedReason, error) = await ValidateRejectAsync(expense.ChurchId, expense.Status, request, "expenses", ct);
        if (error != null) return error;

        expense.Status = TransactionStatuses.Rejected;
        expense.RejectionReason = trimmedReason;
        AddAuditLog(scope!.UserId, "EXPENSE_REJECTED", "Expenses", expense.Id,
            $"Role={scope.Role}; ChurchId={expense.ChurchId}; Reason={trimmedReason}");

        var concurrencyError = await SaveWithConcurrencyAsync("This expense record was modified by another user.", ct);
        if (concurrencyError != null) return concurrencyError;

        return Ok(new { message = "Expense record rejected.", reason = trimmedReason });
    }

    // --- APPROVED DASHBOARD TOTALS ---

    [HttpGet("totals")]
    [Authorize(Roles = AppRoles.FinancialReadRoles)]
    public async Task<IActionResult> GetApprovedTotals([FromQuery] string currency = "ETB", CancellationToken ct = default)
    {
        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        var normalizedCurrency = NormalizeCurrency(currency);

        var incomeQuery = _context.IncomeRecords.AsNoTracking()
            .Where(i => i.Status == TransactionStatuses.Approved && i.Currency == normalizedCurrency);
        var expenseQuery = _context.Expenses.AsNoTracking()
            .Where(e => e.Status == TransactionStatuses.Approved && e.Currency == normalizedCurrency);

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
    [Authorize(Roles = AppRoles.ContributionReadRoles)]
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
            if (scopedChurchIds.Count == 0) return Ok(Array.Empty<MemberContribution>());
            query = query.Where(c => scopedChurchIds.Contains(c.ChurchId));
        }

        if (scope.Role == AppRoles.Member)
            query = query.Where(c => c.MemberId == scope.UserId);
        else if (memberId.HasValue)
            query = query.Where(c => c.MemberId == memberId.Value);

        if (!string.IsNullOrWhiteSpace(status))
            query = query.Where(c => c.Status == status.Trim().ToUpperInvariant());

        var (safePage, safeSize) = NormalizePagination(page, pageSize);
        var list = await query
            .OrderByDescending(c => c.Date)
            .ThenByDescending(c => c.Id)
            .Skip((safePage - 1) * safeSize)
            .Take(safeSize)
            .ToListAsync(ct);

        return Ok(list);
    }

    [HttpGet("contributions/summary")]
    [Authorize(Roles = AppRoles.ContributionReadRoles)]
    public async Task<IActionResult> GetContributionSummary([FromQuery] string currency = "ETB", CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        var normalizedCurrency = NormalizeCurrency(currency);

        var query = _context.MemberContributions.AsNoTracking()
            .Where(c => c.Status == TransactionStatuses.Approved && c.Currency == normalizedCurrency);

        if (scopedChurchIds != null)
        {
            if (scopedChurchIds.Count == 0)
            {
                return Ok(new { currency = normalizedCurrency, approvedContributions = 0m, count = 0 });
            }
            query = query.Where(c => scopedChurchIds.Contains(c.ChurchId));
        }

        if (scope.Role == AppRoles.Member)
        {
            query = query.Where(c => c.MemberId == scope.UserId);
        }

        var approvedContributions = await query.SumAsync(c => (decimal?)c.Amount, ct) ?? 0m;
        var count = await query.CountAsync(ct);

        return Ok(new { currency = normalizedCurrency, approvedContributions, count });
    }

    [HttpPost("contributions")]
    [Authorize(Roles = $"{AppRoles.Treasurer},{AppRoles.ChurchAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RecordContribution([FromBody] CreateContributionRequest request, CancellationToken ct = default)
    {
        var (scope, error) = await ValidateCreateScopeAsync(request.ChurchId, request.Amount, "record contributions", ct);
        if (error != null) return error;

        var memberValid = await _context.Users.AnyAsync(
            u => u.Id == request.MemberId && u.ChurchId == request.ChurchId,
            ct);
        if (!memberValid)
        {
            return BadRequest(new { code = "INVALID_MEMBER", message = "Member does not belong to the specified church." });
        }

        var normalizedKey = NormalizeKey(request.ClientTransactionId);
        if (normalizedKey != null)
        {
            var existing = await _context.MemberContributions.AsNoTracking()
                .FirstOrDefaultAsync(c => c.ChurchId == request.ChurchId && c.ClientTransactionId == normalizedKey, ct);
            if (existing != null) return Ok(existing);
        }

        var initialStatus = ResolveInitialStatus(request.Status);
        var contribution = new MemberContribution
        {
            ChurchId = request.ChurchId,
            MemberId = request.MemberId,
            Amount = request.Amount,
            Currency = NormalizeCurrency(request.Currency),
            Category = request.Category.Trim(),
            ReferenceNumber = request.ReferenceNumber,
            Notes = request.Notes,
            ClientTransactionId = normalizedKey,
            CreatedBy = scope!.UserId,
            ApprovedBy = null,
            RejectionReason = null,
            Date = DateTime.UtcNow,
            Status = initialStatus
        };

        _context.MemberContributions.Add(contribution);
        await _context.SaveChangesAsync(ct);

        AddAuditLog(scope.UserId, $"CONTRIBUTION_{initialStatus}", "MemberContributions", contribution.Id,
            $"Role={scope.Role}; ChurchId={contribution.ChurchId}; MemberId={contribution.MemberId}; Amount={contribution.Amount} {contribution.Currency}");
        await _context.SaveChangesAsync(ct);

        return Ok(contribution);
    }

    [HttpPost("contributions/{id}/approve")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> ApproveContribution(long id, CancellationToken ct = default)
    {
        var contribution = await _context.MemberContributions.FindAsync(new object[] { id }, ct);
        if (contribution == null) return NotFound(new { message = "Contribution record not found." });

        var (scope, error) = await ValidateApproveAsync(contribution.ChurchId, contribution.Status, contribution.CreatedBy, "contributions", ct);
        if (error != null) return error;

        contribution.ApprovedBy = scope!.UserId;
        contribution.Status = TransactionStatuses.Approved;
        AddAuditLog(scope.UserId, "CONTRIBUTION_APPROVED", "MemberContributions", contribution.Id,
            $"Role={scope.Role}; ChurchId={contribution.ChurchId}; MemberId={contribution.MemberId}; Amount={contribution.Amount} {contribution.Currency}");

        var concurrencyError = await SaveWithConcurrencyAsync("This contribution record was modified by another user.", ct);
        if (concurrencyError != null) return concurrencyError;

        return Ok(new { message = "Contribution approved successfully.", contribution });
    }

    [HttpPost("contributions/{id}/reject")]
    [Authorize(Roles = $"{AppRoles.Approver},{AppRoles.ChurchAdmin},{AppRoles.DioceseAdmin},{AppRoles.SynodAdmin}")]
    public async Task<IActionResult> RejectContribution(long id, [FromBody] RejectRequest? request, CancellationToken ct = default)
    {
        var contribution = await _context.MemberContributions.FindAsync(new object[] { id }, ct);
        if (contribution == null) return NotFound(new { message = "Contribution record not found." });

        var (scope, trimmedReason, error) = await ValidateRejectAsync(contribution.ChurchId, contribution.Status, request, "contributions", ct);
        if (error != null) return error;

        contribution.Status = TransactionStatuses.Rejected;
        contribution.RejectionReason = trimmedReason;
        AddAuditLog(scope!.UserId, "CONTRIBUTION_REJECTED", "MemberContributions", contribution.Id,
            $"Role={scope.Role}; ChurchId={contribution.ChurchId}; Reason={trimmedReason}");

        var concurrencyError = await SaveWithConcurrencyAsync("This contribution record was modified by another user.", ct);
        if (concurrencyError != null) return concurrencyError;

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
            if (scopedChurchIds.Count == 0) return Ok(Array.Empty<AuditLog>());

            var scopedUserIds = await _context.Users.AsNoTracking()
                .Where(u => u.ChurchId.HasValue && scopedChurchIds.Contains(u.ChurchId.Value))
                .Select(u => u.Id)
                .ToListAsync(ct);

            query = query.Where(a => a.UserId.HasValue && scopedUserIds.Contains(a.UserId.Value));
        }

        var (safePage, safeSize) = NormalizePagination(page, pageSize);
        var logs = await query
            .OrderByDescending(a => a.Timestamp)
            .ThenByDescending(a => a.Id)
            .Skip((safePage - 1) * safeSize)
            .Take(safeSize)
            .ToListAsync(ct);

        return Ok(logs);
    }

    // --- SHARED WORKFLOW HELPERS ---

    private async Task<(UserScope? Scope, IActionResult? Error)> ValidateCreateScopeAsync(
        long churchId, decimal amount, string actionVerb, CancellationToken ct)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return (null, Unauthorized());

        if (amount <= 0)
        {
            return (null, BadRequest(new { code = "INVALID_AMOUNT", message = "Amount must be greater than zero." }));
        }

        if (!await _scopeService.CanAccessChurchAsync(User, churchId, ct))
        {
            return (null, ForbiddenChurch($"You are not authorized to {actionVerb} for this church."));
        }

        return (scope, null);
    }

    private async Task<(UserScope? Scope, IActionResult? Error)> ValidateSubmitAsync(
        long churchId, string currentStatus, string entityLabel, CancellationToken ct)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return (null, Unauthorized());

        if (!await _scopeService.CanAccessChurchAsync(User, churchId, ct))
        {
            return (null, ForbiddenChurch($"You are not authorized to submit {entityLabel} for this church."));
        }

        if (!string.Equals(currentStatus, TransactionStatuses.Draft, StringComparison.OrdinalIgnoreCase))
        {
            return (null, InvalidState($"Only DRAFT records can be submitted. Current status: {currentStatus}."));
        }

        return (scope, null);
    }

    private async Task<(UserScope? Scope, IActionResult? Error)> ValidateApproveAsync(
        long churchId, string currentStatus, long createdBy, string entityLabel, CancellationToken ct)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return (null, Unauthorized());

        if (!await _scopeService.CanAccessChurchAsync(User, churchId, ct))
        {
            return (null, ForbiddenChurch($"You are not authorized to approve {entityLabel} for this church."));
        }

        if (!string.Equals(currentStatus, TransactionStatuses.Submitted, StringComparison.OrdinalIgnoreCase))
        {
            return (null, InvalidState($"Only SUBMITTED records can be approved. Current status: {currentStatus}."));
        }

        if (createdBy == scope.UserId && scope.Role != AppRoles.SynodAdmin)
        {
            return (null, StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "SELF_APPROVAL_NOT_ALLOWED",
                message = "Separation of duties violation: Creator cannot approve their own transaction."
            }));
        }

        return (scope, null);
    }

    private async Task<(UserScope? Scope, string Reason, IActionResult? Error)> ValidateRejectAsync(
        long churchId, string currentStatus, RejectRequest? request, string entityLabel, CancellationToken ct)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return (null, string.Empty, Unauthorized());

        if (request == null || string.IsNullOrWhiteSpace(request.Reason))
        {
            return (null, string.Empty, BadRequest(new
            {
                code = "REJECTION_REASON_REQUIRED",
                message = "A non-empty rejection reason is required."
            }));
        }

        if (!await _scopeService.CanAccessChurchAsync(User, churchId, ct))
        {
            return (null, string.Empty, ForbiddenChurch($"You are not authorized to reject {entityLabel} for this church."));
        }

        if (!string.Equals(currentStatus, TransactionStatuses.Submitted, StringComparison.OrdinalIgnoreCase))
        {
            return (null, string.Empty, InvalidState($"Only SUBMITTED records can be rejected. Current status: {currentStatus}."));
        }

        return (scope, request.Reason.Trim(), null);
    }

    private async Task<IActionResult?> SaveWithConcurrencyAsync(string conflictMessage, CancellationToken ct)
    {
        try
        {
            await _context.SaveChangesAsync(ct);
            return null;
        }
        catch (DbUpdateConcurrencyException)
        {
            return Conflict(new { code = "CONCURRENT_MODIFICATION", message = conflictMessage });
        }
    }

    private void AddAuditLog(long userId, string action, string tableName, long recordId, string details)
    {
        _context.AuditLogs.Add(new AuditLog
        {
            UserId = userId,
            Action = action,
            TableName = tableName,
            RecordId = recordId,
            Details = details,
            Timestamp = DateTime.UtcNow
        });
    }

    private IActionResult ForbiddenChurch(string message) =>
        StatusCode(StatusCodes.Status403Forbidden, new { code = "CHURCH_SCOPE_FORBIDDEN", message });

    private IActionResult InvalidState(string message) =>
        Conflict(new { code = "INVALID_TRANSACTION_STATE", message });

    private static string ResolveInitialStatus(string? requestedStatus) =>
        string.Equals(requestedStatus, TransactionStatuses.Draft, StringComparison.OrdinalIgnoreCase)
            ? TransactionStatuses.Draft
            : TransactionStatuses.Submitted;

    private static string NormalizeCurrency(string? currency) =>
        string.IsNullOrWhiteSpace(currency) ? "ETB" : currency.Trim().ToUpperInvariant();

    private static string? NormalizeKey(string? key) =>
        string.IsNullOrWhiteSpace(key) ? null : key.Trim();

    private static (int Page, int PageSize) NormalizePagination(int page, int pageSize) =>
        (Math.Max(1, page), Math.Clamp(pageSize, 1, 200));
}

public class RejectRequest
{
    public string Reason { get; set; } = string.Empty;
}
