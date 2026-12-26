using System.Security.Claims;
using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using Microsoft.EntityFrameworkCore;

namespace EOC.Finance.API.Services;

public sealed record WorkflowActionResult<T>(
    bool Succeeded,
    int StatusCode,
    string? ErrorCode,
    string? ErrorMessage,
    T? Entity);

public interface IApprovalWorkflowService
{
    Task<WorkflowActionResult<Income>> SubmitIncomeAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default);
    Task<WorkflowActionResult<Income>> VerifyIncomeAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default);
    Task<WorkflowActionResult<Income>> ApproveIncomeAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default);
    Task<WorkflowActionResult<Income>> RejectIncomeAsync(long id, ClaimsPrincipal actor, string? reason, CancellationToken ct = default);

    Task<WorkflowActionResult<Expense>> SubmitExpenseAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default);
    Task<WorkflowActionResult<Expense>> VerifyExpenseAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default);
    Task<WorkflowActionResult<Expense>> ApproveExpenseAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default);
    Task<WorkflowActionResult<Expense>> RejectExpenseAsync(long id, ClaimsPrincipal actor, string? reason, CancellationToken ct = default);

    Task<WorkflowActionResult<MemberContribution>> VerifyContributionAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default);
    Task<WorkflowActionResult<MemberContribution>> ApproveContributionAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default);
    Task<WorkflowActionResult<MemberContribution>> RejectContributionAsync(long id, ClaimsPrincipal actor, string? reason, CancellationToken ct = default);
}

/// <summary>
/// Single authoritative approval workflow for Income, Expense, and MemberContribution records.
/// Enforces church/diocese scope, role authorization, Draft -> Submitted -> Approved/Rejected transitions,
/// separation of duties (no self-approval), mandatory rejection reasons, concurrency, and transactional audit logging.
/// </summary>
public sealed class ApprovalWorkflowService : IApprovalWorkflowService
{
    private readonly AppDbContext _context;
    private readonly IChurchScopeService _scopeService;
    private readonly IPermissionService? _permissionService;

    public ApprovalWorkflowService(
        AppDbContext context,
        IChurchScopeService scopeService,
        IPermissionService? permissionService = null)
    {
        _context = context;
        _scopeService = scopeService;
        _permissionService = permissionService;
    }

    public async Task<WorkflowActionResult<Income>> SubmitIncomeAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default)
    {
        var income = await _context.IncomeRecords.FindAsync(new object[] { id }, ct);
        if (income == null) return NotFound<Income>("Income record not found.");

        return await SubmitEntityAsync(
            income, income.ChurchId, income.OrganizationId, income.Status, "income", "INCOME_SUBMITTED", "IncomeRecords", income.Id,
            () => income.Status = TransactionStatuses.Submitted, ct, actor);
    }

    public async Task<WorkflowActionResult<Income>> VerifyIncomeAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default)
    {
        var income = await _context.IncomeRecords.FindAsync(new object[] { id }, ct);
        if (income == null) return NotFound<Income>("Income record not found.");

        return await VerifyEntityAsync(
            income, income.ChurchId, income.OrganizationId, income.Status, income.CreatedBy, "income",
            "INCOME_VERIFIED", "IncomeRecords", income.Id,
            $"Amount={income.Amount} {income.Currency}",
            verifierId =>
            {
                income.VerifiedBy = verifierId;
                income.VerifiedAtUtc = DateTime.UtcNow;
                income.Status = TransactionStatuses.Verified;
            },
            "This income record was modified by another user.", ct, actor);
    }

    public async Task<WorkflowActionResult<Income>> ApproveIncomeAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default)
    {
        var income = await _context.IncomeRecords.FindAsync(new object[] { id }, ct);
        if (income == null) return NotFound<Income>("Income record not found.");

        return await ApproveEntityAsync(
            income, income.ChurchId, income.OrganizationId, income.Status, income.CreatedBy, income.VerifiedBy, "income", "INCOME_APPROVED", "IncomeRecords", income.Id,
            $"Amount={income.Amount} {income.Currency}",
            approverId => { income.ApprovedBy = approverId; income.Status = TransactionStatuses.Approved; },
            "This income record was modified by another user.", ct, actor);
    }

    public async Task<WorkflowActionResult<Income>> RejectIncomeAsync(long id, ClaimsPrincipal actor, string? reason, CancellationToken ct = default)
    {
        var income = await _context.IncomeRecords.FindAsync(new object[] { id }, ct);
        if (income == null) return NotFound<Income>("Income record not found.");

        return await RejectEntityAsync(
            income, income.ChurchId, income.OrganizationId, income.Status, income.CreatedBy, reason, "income", "INCOME_REJECTED", "IncomeRecords", income.Id,
            _ => { income.Status = TransactionStatuses.Rejected; },
            "This income record was modified by another user.", ct, actor);
    }

    public async Task<WorkflowActionResult<Expense>> SubmitExpenseAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default)
    {
        var expense = await _context.Expenses.FindAsync(new object[] { id }, ct);
        if (expense == null) return NotFound<Expense>("Expense record not found.");

        return await SubmitEntityAsync(
            expense, expense.ChurchId, expense.OrganizationId, expense.Status, "expenses", "EXPENSE_SUBMITTED", "Expenses", expense.Id,
            () => expense.Status = TransactionStatuses.Submitted, ct, actor);
    }

    public async Task<WorkflowActionResult<Expense>> VerifyExpenseAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default)
    {
        var expense = await _context.Expenses.FindAsync(new object[] { id }, ct);
        if (expense == null) return NotFound<Expense>("Expense record not found.");

        return await VerifyEntityAsync(
            expense, expense.ChurchId, expense.OrganizationId, expense.Status, expense.RequestedBy, "expenses",
            "EXPENSE_VERIFIED", "Expenses", expense.Id,
            $"Amount={expense.Amount} {expense.Currency}",
            verifierId =>
            {
                expense.VerifiedBy = verifierId;
                expense.VerifiedAtUtc = DateTime.UtcNow;
                expense.Status = TransactionStatuses.Verified;
            },
            "This expense record was modified by another user.", ct, actor);
    }

    public async Task<WorkflowActionResult<Expense>> ApproveExpenseAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default)
    {
        var expense = await _context.Expenses.FindAsync(new object[] { id }, ct);
        if (expense == null) return NotFound<Expense>("Expense record not found.");

        return await ApproveEntityAsync(
            expense, expense.ChurchId, expense.OrganizationId, expense.Status, expense.RequestedBy, expense.VerifiedBy, "expenses", "EXPENSE_APPROVED", "Expenses", expense.Id,
            $"Amount={expense.Amount} {expense.Currency}",
            approverId => { expense.ApprovedBy = approverId; expense.Status = TransactionStatuses.Approved; },
            "This expense record was modified by another user.", ct, actor);
    }

    public async Task<WorkflowActionResult<Expense>> RejectExpenseAsync(long id, ClaimsPrincipal actor, string? reason, CancellationToken ct = default)
    {
        var expense = await _context.Expenses.FindAsync(new object[] { id }, ct);
        if (expense == null) return NotFound<Expense>("Expense record not found.");

        return await RejectEntityAsync(
            expense, expense.ChurchId, expense.OrganizationId, expense.Status, expense.RequestedBy, reason, "expenses", "EXPENSE_REJECTED", "Expenses", expense.Id,
            trimmed => { expense.Status = TransactionStatuses.Rejected; expense.RejectionReason = trimmed; },
            "This expense record was modified by another user.", ct, actor);
    }

    public async Task<WorkflowActionResult<MemberContribution>> VerifyContributionAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default)
    {
        var contribution = await _context.MemberContributions.FindAsync(new object[] { id }, ct);
        if (contribution == null) return NotFound<MemberContribution>("Contribution record not found.");

        return await VerifyEntityAsync(
            contribution, contribution.ChurchId, contribution.OrganizationId, contribution.Status, contribution.CreatedBy, "contributions",
            "CONTRIBUTION_VERIFIED", "MemberContributions", contribution.Id,
            $"MemberId={contribution.MemberId}; Amount={contribution.Amount} {contribution.Currency}",
            verifierId =>
            {
                contribution.VerifiedBy = verifierId;
                contribution.VerifiedAtUtc = DateTime.UtcNow;
                contribution.Status = TransactionStatuses.Verified;
            },
            "This contribution record was modified by another user.", ct, actor);
    }

    public async Task<WorkflowActionResult<MemberContribution>> ApproveContributionAsync(long id, ClaimsPrincipal actor, CancellationToken ct = default)
    {
        var contribution = await _context.MemberContributions.FindAsync(new object[] { id }, ct);
        if (contribution == null) return NotFound<MemberContribution>("Contribution record not found.");

        return await ApproveEntityAsync(
            contribution, contribution.ChurchId, contribution.OrganizationId, contribution.Status, contribution.CreatedBy, contribution.VerifiedBy, "contributions",
            "CONTRIBUTION_APPROVED", "MemberContributions", contribution.Id,
            $"MemberId={contribution.MemberId}; Amount={contribution.Amount} {contribution.Currency}",
            approverId => { contribution.ApprovedBy = approverId; contribution.Status = TransactionStatuses.Approved; },
            "This contribution record was modified by another user.", ct, actor);
    }

    public async Task<WorkflowActionResult<MemberContribution>> RejectContributionAsync(long id, ClaimsPrincipal actor, string? reason, CancellationToken ct = default)
    {
        var contribution = await _context.MemberContributions.FindAsync(new object[] { id }, ct);
        if (contribution == null) return NotFound<MemberContribution>("Contribution record not found.");

        return await RejectEntityAsync(
            contribution, contribution.ChurchId, contribution.OrganizationId, contribution.Status, contribution.CreatedBy, reason, "contributions",
            "CONTRIBUTION_REJECTED", "MemberContributions", contribution.Id,
            trimmed => { contribution.Status = TransactionStatuses.Rejected; contribution.RejectionReason = trimmed; },
            "This contribution record was modified by another user.", ct, actor);
    }

    private async Task<bool> CanAccessTargetAsync(ClaimsPrincipal actor, long? churchId, long? organizationId, CancellationToken ct)
    {
        if (organizationId.HasValue && await _scopeService.CanAccessOrganizationAsync(actor, organizationId.Value, ct))
            return true;
        if (churchId.HasValue && await _scopeService.CanAccessChurchAsync(actor, churchId.Value, ct))
            return true;
        return false;
    }

    private async Task<WorkflowActionResult<T>> SubmitEntityAsync<T>(
        T entity, long? churchId, long? organizationId, string currentStatus, string entityLabel,
        string auditAction, string tableName, long recordId, Action applySubmit,
        CancellationToken ct, ClaimsPrincipal actor)
    {
        var scope = _scopeService.GetUserScope(actor);
        if (scope == null) return Fail<T>(401, "UNAUTHORIZED", "Invalid user token claims.");
        if (!AppRoles.IsCreatorRole(scope.Role))
            return Fail<T>(403, "ROLE_FORBIDDEN", $"Your role is not authorized to submit {entityLabel}.");
        if (!await CanAccessTargetAsync(actor, churchId, organizationId, ct))
            return Fail<T>(403, "CHURCH_SCOPE_FORBIDDEN", $"You are not authorized to submit {entityLabel} for this organization.");
        if (!string.Equals(currentStatus, TransactionStatuses.Draft, StringComparison.OrdinalIgnoreCase))
            return Fail<T>(409, "INVALID_TRANSACTION_STATE", $"Only DRAFT records can be submitted. Current status: {currentStatus}.");

        applySubmit();
        return await PersistTransitionAsync(
            entity, scope.UserId, auditAction, tableName, recordId,
            $"Role={scope.Role}; ChurchId={churchId}; OrganizationId={organizationId}",
            $"This {entityLabel} record was modified by another user.", ct);
    }

    private async Task<(UserScope? Scope, WorkflowActionResult<T>? Error)> ValidateReviewActorAsync<T>(
        ClaimsPrincipal actor,
        long? churchId,
        long? organizationId,
        string actionVerb,
        string entityLabel,
        string requiredPermission,
        CancellationToken ct)
    {
        var scope = _scopeService.GetUserScope(actor);
        if (scope == null) return (null, Fail<T>(401, "UNAUTHORIZED", "Invalid user token claims."));
        if (!AppRoles.IsApproverRole(scope.Role))
            return (null, Fail<T>(403, "ROLE_FORBIDDEN", $"Your role is not authorized to {actionVerb} {entityLabel}."));
        if (!await CanAccessTargetAsync(actor, churchId, organizationId, ct))
            return (null, Fail<T>(403, "CHURCH_SCOPE_FORBIDDEN", $"You are not authorized to {actionVerb} {entityLabel} for this organization."));
        if (_permissionService != null && !await _permissionService.HasPermissionAsync(actor, requiredPermission, ct))
            return (null, Fail<T>(403, "PERMISSION_DENIED", $"{requiredPermission} permission is required."));
        return (scope, null);
    }

    private void AddDecisionNotification(long createdBy, long? churchId, string title, string message, string type)
    {
        if (createdBy <= 0) return;
        _context.Notifications.Add(new Notification
        {
            UserId = createdBy,
            ChurchId = churchId,
            Title = title,
            Message = message,
            Type = type,
            IsRead = false,
            CreatedAt = DateTime.UtcNow
        });
    }

    private async Task<WorkflowActionResult<T>> VerifyEntityAsync<T>(
        T entity, long? churchId, long? organizationId, string currentStatus, long createdBy, string entityLabel,
        string auditAction, string tableName, long recordId, string extraAuditDetails,
        Action<long> applyVerify, string concurrencyMessage,
        CancellationToken ct, ClaimsPrincipal actor)
    {
        var (scope, error) = await ValidateReviewActorAsync<T>(
            actor, churchId, organizationId, "verify", entityLabel, AppPermissions.VerifyTransactions, ct);
        if (error != null) return error;
        if (createdBy == scope!.UserId)
            return Fail<T>(403, "SELF_VERIFICATION_NOT_ALLOWED", "Separation of duties violation: Creator cannot verify their own transaction.");
        if (!string.Equals(currentStatus, TransactionStatuses.Submitted, StringComparison.OrdinalIgnoreCase) &&
            !string.Equals(currentStatus, TransactionStatuses.Pending, StringComparison.OrdinalIgnoreCase))
            return Fail<T>(409, "INVALID_TRANSACTION_STATE", $"Only SUBMITTED or PENDING records can be verified. Current status: {currentStatus}.");

        applyVerify(scope.UserId);
        AddDecisionNotification(
            createdBy, churchId,
            "Transaction Verified",
            $"Your {entityLabel} record #{recordId} has been verified and is awaiting final approval.",
            "VERIFICATION_DECISION");
        return await PersistTransitionAsync(
            entity, scope.UserId, auditAction, tableName, recordId,
            $"Role={scope.Role}; ChurchId={churchId}; OrganizationId={organizationId}; {extraAuditDetails}",
            concurrencyMessage, ct);
    }

    private async Task<WorkflowActionResult<T>> ApproveEntityAsync<T>(
        T entity, long? churchId, long? organizationId, string currentStatus, long createdBy, long? verifiedBy, string entityLabel,
        string auditAction, string tableName, long recordId, string extraAuditDetails,
        Action<long> applyApprove, string concurrencyMessage,
        CancellationToken ct, ClaimsPrincipal actor)
    {
        var (scope, error) = await ValidateReviewActorAsync<T>(
            actor, churchId, organizationId, "approve", entityLabel, AppPermissions.ApproveTransactions, ct);
        if (error != null) return error;
        if (createdBy == scope!.UserId)
            return Fail<T>(403, "SELF_APPROVAL_NOT_ALLOWED", "Separation of duties violation: Creator cannot approve their own transaction.");
        if (verifiedBy.HasValue && verifiedBy.Value == scope.UserId)
            return Fail<T>(403, "SELF_APPROVAL_OF_VERIFIED_NOT_ALLOWED", "Separation of duties violation: Verifier cannot also perform final approval on the same transaction.");
        if (!TransactionStatuses.IsReviewable(currentStatus))
            return Fail<T>(409, "INVALID_TRANSACTION_STATE", $"Only SUBMITTED, PENDING, or VERIFIED records can be approved. Current status: {currentStatus}.");

        applyApprove(scope.UserId);
        AddDecisionNotification(
            createdBy, churchId,
            "Transaction Approved",
            $"Your {entityLabel} record #{recordId} has been approved.",
            "APPROVAL_DECISION");
        return await PersistTransitionAsync(
            entity, scope.UserId, auditAction, tableName, recordId,
            $"Role={scope.Role}; ChurchId={churchId}; OrganizationId={organizationId}; {extraAuditDetails}",
            concurrencyMessage, ct);
    }

    private async Task<WorkflowActionResult<T>> RejectEntityAsync<T>(
        T entity, long? churchId, long? organizationId, string currentStatus, long createdBy, string? reason, string entityLabel,
        string auditAction, string tableName, long recordId, Action<string> applyReject,
        string concurrencyMessage, CancellationToken ct, ClaimsPrincipal actor)
    {
        if (string.IsNullOrWhiteSpace(reason))
            return Fail<T>(400, "REJECTION_REASON_REQUIRED", "A non-empty rejection reason is required.");
        var (scope, error) = await ValidateReviewActorAsync<T>(
            actor, churchId, organizationId, "reject", entityLabel, AppPermissions.RejectTransactions, ct);
        if (error != null) return error;
        if (!TransactionStatuses.IsReviewable(currentStatus))
            return Fail<T>(409, "INVALID_TRANSACTION_STATE", $"Only SUBMITTED, PENDING, or VERIFIED records can be rejected. Current status: {currentStatus}.");

        var trimmedReason = reason.Trim();
        applyReject(trimmedReason);
        AddDecisionNotification(
            createdBy, churchId,
            "Transaction Rejected",
            $"Your {entityLabel} record #{recordId} was rejected: {trimmedReason}",
            "APPROVAL_DECISION");
        return await PersistTransitionAsync(
            entity, scope!.UserId, auditAction, tableName, recordId,
            $"Role={scope.Role}; ChurchId={churchId}; OrganizationId={organizationId}; Reason={trimmedReason}",
            concurrencyMessage, ct);
    }

    private async Task<WorkflowActionResult<T>> PersistTransitionAsync<T>(
        T entity, long actorUserId, string auditAction, string tableName, long recordId,
        string details, string concurrencyMessage, CancellationToken ct)
    {
        await using var tx = _context.Database.IsRelational()
            ? await _context.Database.BeginTransactionAsync(ct)
            : null;

        _context.AuditLogs.Add(new AuditLog
        {
            UserId = actorUserId,
            Action = auditAction,
            TableName = tableName,
            RecordId = recordId,
            Details = details,
            Timestamp = DateTime.UtcNow
        });

        try
        {
            await _context.SaveChangesAsync(ct);
            if (tx != null) await tx.CommitAsync(ct);
            return new WorkflowActionResult<T>(true, 200, null, null, entity);
        }
        catch (DbUpdateConcurrencyException)
        {
            return Fail<T>(409, "CONCURRENT_MODIFICATION", concurrencyMessage);
        }
    }

    private static WorkflowActionResult<T> NotFound<T>(string message) =>
        new(false, 404, "NOT_FOUND", message, default);

    private static WorkflowActionResult<T> Fail<T>(int statusCode, string code, string message) =>
        new(false, statusCode, code, message, default);
}
