using EOC.Finance.API.Constants;
using EOC.Finance.API.Data;
using EOC.Finance.API.Models;
using EOC.Finance.API.DTOs;
using Microsoft.EntityFrameworkCore;
using System;
using System.Threading.Tasks;

namespace EOC.Finance.API.Services
{
    public enum ReceiptVerificationState
    {
        Invalid,
        Missing,
        Pending,
        Reversed,
        Verified
    }

    public record PaymentVerificationResult(
        ReceiptVerificationState State,
        string ReceiptNumber,
        string? ChurchName,
        DateTime? PaymentDateUtc,
        string? StatusLabel);

    public record PaymentReceiptLookupResult(
        long ChurchId,
        long CreatedBy,
        long? MemberId,
        PaymentReceiptDto Receipt);

    public record PaymentStatusLookup(
        long ChurchId,
        long CreatedBy,
        long? MemberId,
        PaymentStatusDto Status);

    public sealed class PaymentOperationException : Exception
    {
        public int StatusCode { get; }
        public string Code { get; }

        public PaymentOperationException(int statusCode, string code, string message) : base(message)
        {
            StatusCode = statusCode;
            Code = code;
        }
    }

    public record PaymentWebhookResult(
        bool Succeeded,
        int StatusCode,
        string? ErrorCode,
        string? ErrorMessage,
        bool Duplicate);

    public interface IPaymentService
    {
        Task<PaymentReceiptDto> ProcessPaymentAsync(PaymentCreateDto dto, long currentUserId);
        Task<PaymentInitiateResponseDto> InitiatePaymentAsync(PaymentInitiateDto dto, long currentUserId, CancellationToken ct = default);
        Task<PaymentStatusLookup?> GetPaymentStatusAsync(string receiptNumber, CancellationToken ct = default);
        Task<PaymentWebhookResult> HandleProviderWebhookAsync(string provider, PaymentWebhookDto dto, CancellationToken ct = default);
        Task<PaymentVerificationResult> VerifyReceiptAsync(string receiptNumber, CancellationToken ct = default);
        Task<PaymentReceiptLookupResult?> GetReceiptForDownloadAsync(string receiptNumber, CancellationToken ct = default);
    }

    public class PaymentService : IPaymentService
    {
        private readonly AppDbContext _context;
        private readonly IConfiguration? _config;
        private readonly IPaymentGatewayRouter? _gatewayRouter;

        public PaymentService(AppDbContext context, IConfiguration? config = null, IPaymentGatewayRouter? gatewayRouter = null)
        {
            _context = context;
            _config = config;
            _gatewayRouter = gatewayRouter;
        }

        public async Task<PaymentReceiptDto> ProcessPaymentAsync(PaymentCreateDto dto, long currentUserId)
        {
            var normalizedClientTxId = string.IsNullOrWhiteSpace(dto.ClientTransactionId)
                ? null
                : dto.ClientTransactionId.Trim();

            if (normalizedClientTxId == null || !Guid.TryParse(normalizedClientTxId, out _))
            {
                throw new PaymentOperationException(
                    StatusCodes.Status400BadRequest,
                    "INVALID_CLIENT_TRANSACTION_ID",
                    "A valid UUID ClientTransactionId is required for payment processing.");
            }

            {
                var existing = await _context.Payments
                    .AsNoTracking()
                    .FirstOrDefaultAsync(p => p.ChurchId == dto.ChurchId && p.ClientTransactionId == normalizedClientTxId);
                if (existing != null)
                {
                    var existingChurch = await _context.Churches.FindAsync(existing.ChurchId);
                    var existingMember = existing.MemberId.HasValue ? await _context.Users.FindAsync(existing.MemberId.Value) : null;
                    var existingCreator = await _context.Users.FindAsync(existing.CreatedBy);
                    return new PaymentReceiptDto
                    {
                        PaymentId = existing.Id,
                        ReceiptNumber = existing.ReceiptNumber,
                        ChurchName = existingChurch?.Name ?? "Unknown Church",
                        MemberName = existingMember?.Name,
                        Amount = existing.Amount,
                        PaymentType = existing.PaymentType,
                        PaymentMethod = existing.PaymentMethod,
                        ReferenceNumber = existing.ReferenceNumber,
                        PaymentDate = existing.PaymentDate,
                        GeneratedBy = existingCreator?.Name ?? "System",
                        VerificationUrl = BuildVerificationUrl(existing.ReceiptNumber)
                    };
                }
            }

            var (normalizedCurrency, exchangeRate, finalEtbValue, normalizedRef) =
                await ValidateAndResolveRateAsync(dto.OriginalAmount, dto.CurrencyCode, dto.ChurchId, dto.ReferenceNumber, CancellationToken.None);

            string receiptNo = $"RCPT-{DateTime.UtcNow:yyyyMMdd}-{Guid.NewGuid().ToString("N")[..8].ToUpperInvariant()}";

            // Never trust client-supplied Status; all initiated payments start as Pending until provider verification.
            var payment = new Payment
            {
                Id = Guid.NewGuid(),
                PaymentType = dto.PaymentType.Trim(),
                OriginalAmount = dto.OriginalAmount,
                Amount = finalEtbValue,
                CurrencyCode = normalizedCurrency,
                ExchangeRate = exchangeRate,
                PaymentDate = DateTime.UtcNow,
                ChurchId = dto.ChurchId,
                MemberId = dto.MemberId,
                PaymentMethod = dto.PaymentMethod.Trim(),
                ReferenceNumber = normalizedRef,
                ClientTransactionId = normalizedClientTxId,
                Status = "Pending",
                CreatedBy = currentUserId,
                ReceiptNumber = receiptNo
            };

            payment = await IdempotencyHelper.CreateAtomicWithIdempotencyAsync(
                _context,
                payment,
                entity => new AuditLog
                {
                    UserId = currentUserId,
                    Action = "PAYMENT_INITIATED",
                    TableName = "Payments",
                    RecordId = entity.ChurchId,
                    Details = $"Initiated {dto.OriginalAmount} {normalizedCurrency} ({finalEtbValue} ETB) via {entity.PaymentMethod}; Receipt={entity.ReceiptNumber}; Status=Pending",
                    Timestamp = DateTime.UtcNow
                },
                async () => normalizedClientTxId == null
                    ? null
                    : await _context.Payments.AsNoTracking()
                        .FirstOrDefaultAsync(p => p.ChurchId == dto.ChurchId && p.ClientTransactionId == normalizedClientTxId));

            var church = await _context.Churches.FindAsync(dto.ChurchId);
            var member = dto.MemberId.HasValue ? await _context.Users.FindAsync(dto.MemberId.Value) : null;
            var creator = await _context.Users.FindAsync(currentUserId);

            var verificationUrl = BuildVerificationUrl(payment.ReceiptNumber);

            return new PaymentReceiptDto
            {
                PaymentId = payment.Id,
                ReceiptNumber = payment.ReceiptNumber,
                ChurchName = church?.Name ?? "Unknown Church",
                MemberName = member?.Name,
                Amount = payment.Amount,
                PaymentType = payment.PaymentType,
                PaymentMethod = payment.PaymentMethod,
                ReferenceNumber = payment.ReferenceNumber,
                PaymentDate = payment.PaymentDate,
                GeneratedBy = creator?.Name ?? "System",
                VerificationUrl = verificationUrl
            };
        }

        public async Task<PaymentVerificationResult> VerifyReceiptAsync(
            string receiptNumber,
            CancellationToken ct = default)
        {
            var normalized = (receiptNumber ?? string.Empty).Trim();
            if (string.IsNullOrWhiteSpace(normalized) ||
                normalized.Length > 64 ||
                !normalized.All(ch => char.IsLetterOrDigit(ch) || ch == '-' || ch == '_'))
            {
                return new PaymentVerificationResult(
                    ReceiptVerificationState.Invalid,
                    normalized,
                    null,
                    null,
                    "INVALID");
            }

            var payment = await _context.Payments
                .AsNoTracking()
                .FirstOrDefaultAsync(p => p.ReceiptNumber == normalized, ct);

            if (payment == null)
            {
                return new PaymentVerificationResult(
                    ReceiptVerificationState.Missing,
                    normalized,
                    null,
                    null,
                    "MISSING");
            }

            var churchName = await _context.Churches
                .AsNoTracking()
                .Where(c => c.Id == payment.ChurchId)
                .Select(c => c.Name)
                .FirstOrDefaultAsync(ct);

            var status = (payment.Status ?? string.Empty).Trim().ToUpperInvariant();
            var state = status switch
            {
                "COMPLETED" or "SYNCED" or "APPROVED" => ReceiptVerificationState.Verified,
                "PENDING" or "UNDERAUDIT" => ReceiptVerificationState.Pending,
                "REVERSED" or "VOID" or "VOIDED" or "CANCELLED" or "REFUNDED" or "FAILED" => ReceiptVerificationState.Reversed,
                _ => ReceiptVerificationState.Pending
            };

            return new PaymentVerificationResult(
                state,
                payment.ReceiptNumber,
                churchName,
                payment.PaymentDate,
                payment.Status);
        }

        public async Task<PaymentReceiptLookupResult?> GetReceiptForDownloadAsync(
            string receiptNumber,
            CancellationToken ct = default)
        {
            var normalized = (receiptNumber ?? string.Empty).Trim();
            if (string.IsNullOrWhiteSpace(normalized))
            {
                return null;
            }

            var payment = await _context.Payments
                .AsNoTracking()
                .FirstOrDefaultAsync(p => p.ReceiptNumber == normalized, ct);

            if (payment == null)
            {
                return null;
            }

            var church = await _context.Churches.AsNoTracking().FirstOrDefaultAsync(c => c.Id == payment.ChurchId, ct);
            var member = payment.MemberId.HasValue
                ? await _context.Users.AsNoTracking().FirstOrDefaultAsync(u => u.Id == payment.MemberId.Value, ct)
                : null;
            var creator = await _context.Users.AsNoTracking().FirstOrDefaultAsync(u => u.Id == payment.CreatedBy, ct);

            var dto = new PaymentReceiptDto
            {
                PaymentId = payment.Id,
                ReceiptNumber = payment.ReceiptNumber,
                ChurchName = church?.Name ?? "Unknown Church",
                MemberName = member?.Name,
                Amount = payment.Amount,
                PaymentType = payment.PaymentType,
                PaymentMethod = payment.PaymentMethod,
                ReferenceNumber = payment.ReferenceNumber,
                PaymentDate = payment.PaymentDate,
                GeneratedBy = creator?.Name ?? "System",
                VerificationUrl = BuildVerificationUrl(payment.ReceiptNumber)
            };

            return new PaymentReceiptLookupResult(payment.ChurchId, payment.CreatedBy, payment.MemberId, dto);
        }

        public async Task<PaymentInitiateResponseDto> InitiatePaymentAsync(
            PaymentInitiateDto dto,
            long currentUserId,
            CancellationToken ct = default)
        {
            var normalizedClientTxId = string.IsNullOrWhiteSpace(dto.ClientTransactionId)
                ? null
                : dto.ClientTransactionId.Trim();

            if (normalizedClientTxId != null)
            {
                var existing = await _context.Payments
                    .AsNoTracking()
                    .FirstOrDefaultAsync(p => p.ChurchId == dto.ChurchId && p.ClientTransactionId == normalizedClientTxId, ct);
                if (existing != null)
                {
                    var existingCheckoutUrl =
                        $"{(_config?["PaymentGateway:BaseCheckoutUrl"] ?? "https://checkout.tewahedo-finance.org").TrimEnd('/')}/pay/{Uri.EscapeDataString(existing.PaymentMethod)}?receipt={Uri.EscapeDataString(existing.ReceiptNumber)}";

                    return new PaymentInitiateResponseDto
                    {
                        PaymentId = existing.Id,
                        ReceiptNumber = existing.ReceiptNumber,
                        Status = existing.Status,
                        Provider = existing.PaymentMethod,
                        CheckoutUrl = existingCheckoutUrl,
                        AmountEtb = existing.Amount
                    };
                }
            }

            var (normalizedCurrency, exchangeRate, finalEtbValue, normalizedRef) =
                await ValidateAndResolveRateAsync(dto.OriginalAmount, dto.CurrencyCode, dto.ChurchId, dto.ReferenceNumber, ct);

            string receiptNo = $"RCPT-{DateTime.UtcNow:yyyyMMdd}-{Guid.NewGuid().ToString("N")[..8].ToUpperInvariant()}";

            var payment = new Payment
            {
                Id = Guid.NewGuid(),
                PaymentType = dto.PaymentType.Trim(),
                OriginalAmount = dto.OriginalAmount,
                Amount = finalEtbValue,
                CurrencyCode = normalizedCurrency,
                ExchangeRate = exchangeRate,
                PaymentDate = DateTime.UtcNow,
                ChurchId = dto.ChurchId,
                MemberId = dto.MemberId,
                PaymentMethod = dto.PaymentMethod.Trim(),
                ReferenceNumber = normalizedRef,
                ClientTransactionId = normalizedClientTxId,
                Status = "Pending",
                CreatedBy = currentUserId,
                ReceiptNumber = receiptNo
            };

            payment = await IdempotencyHelper.CreateAtomicWithIdempotencyAsync(
                _context,
                payment,
                entity => new AuditLog
                {
                    UserId = currentUserId,
                    Action = "PAYMENT_INITIATED",
                    TableName = "Payments",
                    RecordId = entity.ChurchId,
                    Details = $"Initiated {dto.OriginalAmount} {entity.CurrencyCode} via {dto.PaymentMethod}; Receipt={entity.ReceiptNumber}; Status=Pending",
                    Timestamp = DateTime.UtcNow
                },
                async () => normalizedClientTxId == null
                    ? null
                    : await _context.Payments.AsNoTracking()
                        .FirstOrDefaultAsync(p => p.ChurchId == dto.ChurchId && p.ClientTransactionId == normalizedClientTxId, ct),
                ct);

            string checkoutUrl;
            string providerLabel = dto.PaymentMethod;
            if (_gatewayRouter != null)
            {
                var checkout = await _gatewayRouter.CreateCheckoutSessionAsync(dto.PaymentMethod, receiptNo, finalEtbValue, ct);
                checkoutUrl = checkout.CheckoutUrl;
            }
            else
            {
                var gatewayBase = (_config?["PaymentGateway:BaseCheckoutUrl"] ?? "https://checkout.tewahedo-finance.org").TrimEnd('/');
                checkoutUrl = $"{gatewayBase}/pay/{Uri.EscapeDataString(dto.PaymentMethod)}?receipt={Uri.EscapeDataString(receiptNo)}";
            }

            return new PaymentInitiateResponseDto
            {
                PaymentId = payment.Id,
                ReceiptNumber = receiptNo,
                Status = "Pending",
                Provider = providerLabel,
                CheckoutUrl = checkoutUrl,
                AmountEtb = finalEtbValue
            };
        }

        public async Task<PaymentStatusLookup?> GetPaymentStatusAsync(
            string receiptNumber,
            CancellationToken ct = default)
        {
            var normalized = (receiptNumber ?? string.Empty).Trim();
            if (string.IsNullOrWhiteSpace(normalized)) return null;

            var payment = await _context.Payments
                .AsNoTracking()
                .FirstOrDefaultAsync(p => p.ReceiptNumber == normalized, ct);
            if (payment == null) return null;

            return new PaymentStatusLookup(payment.ChurchId, payment.CreatedBy, payment.MemberId, new PaymentStatusDto
            {
                PaymentId = payment.Id,
                ReceiptNumber = payment.ReceiptNumber,
                Status = payment.Status,
                PaymentMethod = payment.PaymentMethod,
                AmountEtb = payment.Amount,
                VerifiedAtUtc = payment.VerifiedAtUtc
            });
        }

        public async Task<PaymentWebhookResult> HandleProviderWebhookAsync(
            string provider,
            PaymentWebhookDto dto,
            CancellationToken ct = default)
        {
            if (string.IsNullOrWhiteSpace(dto.ReceiptNumber) ||
                string.IsNullOrWhiteSpace(dto.EventId) ||
                string.IsNullOrWhiteSpace(dto.ProviderTransactionId))
            {
                return new PaymentWebhookResult(false, 400, "INVALID_WEBHOOK_PAYLOAD", "ReceiptNumber, EventId, and ProviderTransactionId are required.", false);
            }

            var payment = await _context.Payments
                .FirstOrDefaultAsync(p => p.ReceiptNumber == dto.ReceiptNumber.Trim(), ct);
            if (payment == null)
            {
                return new PaymentWebhookResult(false, 404, "PAYMENT_NOT_FOUND", "Payment record not found.", false);
            }

            var expectedProvider = NormalizeProvider(payment.PaymentMethod);
            var incomingProvider = NormalizeProvider(provider);
            if (!string.IsNullOrEmpty(expectedProvider) &&
                !string.Equals(expectedProvider, incomingProvider, StringComparison.Ordinal))
            {
                return new PaymentWebhookResult(false, 400, "WEBHOOK_PROVIDER_MISMATCH",
                    $"Webhook provider '{provider}' does not match payment method '{payment.PaymentMethod}'.", false);
            }

            // Duplicate callback protection (idempotent by EventId or already-verified status)
            var trimmedEventId = dto.EventId.Trim();
            if (string.Equals(payment.ProviderEventId, trimmedEventId, StringComparison.Ordinal) ||
                string.Equals(payment.Status, "Completed", StringComparison.OrdinalIgnoreCase))
            {
                return new PaymentWebhookResult(true, 200, null, null, true);
            }

            if (dto.Amount != payment.OriginalAmount ||
                !string.Equals(dto.CurrencyCode.Trim(), payment.CurrencyCode, StringComparison.OrdinalIgnoreCase))
            {
                return new PaymentWebhookResult(false, 400, "PAYMENT_AMOUNT_MISMATCH", "Webhook amount or currency does not match initiated payment.", false);
            }

            var normalizedStatus = (dto.Status ?? string.Empty).Trim().ToUpperInvariant();
            var isTerminalFailure = string.Equals(payment.Status, "Failed", StringComparison.OrdinalIgnoreCase) ||
                                    string.Equals(payment.Status, "Cancelled", StringComparison.OrdinalIgnoreCase);

            if (isTerminalFailure)
            {
                if (normalizedStatus is "FAILED" or "CANCELLED")
                {
                    return new PaymentWebhookResult(true, 200, null, null, true);
                }

                if (normalizedStatus is "SUCCEEDED" or "COMPLETED")
                {
                    return new PaymentWebhookResult(false, StatusCodes.Status409Conflict, "PAYMENT_ALREADY_FINALIZED",
                        $"Payment '{payment.ReceiptNumber}' was already finalized as {payment.Status}.", false);
                }
            }

            if (normalizedStatus is "SUCCEEDED" or "COMPLETED")
            {
                await using var tx = _context.Database.IsRelational()
                    ? await _context.Database.BeginTransactionAsync(ct)
                    : null;

                payment.Status = "Completed";
                payment.ProviderTransactionId = dto.ProviderTransactionId.Trim();
                payment.ProviderEventId = trimmedEventId;
                payment.VerifiedAtUtc = DateTime.UtcNow;

                var clientTxId = $"GW-{trimmedEventId}";
                if (clientTxId.Length > 64)
                {
                    clientTxId = clientTxId[..64];
                }

                _context.IncomeRecords.Add(new Income
                {
                    ChurchId = payment.ChurchId,
                    Amount = payment.Amount,
                    Source = $"{payment.PaymentMethod} ({provider})",
                    Category = payment.PaymentType,
                    Description = $"Gateway verified payment {payment.ReceiptNumber} ({payment.ProviderTransactionId})",
                    Status = "APPROVED",
                    CreatedBy = payment.CreatedBy,
                    ClientTransactionId = clientTxId,
                    Date = DateTime.UtcNow
                });

                _context.AuditLogs.Add(new AuditLog
                {
                    UserId = payment.CreatedBy,
                    Action = "PAYMENT_GATEWAY_VERIFIED",
                    TableName = "Payments",
                    RecordId = payment.ChurchId,
                    Details = $"Provider={provider}; Receipt={payment.ReceiptNumber}; ProviderTx={payment.ProviderTransactionId}; EventId={payment.ProviderEventId}",
                    Timestamp = DateTime.UtcNow
                });

                try
                {
                    await _context.SaveChangesAsync(ct);
                    if (tx != null) await tx.CommitAsync(ct);
                    return new PaymentWebhookResult(true, 200, null, null, false);
                }
                catch (DbUpdateException ex) when (IdempotencyHelper.IsUniqueConstraintViolation(ex))
                {
                    if (tx != null) await tx.RollbackAsync(ct);
                    return new PaymentWebhookResult(true, 200, null, null, true);
                }
            }

            if (normalizedStatus is "FAILED" or "CANCELLED")
            {
                payment.Status = normalizedStatus == "CANCELLED" ? "Cancelled" : "Failed";
                payment.ProviderEventId = dto.EventId.Trim();

                _context.AuditLogs.Add(new AuditLog
                {
                    UserId = payment.CreatedBy,
                    Action = "PAYMENT_GATEWAY_FAILED",
                    TableName = "Payments",
                    RecordId = payment.ChurchId,
                    Details = $"Provider={provider}; Receipt={payment.ReceiptNumber}; Status={payment.Status}; EventId={payment.ProviderEventId}",
                    Timestamp = DateTime.UtcNow
                });

                await _context.SaveChangesAsync(ct);
                return new PaymentWebhookResult(true, 200, null, null, false);
            }

            return new PaymentWebhookResult(false, 400, "UNSUPPORTED_WEBHOOK_STATUS", "Unsupported gateway status.", false);
        }

        private string NormalizeProvider(string? value)
        {
            if (_gatewayRouter != null) return _gatewayRouter.NormalizeProviderKey(value);
            var raw = (value ?? string.Empty).Trim().ToLowerInvariant();
            return raw switch
            {
                "telebirr" => "telebirr",
                "cbe" or "cbebirr" or "cbe birr" => "cbebirr",
                "chapa" => "chapa",
                _ => raw.Replace(" ", string.Empty)
            };
        }

        private string BuildVerificationUrl(string receiptNumber)
        {
            var baseUrl = (_config?["PaymentGateway:BaseCheckoutUrl"] ?? "https://api.tewahedo-finance.org").TrimEnd('/');
            return $"{baseUrl}/api/v1/payment/verify/{receiptNumber}";
        }

        private async Task<(string Currency, decimal ExchangeRate, decimal AmountEtb, string? ReferenceNumber)> ValidateAndResolveRateAsync(
            decimal originalAmount,
            string currencyCode,
            long churchId,
            string? referenceNumber,
            CancellationToken ct)
        {
            if (originalAmount <= 0)
            {
                throw new PaymentOperationException(StatusCodes.Status400BadRequest, "INVALID_AMOUNT",
                    "Payment amount must be greater than zero.");
            }

            var normalizedCurrency = SupportedCurrencies.Normalize(currencyCode);
            if (!SupportedCurrencies.IsSupported(normalizedCurrency))
            {
                throw new PaymentOperationException(StatusCodes.Status400BadRequest, "UNSUPPORTED_CURRENCY",
                    $"Currency '{currencyCode}' is not supported.");
            }

            decimal exchangeRate = 1.0m;
            if (normalizedCurrency != SupportedCurrencies.Etb)
            {
                var rateRecord = await _context.Set<CurrencyRate>()
                    .AsNoTracking()
                    .FirstOrDefaultAsync(r => r.CurrencyCode == normalizedCurrency && r.IsActive, ct);

                if (rateRecord == null || rateRecord.RateToEtb <= 0)
                {
                    throw new PaymentOperationException(StatusCodes.Status400BadRequest, "EXCHANGE_RATE_UNAVAILABLE",
                        $"Trusted exchange rate for '{normalizedCurrency}' is not configured.");
                }
                if ((DateTime.UtcNow - rateRecord.LastUpdated) > TimeSpan.FromHours(24))
                {
                    throw new PaymentOperationException(StatusCodes.Status400BadRequest, "EXCHANGE_RATE_STALE",
                        $"Exchange rate for '{normalizedCurrency}' is stale and must be refreshed by an administrator.");
                }
                exchangeRate = rateRecord.RateToEtb;
            }

            string? normalizedRef = string.IsNullOrWhiteSpace(referenceNumber) ? null : referenceNumber.Trim();
            if (normalizedRef != null)
            {
                var duplicate = await _context.Payments
                    .AsNoTracking()
                    .AnyAsync(p => p.ChurchId == churchId && p.ReferenceNumber == normalizedRef, ct);
                if (duplicate)
                {
                    throw new PaymentOperationException(StatusCodes.Status409Conflict, "DUPLICATE_PAYMENT_REFERENCE",
                        "A payment with this reference number already exists for this church.");
                }
            }

            return (normalizedCurrency, exchangeRate, Math.Round(originalAmount * exchangeRate, 2), normalizedRef);
        }
    }
}
