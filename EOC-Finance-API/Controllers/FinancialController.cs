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
    private readonly IApprovalWorkflowService _workflowService;
    private readonly IPermissionService? _permissionService;

    public FinancialController(
        AppDbContext context,
        IChurchScopeService scopeService,
        IApprovalWorkflowService workflowService,
        IPermissionService? permissionService = null)
    {
        _context = context;
        _scopeService = scopeService;
        _workflowService = workflowService;
        _permissionService = permissionService;
    }

    // --- INCOME ENDPOINTS ---

    [HttpGet("income")]
    [Authorize(Roles = AppRoles.FinancialReadRoles)]
    public async Task<IActionResult> GetIncome(
        [FromQuery] string? status = null,
        [FromQuery] string? category = null,
        [FromQuery] long? departmentId = null,
        [FromQuery] int page = 1,
        [FromQuery] int pageSize = 50,
        CancellationToken ct = default)
    {
        if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ViewFinancialRecords, ct))
            return ForbiddenPermission(AppPermissions.ViewFinancialRecords);

        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        var scopedOrgIds = await _scopeService.GetScopedOrganizationIdsAsync(User, ct);
        IQueryable<Income> query = _context.IncomeRecords.AsNoTracking();

        if (scopedChurchIds != null || scopedOrgIds != null)
        {
            var churchIds = scopedChurchIds ?? Array.Empty<long>();
            var orgIds = scopedOrgIds ?? Array.Empty<long>();
            if (churchIds.Count == 0 && orgIds.Count == 0)
            {
                if (scope.Role == AppRoles.Cashier)
                    query = query.Where(i => i.CreatedBy == scope.UserId);
                else
                    return Ok(Array.Empty<Income>());
            }
            else
            {
                query = query.Where(i =>
                    (i.OrganizationId.HasValue && orgIds.Contains(i.OrganizationId.Value)) ||
                    (i.ChurchId.HasValue && churchIds.Contains(i.ChurchId.Value)));
            }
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
        if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.RecordIncome, ct))
            return ForbiddenPermission(AppPermissions.RecordIncome);

        var (scope, effectiveChurchId, effectiveOrganizationId, error) = await ValidateTransactionCreateScopeAsync(
            request.ChurchId, request.OrganizationId, request.Amount, "record income", ct);
        if (error != null) return error;

        var normalizedKey = NormalizeKey(request.ClientTransactionId);
        if (normalizedKey != null)
        {
            var existing = await _context.IncomeRecords.AsNoTracking()
                .FirstOrDefaultAsync(i =>
                    i.ClientTransactionId == normalizedKey &&
                    ((effectiveOrganizationId.HasValue && i.OrganizationId == effectiveOrganizationId.Value) ||
                     (effectiveChurchId.HasValue && i.ChurchId == effectiveChurchId.Value)), ct);
            if (existing != null) return Ok(existing);
        }

        var initialStatus = ResolveInitialStatus(request.Status);
        var income = new Income
        {
            ChurchId = effectiveChurchId,
            OrganizationId = effectiveOrganizationId,
            DepartmentId = null,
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
            VerifiedBy = null,
            ApprovedBy = null,
            Date = DateTime.UtcNow,
            Status = initialStatus
        };

        var saved = await IdempotencyHelper.CreateAtomicWithIdempotencyAsync(
            _context,
            income,
            entity => new AuditLog
            {
                UserId = scope.UserId,
                Action = $"INCOME_{initialStatus}",
                TableName = "IncomeRecords",
                RecordId = entity.Id,
                Details = $"Role={scope.Role}; OrganizationId={entity.OrganizationId}; ChurchId={entity.ChurchId}; Amount={entity.Amount} {entity.Currency}",
                Timestamp = DateTime.UtcNow
            },
            async () => normalizedKey == null
                ? null
                : await _context.IncomeRecords.AsNoTracking()
                    .FirstOrDefaultAsync(i =>
                        i.ClientTransactionId == normalizedKey &&
                        ((effectiveOrganizationId.HasValue && i.OrganizationId == effectiveOrganizationId.Value) ||
                         (effectiveChurchId.HasValue && i.ChurchId == effectiveChurchId.Value)), ct),
            ct);

        return Ok(saved);
    }

    [HttpPost("income/{id}/submit")]
    [Authorize(Roles = AppRoles.CreatorRoles)]
    public async Task<IActionResult> SubmitIncome(long id, CancellationToken ct = default)
        => FromWorkflowResult(await _workflowService.SubmitIncomeAsync(id, User, ct), income => Ok(income));

    [HttpPost("income/{id}/verify")]
    [Authorize(Roles = AppRoles.ApproverRoles)]
    public async Task<IActionResult> VerifyIncome(long id, CancellationToken ct = default)
        => FromWorkflowResult(await _workflowService.VerifyIncomeAsync(id, User, ct),
            income => Ok(new { message = "Income record verified successfully.", income }));

    [HttpPost("income/{id}/approve")]
    [Authorize(Roles = AppRoles.ApproverRoles)]
    public async Task<IActionResult> ApproveIncome(long id, CancellationToken ct = default)
        => FromWorkflowResult(await _workflowService.ApproveIncomeAsync(id, User, ct),
            income => Ok(new { message = "Income record approved successfully.", income }));

    [HttpPost("income/{id}/reject")]
    [Authorize(Roles = AppRoles.ApproverRoles)]
    public async Task<IActionResult> RejectIncome(long id, [FromBody] RejectRequest? request, CancellationToken ct = default)
        => FromWorkflowResult(await _workflowService.RejectIncomeAsync(id, User, request?.Reason, ct),
            _ => Ok(new { message = "Income record rejected.", reason = request?.Reason?.Trim() }));

    // --- EXPENSE ENDPOINTS ---

    [HttpGet("expenses")]
    [Authorize(Roles = AppRoles.FinancialReadRoles)]
    public async Task<IActionResult> GetExpenses(
        [FromQuery] string? status = null,
        [FromQuery] string? category = null,
        [FromQuery] long? departmentId = null,
        [FromQuery] int page = 1,
        [FromQuery] int pageSize = 50,
        CancellationToken ct = default)
    {
        if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ViewFinancialRecords, ct))
            return ForbiddenPermission(AppPermissions.ViewFinancialRecords);

        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        var scopedOrgIds = await _scopeService.GetScopedOrganizationIdsAsync(User, ct);
        IQueryable<Expense> query = _context.Expenses.AsNoTracking();

        if (scopedChurchIds != null || scopedOrgIds != null)
        {
            var churchIds = scopedChurchIds ?? Array.Empty<long>();
            var orgIds = scopedOrgIds ?? Array.Empty<long>();
            if (churchIds.Count == 0 && orgIds.Count == 0)
            {
                if (scope.Role == AppRoles.Cashier)
                    query = query.Where(e => e.RequestedBy == scope.UserId);
                else
                    return Ok(Array.Empty<Expense>());
            }
            else
            {
                query = query.Where(e =>
                    (e.OrganizationId.HasValue && orgIds.Contains(e.OrganizationId.Value)) ||
                    (e.ChurchId.HasValue && churchIds.Contains(e.ChurchId.Value)));
            }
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
        if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.RecordExpense, ct))
            return ForbiddenPermission(AppPermissions.RecordExpense);

        var (scope, effectiveChurchId, effectiveOrganizationId, error) = await ValidateTransactionCreateScopeAsync(
            request.ChurchId, request.OrganizationId, request.Amount, "record expenses", ct);
        if (error != null) return error;

        var normalizedKey = NormalizeKey(request.ClientTransactionId);
        if (normalizedKey != null)
        {
            var existing = await _context.Expenses.AsNoTracking()
                .FirstOrDefaultAsync(e =>
                    e.ClientTransactionId == normalizedKey &&
                    ((effectiveOrganizationId.HasValue && e.OrganizationId == effectiveOrganizationId.Value) ||
                     (effectiveChurchId.HasValue && e.ChurchId == effectiveChurchId.Value)), ct);
            if (existing != null) return Ok(existing);
        }

        var initialStatus = ResolveInitialStatus(request.Status);
        var expense = new Expense
        {
            ChurchId = effectiveChurchId,
            OrganizationId = effectiveOrganizationId,
            DepartmentId = null,
            Amount = request.Amount,
            Currency = NormalizeCurrency(request.Currency),
            Recipient = request.Recipient.Trim(),
            Category = request.Category.Trim(),
            Description = request.Description,
            PaymentMethod = request.PaymentMethod,
            ReferenceNumber = request.ReferenceNumber,
            ClientTransactionId = normalizedKey,
            RequestedBy = scope!.UserId,
            VerifiedBy = null,
            ApprovedBy = null,
            RejectionReason = null,
            Date = DateTime.UtcNow,
            Status = initialStatus
        };

        var saved = await IdempotencyHelper.CreateAtomicWithIdempotencyAsync(
            _context,
            expense,
            entity => new AuditLog
            {
                UserId = scope.UserId,
                Action = $"EXPENSE_{initialStatus}",
                TableName = "Expenses",
                RecordId = entity.Id,
                Details = $"Role={scope.Role}; OrganizationId={entity.OrganizationId}; ChurchId={entity.ChurchId}; Amount={entity.Amount} {entity.Currency}",
                Timestamp = DateTime.UtcNow
            },
            async () => normalizedKey == null
                ? null
                : await _context.Expenses.AsNoTracking()
                    .FirstOrDefaultAsync(e =>
                        e.ClientTransactionId == normalizedKey &&
                        ((effectiveOrganizationId.HasValue && e.OrganizationId == effectiveOrganizationId.Value) ||
                         (effectiveChurchId.HasValue && e.ChurchId == effectiveChurchId.Value)), ct),
            ct);

        return Ok(saved);
    }

    [HttpPost("expenses/{id}/submit")]
    [Authorize(Roles = AppRoles.CreatorRoles)]
    public async Task<IActionResult> SubmitExpense(long id, CancellationToken ct = default)
        => FromWorkflowResult(await _workflowService.SubmitExpenseAsync(id, User, ct), expense => Ok(expense));

    [HttpPost("expenses/{id}/verify")]
    [Authorize(Roles = AppRoles.ApproverRoles)]
    public async Task<IActionResult> VerifyExpense(long id, CancellationToken ct = default)
        => FromWorkflowResult(await _workflowService.VerifyExpenseAsync(id, User, ct),
            expense => Ok(new { message = "Expense record verified successfully.", expense }));

    [HttpPost("expenses/{id}/approve")]
    [Authorize(Roles = AppRoles.ApproverRoles)]
    public async Task<IActionResult> ApproveExpense(long id, CancellationToken ct = default)
        => FromWorkflowResult(await _workflowService.ApproveExpenseAsync(id, User, ct),
            expense => Ok(new { message = "Expense record approved successfully.", expense }));

    [HttpPost("expenses/{id}/reject")]
    [Authorize(Roles = AppRoles.ApproverRoles)]
    public async Task<IActionResult> RejectExpense(long id, [FromBody] RejectRequest? request, CancellationToken ct = default)
        => FromWorkflowResult(await _workflowService.RejectExpenseAsync(id, User, request?.Reason, ct),
            _ => Ok(new { message = "Expense record rejected.", reason = request?.Reason?.Trim() }));

    // --- APPROVED DASHBOARD TOTALS ---

    [HttpGet("totals")]
    [Authorize(Roles = AppRoles.FinancialReadRoles)]
    public async Task<IActionResult> GetApprovedTotals([FromQuery] string currency = "ETB", CancellationToken ct = default)
    {
        if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ViewFinancialRecords, ct))
            return ForbiddenPermission(AppPermissions.ViewFinancialRecords);

        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        var scopedOrgIds = await _scopeService.GetScopedOrganizationIdsAsync(User, ct);
        var normalizedCurrency = NormalizeCurrency(currency);

        var incomeQuery = _context.IncomeRecords.AsNoTracking()
            .Where(i => i.Status == TransactionStatuses.Approved && i.Currency == normalizedCurrency);
        var expenseQuery = _context.Expenses.AsNoTracking()
            .Where(e => e.Status == TransactionStatuses.Approved && e.Currency == normalizedCurrency);

        if (scopedChurchIds != null || scopedOrgIds != null)
        {
            var churchIds = scopedChurchIds ?? Array.Empty<long>();
            var orgIds = scopedOrgIds ?? Array.Empty<long>();
            if (churchIds.Count == 0 && orgIds.Count == 0)
            {
                if (scope.Role == AppRoles.Cashier)
                {
                    incomeQuery = incomeQuery.Where(i => i.CreatedBy == scope.UserId);
                    expenseQuery = expenseQuery.Where(e => e.RequestedBy == scope.UserId);
                }
                else
                {
                    return Ok(new { currency = normalizedCurrency, approvedIncome = 0m, approvedExpenses = 0m, approvedBalance = 0m });
                }
            }
            else
            {
                incomeQuery = incomeQuery.Where(i =>
                    (i.OrganizationId.HasValue && orgIds.Contains(i.OrganizationId.Value)) ||
                    (i.ChurchId.HasValue && churchIds.Contains(i.ChurchId.Value)));
                expenseQuery = expenseQuery.Where(e =>
                    (e.OrganizationId.HasValue && orgIds.Contains(e.OrganizationId.Value)) ||
                    (e.ChurchId.HasValue && churchIds.Contains(e.ChurchId.Value)));
            }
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
        if (scope.Role != AppRoles.Member && _permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ViewFinancialRecords, ct))
            return ForbiddenPermission(AppPermissions.ViewFinancialRecords);

        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        IQueryable<MemberContribution> query = _context.MemberContributions.AsNoTracking();

        if (scope.Role == AppRoles.Member)
        {
            query = query.Where(c => c.MemberId == scope.UserId);
        }
        else if (scopedChurchIds != null)
        {
            if (scopedChurchIds.Count == 0) return Ok(Array.Empty<MemberContribution>());
            query = query.Where(c => scopedChurchIds.Contains(c.ChurchId));
        }

        if (scope.Role != AppRoles.Member && memberId.HasValue)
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
        if (scope.Role != AppRoles.Member && _permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ViewFinancialRecords, ct))
            return ForbiddenPermission(AppPermissions.ViewFinancialRecords);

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
    [Authorize(Roles = $"{AppRoles.Treasurer},{AppRoles.ChurchAdmin},{AppRoles.SynodAdmin},{AppRoles.Member}")]
    public async Task<IActionResult> RecordContribution([FromBody] CreateContributionRequest request, CancellationToken ct = default)
    {
        var isMemberActor = User.IsInRole(AppRoles.Member);
        UserScope? scope;
        if (isMemberActor)
        {
            scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized();
            if (request.Amount <= 0)
                return BadRequest(new { code = "INVALID_AMOUNT", message = "Amount must be greater than zero." });
            if (request.MemberId != scope.UserId)
                return StatusCode(StatusCodes.Status403Forbidden, new { code = "MEMBER_SCOPE_FORBIDDEN", message = "Members can only submit contributions for their own account." });

            if (request.Category.Trim().Equals("Tithe", StringComparison.OrdinalIgnoreCase))
            {
                if (!scope.ChurchId.HasValue || request.ChurchId != scope.ChurchId.Value)
                    return StatusCode(StatusCodes.Status403Forbidden, new { code = "TITHE_LOCAL_CHURCH_ONLY", message = "Tithe (Asrat) can only be given to your assigned local church." });
            }

            var targetChurchActive = await _context.Churches.AsNoTracking()
                .AnyAsync(c => c.Id == request.ChurchId && c.Status == "ACTIVE", ct);
            if (!targetChurchActive)
                return BadRequest(new { code = "INVALID_CHURCH", message = "Selected church is not available for contributions." });

            var memberExists = await _context.Users.AsNoTracking()
                .AnyAsync(u => u.Id == request.MemberId, ct);
            if (!memberExists)
                return BadRequest(new { code = "INVALID_MEMBER", message = "Member account not found." });
        }
        else
        {
            if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.RecordIncome, ct))
                return ForbiddenPermission(AppPermissions.RecordIncome);

            var (validatedScope, _, _, error) = await ValidateTransactionCreateScopeAsync(
                request.ChurchId, null, request.Amount, "record contributions", ct);
            if (error != null) return error;
            scope = validatedScope;

            var memberValid = await _context.Users.AnyAsync(
                u => u.Id == request.MemberId && u.ChurchId == request.ChurchId,
                ct);
            if (!memberValid)
            {
                return BadRequest(new { code = "INVALID_MEMBER", message = "Member does not belong to the specified church." });
            }
        }

        var normalizedKey = NormalizeKey(request.ClientTransactionId);
        if (normalizedKey != null)
        {
            var existing = await _context.MemberContributions.AsNoTracking()
                .FirstOrDefaultAsync(c => c.ChurchId == request.ChurchId && c.ClientTransactionId == normalizedKey, ct);
            if (existing != null) return Ok(existing);
        }

        var initialStatus = isMemberActor ? "SUBMITTED" : ResolveInitialStatus(request.Status);
        var contributionOrgId = await _context.Organizations.AsNoTracking()
            .Where(o => o.OrganizationType == OrganizationTypes.LocalChurch && o.LegacyChurchId == request.ChurchId && o.Status != "INACTIVE")
            .Select(o => (long?)o.Id)
            .FirstOrDefaultAsync(ct);
        var contribution = new MemberContribution
        {
            ChurchId = request.ChurchId,
            OrganizationId = contributionOrgId,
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

        var saved = await IdempotencyHelper.CreateAtomicWithIdempotencyAsync(
            _context,
            contribution,
            entity => new AuditLog
            {
                UserId = scope.UserId,
                Action = $"CONTRIBUTION_{initialStatus}",
                TableName = "MemberContributions",
                RecordId = entity.Id,
                Details = $"Role={scope.Role}; ChurchId={entity.ChurchId}; MemberId={entity.MemberId}; Amount={entity.Amount} {entity.Currency}",
                Timestamp = DateTime.UtcNow
            },
            async () => normalizedKey == null
                ? null
                : await _context.MemberContributions.AsNoTracking()
                    .FirstOrDefaultAsync(c => c.ChurchId == request.ChurchId && c.ClientTransactionId == normalizedKey, ct),
            ct);

        return Ok(saved);
    }

    [HttpPost("contributions/{id}/verify")]
    [Authorize(Roles = AppRoles.ApproverRoles)]
    public async Task<IActionResult> VerifyContribution(long id, CancellationToken ct = default)
        => FromWorkflowResult(await _workflowService.VerifyContributionAsync(id, User, ct),
            contribution => Ok(new { message = "Contribution verified successfully.", contribution }));

    [HttpPost("contributions/{id}/approve")]
    [Authorize(Roles = AppRoles.ApproverRoles)]
    public async Task<IActionResult> ApproveContribution(long id, CancellationToken ct = default)
        => FromWorkflowResult(await _workflowService.ApproveContributionAsync(id, User, ct),
            contribution => Ok(new { message = "Contribution approved successfully.", contribution }));

    [HttpPost("contributions/{id}/reject")]
    [Authorize(Roles = AppRoles.ApproverRoles)]
    public async Task<IActionResult> RejectContribution(long id, [FromBody] RejectRequest? request, CancellationToken ct = default)
        => FromWorkflowResult(await _workflowService.RejectContributionAsync(id, User, request?.Reason, ct),
            _ => Ok(new { message = "Contribution rejected.", reason = request?.Reason?.Trim() }));

    // --- AUTHORIZED EDITING (DRAFT / REJECTED ONLY) ---

    [HttpPut("income/{id:long}")]
    [Authorize(Roles = AppRoles.CreatorRoles)]
    public async Task<IActionResult> UpdateIncome(long id, [FromBody] UpdateIncomeRequest request, CancellationToken ct = default)
    {
        if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.EditFinancialRecords, ct))
            return ForbiddenPermission(AppPermissions.EditFinancialRecords);

        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var income = await _context.IncomeRecords.FindAsync(new object[] { id }, ct);
        if (income == null) return NotFound(new { message = "Income record not found." });
        var canAccessIncome = (income.OrganizationId.HasValue && await _scopeService.CanAccessOrganizationAsync(User, income.OrganizationId.Value, ct)) ||
                              (income.ChurchId.HasValue && await _scopeService.CanAccessChurchAsync(User, income.ChurchId.Value, ct));
        if (!canAccessIncome)
            return ForbiddenChurch("You are not authorized to edit income for this organization.");
        if (income.Status is not (TransactionStatuses.Draft or TransactionStatuses.Rejected))
            return InvalidState($"Approved or submitted income records cannot be edited. Current status: {income.Status}.");
        if (request.Amount <= 0)
            return BadRequest(new { code = "INVALID_AMOUNT", message = "Amount must be greater than zero." });

        var previousAmount = income.Amount;
        income.Amount = request.Amount;
        income.Source = request.Source.Trim();
        income.Category = request.Category.Trim();
        income.Description = request.Description;

        AddAuditLog(scope.UserId, "INCOME_MODIFIED", "IncomeRecords", income.Id,
            $"Role={scope.Role}; ChurchId={income.ChurchId}; OldAmount={previousAmount}; NewAmount={income.Amount} {income.Currency}");
        await _context.SaveChangesAsync(ct);
        return Ok(income);
    }

    [HttpPut("expenses/{id:long}")]
    [Authorize(Roles = AppRoles.CreatorRoles)]
    public async Task<IActionResult> UpdateExpense(long id, [FromBody] UpdateExpenseRequest request, CancellationToken ct = default)
    {
        if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.EditFinancialRecords, ct))
            return ForbiddenPermission(AppPermissions.EditFinancialRecords);

        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var expense = await _context.Expenses.FindAsync(new object[] { id }, ct);
        if (expense == null) return NotFound(new { message = "Expense record not found." });
        var canAccessExpense = (expense.OrganizationId.HasValue && await _scopeService.CanAccessOrganizationAsync(User, expense.OrganizationId.Value, ct)) ||
                               (expense.ChurchId.HasValue && await _scopeService.CanAccessChurchAsync(User, expense.ChurchId.Value, ct));
        if (!canAccessExpense)
            return ForbiddenChurch("You are not authorized to edit expenses for this organization.");
        if (expense.Status is not (TransactionStatuses.Draft or TransactionStatuses.Rejected))
            return InvalidState($"Approved or submitted expense records cannot be edited. Current status: {expense.Status}.");
        if (request.Amount <= 0)
            return BadRequest(new { code = "INVALID_AMOUNT", message = "Amount must be greater than zero." });

        var previousAmount = expense.Amount;
        expense.Amount = request.Amount;
        expense.Recipient = request.Recipient.Trim();
        expense.Category = request.Category.Trim();
        expense.Description = request.Description;

        AddAuditLog(scope.UserId, "EXPENSE_MODIFIED", "Expenses", expense.Id,
            $"Role={scope.Role}; ChurchId={expense.ChurchId}; OldAmount={previousAmount}; NewAmount={expense.Amount} {expense.Currency}");
        await _context.SaveChangesAsync(ct);
        return Ok(expense);
    }

    // --- FINANCIAL AUDIT WITH SEPARATION OF DUTIES ---

    [HttpPost("audit/{recordType}/{id:long}")]
    [Authorize(Roles = AppRoles.AuditReadRoles)]
    public async Task<IActionResult> AuditTransaction(
        string recordType,
        long id,
        [FromBody] AuditTransactionRequest? request = null,
        CancellationToken ct = default)
    {
        if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.AuditFinances, ct))
            return ForbiddenPermission(AppPermissions.AuditFinances);

        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var normalizedType = recordType.Trim().ToLowerInvariant();
        long churchId;
        long actorCreatorId;
        long? actorApproverId;
        string tableName;
        string actionName;

        switch (normalizedType)
        {
            case "income":
                var inc = await _context.IncomeRecords.AsNoTracking().FirstOrDefaultAsync(i => i.Id == id, ct);
                if (inc == null) return NotFound(new { message = "Income record not found." });
                churchId = inc.ChurchId ?? 0;
                actorCreatorId = inc.CreatedBy;
                actorApproverId = inc.ApprovedBy;
                tableName = "IncomeRecords";
                actionName = "INCOME_AUDITED";
                break;
            case "expense":
            case "expenses":
                var exp = await _context.Expenses.AsNoTracking().FirstOrDefaultAsync(e => e.Id == id, ct);
                if (exp == null) return NotFound(new { message = "Expense record not found." });
                churchId = exp.ChurchId ?? 0;
                actorCreatorId = exp.RequestedBy;
                actorApproverId = exp.ApprovedBy;
                tableName = "Expenses";
                actionName = "EXPENSE_AUDITED";
                break;
            case "contribution":
            case "contributions":
                var contrib = await _context.MemberContributions.AsNoTracking().FirstOrDefaultAsync(c => c.Id == id, ct);
                if (contrib == null) return NotFound(new { message = "Contribution record not found." });
                churchId = contrib.ChurchId;
                actorCreatorId = contrib.CreatedBy;
                actorApproverId = contrib.ApprovedBy;
                tableName = "MemberContributions";
                actionName = "CONTRIBUTION_AUDITED";
                break;
            default:
                return BadRequest(new { code = "INVALID_RECORD_TYPE", message = "Supported record types: income, expense, contribution." });
        }

        if (!await _scopeService.CanAccessChurchAsync(User, churchId, ct))
            return ForbiddenChurch("You are not authorized to audit transactions for this church.");

        if (actorApproverId == scope.UserId || actorCreatorId == scope.UserId)
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "SELF_AUDIT_NOT_ALLOWED",
                message = "Separation of duties violation: An auditor cannot audit a transaction they created or approved."
            });
        }

        AddAuditLog(scope.UserId, actionName, tableName, id,
            $"Role={scope.Role}; ChurchId={churchId}; Notes={request?.Notes?.Trim()}");
        await _context.SaveChangesAsync(ct);

        return Ok(new { message = "Transaction audited successfully.", recordType = normalizedType, id });
    }

    // --- AUDIT LOG VIEWING (FR-019) ---

    [HttpGet("audit-logs")]
    [Authorize(Roles = AppRoles.AuditReadRoles)]
    public async Task<IActionResult> GetAuditLogs(
        [FromQuery] int page = 1,
        [FromQuery] int pageSize = 50,
        CancellationToken ct = default)
    {
        if (_permissionService != null && !await _permissionService.HasPermissionAsync(User, AppPermissions.ViewAuditLogs, ct))
            return ForbiddenPermission(AppPermissions.ViewAuditLogs);

        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();

        var scopedChurchIds = await _scopeService.GetScopedChurchIdsAsync(User, ct);
        IQueryable<AuditLog> query = _context.AuditLogs.AsNoTracking();

        if (scopedChurchIds != null)
        {
            if (scopedChurchIds.Count == 0) return Ok(Array.Empty<AuditLog>());

            var userQuery = _context.Users.AsNoTracking()
                .Where(u => u.ChurchId.HasValue && scopedChurchIds.Contains(u.ChurchId.Value));

            var scopedUserIds = await userQuery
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

    private async Task<(UserScope? Scope, long? EffectiveChurchId, long? EffectiveOrganizationId, IActionResult? Error)> ValidateTransactionCreateScopeAsync(
        long? requestedChurchId, long? requestedOrganizationId, decimal amount, string actionVerb, CancellationToken ct)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return (null, null, null, Unauthorized());

        if (amount <= 0)
        {
            return (null, null, null, BadRequest(new { code = "INVALID_AMOUNT", message = "Amount must be greater than zero." }));
        }

        if (scope.OrganizationType == OrganizationTypes.LocalChurch)
        {
            if (!scope.ChurchId.HasValue)
                return (null, null, null, ForbiddenChurch($"You are not authorized to {actionVerb} without an assigned church."));

            if (requestedChurchId.HasValue && requestedChurchId.Value > 0 && requestedChurchId.Value != scope.ChurchId.Value)
                return (null, null, null, ForbiddenChurch($"You are not authorized to {actionVerb} for another church."));

            var orgId = scope.OrganizationId ?? await _context.Organizations.AsNoTracking()
                .Where(o => o.OrganizationType == OrganizationTypes.LocalChurch && o.LegacyChurchId == scope.ChurchId.Value && o.Status != "INACTIVE")
                .Select(o => (long?)o.Id)
                .FirstOrDefaultAsync(ct);

            return (scope, scope.ChurchId.Value, orgId, null);
        }

        if (requestedChurchId.HasValue && requestedChurchId.Value > 0)
        {
            if (!await _scopeService.CanAccessChurchAsync(User, requestedChurchId.Value, ct))
            {
                return (null, null, null, ForbiddenChurch($"You are not authorized to {actionVerb} for this church."));
            }

            var orgId = await _context.Organizations.AsNoTracking()
                .Where(o => o.OrganizationType == OrganizationTypes.LocalChurch && o.LegacyChurchId == requestedChurchId.Value && o.Status != "INACTIVE")
                .Select(o => (long?)o.Id)
                .FirstOrDefaultAsync(ct);

            return (scope, requestedChurchId.Value, orgId ?? scope.OrganizationId, null);
        }

        var targetOrgId = requestedOrganizationId ?? scope.OrganizationId;
        if (!targetOrgId.HasValue || !await _scopeService.CanAccessOrganizationAsync(User, targetOrgId.Value, ct))
        {
            return (null, null, null, ForbiddenChurch($"You are not authorized to {actionVerb} for this organization."));
        }

        return (scope, null, targetOrgId.Value, null);
    }

    private IActionResult FromWorkflowResult<T>(WorkflowActionResult<T> result, Func<T, IActionResult> onSuccess)
    {
        if (result.Succeeded && result.Entity != null)
        {
            return onSuccess(result.Entity);
        }

        if (result.StatusCode == StatusCodes.Status401Unauthorized) return Unauthorized();
        if (result.StatusCode == StatusCodes.Status404NotFound) return NotFound(new { message = result.ErrorMessage });
        return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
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

    private IActionResult ForbiddenDepartment(string message) =>
        StatusCode(StatusCodes.Status403Forbidden, new { code = "DEPARTMENT_SCOPE_FORBIDDEN", message });

    private IActionResult ForbiddenPermission(string permission) =>
        StatusCode(StatusCodes.Status403Forbidden, new { code = "PERMISSION_DENIED", message = $"{permission} permission is required." });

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

    // --- AUTHORIZED EXCHANGE RATES (Finding 22) ---

    [HttpGet("exchange-rates")]
    public async Task<IActionResult> GetAuthorizedExchangeRates(CancellationToken ct = default)
    {
        var now = DateTime.UtcNow;
        var rates = await _context.CurrencyRates
            .AsNoTracking()
            .Where(r => r.IsActive)
            .OrderBy(r => r.CurrencyCode)
            .Select(r => new
            {
                currencyCode = r.CurrencyCode,
                rateToEtb = r.RateToEtb,
                source = r.Source,
                lastUpdatedUtc = r.LastUpdated,
                isStale = (now - r.LastUpdated) > TimeSpan.FromHours(24)
            })
            .ToListAsync(ct);

        return Ok(rates);
    }

    [HttpPut("exchange-rates")]
    [Authorize(Roles = AppRoles.Admin)]
    public async Task<IActionResult> UpsertAuthorizedExchangeRate(
        [FromBody] UpsertExchangeRateRequest request,
        CancellationToken ct = default)
    {
        var scope = _scopeService.GetUserScope(User);
        if (scope == null) return Unauthorized();
        if (!_scopeService.IsPatriarchateStaff(User))
        {
            return StatusCode(StatusCodes.Status403Forbidden, new
            {
                code = "PATRIARCHATE_SCOPE_REQUIRED",
                message = "Exchange rate updates are restricted to Patriarchate admins."
            });
        }

        var code = SupportedCurrencies.Normalize(request.CurrencyCode);
        if (!SupportedCurrencies.IsSupported(code) || code == SupportedCurrencies.Etb)
        {
            return BadRequest(new { code = "UNSUPPORTED_CURRENCY", message = "Specify a supported foreign currency (USD, EUR, GBP)." });
        }
        if (request.RateToEtb <= 0)
        {
            return BadRequest(new { code = "INVALID_RATE", message = "Exchange rate must be greater than zero." });
        }

        var source = string.IsNullOrWhiteSpace(request.Source) ? "SYNOD_TREASURY" : request.Source.Trim();
        var existing = await _context.CurrencyRates.FirstOrDefaultAsync(r => r.CurrencyCode == code, ct);
        if (existing == null)
        {
            existing = new CurrencyRate
            {
                CurrencyCode = code,
                RateToEtb = request.RateToEtb,
                Source = source,
                IsActive = true,
                LastUpdated = DateTime.UtcNow
            };
            _context.CurrencyRates.Add(existing);
        }
        else
        {
            existing.RateToEtb = request.RateToEtb;
            existing.Source = source;
            existing.IsActive = true;
            existing.LastUpdated = DateTime.UtcNow;
        }

        AddAuditLog(scope.UserId, "EXCHANGE_RATE_UPDATED", "CurrencyRates", 0,
            $"Currency={code}; RateToEtb={request.RateToEtb}; Source={source}");
        await _context.SaveChangesAsync(ct);

        return Ok(new
        {
            currencyCode = existing.CurrencyCode,
            rateToEtb = existing.RateToEtb,
            source = existing.Source,
            lastUpdatedUtc = existing.LastUpdated,
            isStale = false
        });
    }
}

public class RejectRequest
{
    public string Reason { get; set; } = string.Empty;
}

public class UpsertExchangeRateRequest
{
    public string CurrencyCode { get; set; } = string.Empty;
    public decimal RateToEtb { get; set; }
    public string? Source { get; set; }
}
