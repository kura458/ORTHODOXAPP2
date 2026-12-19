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
        PaymentReceiptDto Receipt);

    public interface IPaymentService
    {
        Task<PaymentReceiptDto> ProcessPaymentAsync(PaymentCreateDto dto, long currentUserId);
        Task<PaymentVerificationResult> VerifyReceiptAsync(string receiptNumber, CancellationToken ct = default);
        Task<PaymentReceiptLookupResult?> GetReceiptForDownloadAsync(string receiptNumber, CancellationToken ct = default);
    }

    public class PaymentService : IPaymentService
    {
        private readonly AppDbContext _context;

        public PaymentService(AppDbContext context)
        {
            _context = context;
        }

        public async Task<PaymentReceiptDto> ProcessPaymentAsync(PaymentCreateDto dto, long currentUserId)
        {
            // 1. Fetch Exchange Rate & Calculate Base Amount
            decimal exchangeRate = 1.0m;
            if (dto.CurrencyCode != "ETB")
            {
                var rateRecord = await _context.Set<CurrencyRate>().FindAsync(dto.CurrencyCode);
                exchangeRate = rateRecord?.RateToEtb ?? 1.0m;
            }
            
            decimal finalEtbValue = dto.OriginalAmount * exchangeRate;

            // 2. Generate Unique Receipt Number
            string receiptNo = $"RCPT-{DateTime.UtcNow:yyyyMMdd}-{Guid.NewGuid().ToString().Substring(0, 8).ToUpper()}";

            var payment = new Payment
            {
                Id = Guid.NewGuid(),
                PaymentType = dto.PaymentType,
                OriginalAmount = dto.OriginalAmount,
                Amount = finalEtbValue, // Final ETB Value = OriginalAmount * ExchangeRate
                CurrencyCode = dto.CurrencyCode,
                ExchangeRate = exchangeRate,
                PaymentDate = DateTime.UtcNow,
                ChurchId = dto.ChurchId,
                MemberId = dto.MemberId,
                PaymentMethod = dto.PaymentMethod,
                ReferenceNumber = dto.ReferenceNumber,
                Status = dto.Status,
                CreatedBy = currentUserId,
                ReceiptNumber = receiptNo
            };

            // 2. Add Payment to Database
            _context.Payments.Add(payment);

            // 3. Create Audit Log for immutability
            var audit = new AuditLog
            {
                UserId = currentUserId,
                Action = "PAYMENT_PROCESSED",
                TableName = "Payments",
                RecordId = payment.ChurchId, // Using ChurchId as general ref since RecordId is long and Payment.Id is Guid
                Details = $"Received {finalEtbValue} ETB via {dto.PaymentMethod}. Receipt: {receiptNo}",
                Timestamp = DateTime.UtcNow
            };
            _context.AuditLogs.Add(audit);

            // 4. Update Income Reports Automatically (Bridge to existing Income system)
            var income = new Income
            {
                ChurchId = dto.ChurchId,
                Amount = finalEtbValue, // Unified ETB for Reporting
                Source = dto.PaymentMethod,
                Category = dto.PaymentType,
                Status = "APPROVED", 
                CreatedBy = currentUserId,
                Date = DateTime.UtcNow
            };
            _context.IncomeRecords.Add(income);

            await _context.SaveChangesAsync();

            // 5. Generate Receipt DTO
            var church = await _context.Churches.FindAsync(dto.ChurchId);
            var member = dto.MemberId.HasValue ? await _context.Users.FindAsync(dto.MemberId.Value) : null;
            var creator = await _context.Users.FindAsync(currentUserId);

            var baseUrl = "https://api.tewahedo-finance.org"; // Production base URL
            var verificationUrl = $"{baseUrl}/api/payment/verify/{payment.ReceiptNumber}";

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
                VerificationUrl = $"/api/v1/payment/verify/{payment.ReceiptNumber}"
            };

            return new PaymentReceiptLookupResult(payment.ChurchId, dto);
        }
    }
}
