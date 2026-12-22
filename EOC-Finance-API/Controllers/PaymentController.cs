using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using EOC.Finance.API.Services;
using EOC.Finance.API.DTOs;
using System.Net;
using System.Security.Claims;
using System.Threading.Tasks;
using System.Text;
using System.Text.Json;

namespace EOC.Finance.API.Controllers
{
    [Authorize]
    [ApiController]
    [Route("api/[controller]")]
    [Route("api/v1/[controller]")]
    public class PaymentController : ControllerBase
    {
        private readonly IPaymentService _paymentService;
        private readonly IChurchScopeService _scopeService;
        private readonly IReceiptService _receiptService;
        private readonly IGatewaySignatureService _signatureService;

        public PaymentController(
            IPaymentService paymentService,
            IChurchScopeService scopeService,
            IReceiptService receiptService,
            IGatewaySignatureService signatureService)
        {
            _paymentService = paymentService;
            _scopeService = scopeService;
            _receiptService = receiptService;
            _signatureService = signatureService;
        }

        [HttpPost("initiate")]
        public async Task<IActionResult> InitiatePayment([FromBody] PaymentInitiateDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null) return Unauthorized(new { message = "Invalid user token claims." });

            if (dto.OriginalAmount <= 0)
            {
                return BadRequest(new { code = "INVALID_AMOUNT", message = "Payment amount must be greater than zero." });
            }

            if (!await _scopeService.CanAccessChurchAsync(User, dto.ChurchId, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "CHURCH_SCOPE_FORBIDDEN",
                    message = "You are not authorized to initiate payments for this church."
                });
            }

            if (IsOrdinaryMemberOnly())
            {
                if (dto.MemberId.HasValue && dto.MemberId.Value != scope.UserId)
                {
                    return StatusCode(StatusCodes.Status403Forbidden, new
                    {
                        code = "PAYMENT_OWNERSHIP_FORBIDDEN",
                        message = "Members can only initiate payments for themselves."
                    });
                }
                dto.MemberId = scope.UserId;
            }

            try
            {
                var initiated = await _paymentService.InitiatePaymentAsync(dto, scope.UserId, ct);
                return Ok(initiated);
            }
            catch (PaymentOperationException ex)
            {
                return StatusCode(ex.StatusCode, new { code = ex.Code, message = ex.Message });
            }
        }

        [HttpGet("status/{receiptNumber}")]
        public async Task<IActionResult> GetPaymentStatus(string receiptNumber, CancellationToken ct = default)
        {
            var lookup = await _paymentService.GetPaymentStatusAsync(receiptNumber, ct);
            if (lookup == null)
            {
                return NotFound(new { code = "PAYMENT_NOT_FOUND", message = "Payment record not found." });
            }

            if (!await CanAccessPaymentAsync(lookup.ChurchId, lookup.CreatedBy, lookup.MemberId, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "PAYMENT_ACCESS_FORBIDDEN",
                    message = "You are not authorized to view this payment."
                });
            }

            return Ok(lookup.Status);
        }

        [AllowAnonymous]
        [HttpPost("webhook/{provider}")]
        public async Task<IActionResult> ProviderWebhook(string provider, CancellationToken ct = default)
        {
            using var reader = new StreamReader(Request.Body, Encoding.UTF8);
            var rawBody = await reader.ReadToEndAsync(ct);

            var signature = Request.Headers["X-Gateway-Signature"].FirstOrDefault();
            if (!_signatureService.VerifyWebhookSignature(provider, rawBody, signature))
            {
                return Unauthorized(new { code = "INVALID_WEBHOOK_SIGNATURE", message = "Webhook signature verification failed." });
            }

            var dto = JsonSerializer.Deserialize<PaymentWebhookDto>(rawBody, new JsonSerializerOptions
            {
                PropertyNameCaseInsensitive = true
            });
            if (dto == null)
            {
                return BadRequest(new { code = "INVALID_WEBHOOK_PAYLOAD", message = "Invalid JSON webhook payload." });
            }

            var result = await _paymentService.HandleProviderWebhookAsync(provider, dto, ct);
            if (!result.Succeeded)
            {
                return StatusCode(result.StatusCode, new { code = result.ErrorCode, message = result.ErrorMessage });
            }

            return Ok(new { verified = true, duplicate = result.Duplicate });
        }

        [HttpPost("process")]
        [Authorize(Roles = $"{Constants.AppRoles.Treasurer},{Constants.AppRoles.ChurchAdmin},{Constants.AppRoles.SynodAdmin}")]
        public async Task<IActionResult> ProcessPayment([FromBody] PaymentCreateDto dto, CancellationToken ct = default)
        {
            var scope = _scopeService.GetUserScope(User);
            if (scope == null)
            {
                return Unauthorized(new { message = "Invalid user token claims." });
            }

            if (!await _scopeService.CanAccessChurchAsync(User, dto.ChurchId, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "CHURCH_SCOPE_FORBIDDEN",
                    message = "You are not authorized to process payments for this church."
                });
            }

            try
            {
                var receipt = await _paymentService.ProcessPaymentAsync(dto, scope.UserId);
                return Ok(receipt);
            }
            catch (PaymentOperationException ex)
            {
                return StatusCode(ex.StatusCode, new { code = ex.Code, message = ex.Message });
            }
        }

        [HttpGet("download/{receiptNumber}")]
        public async Task<IActionResult> DownloadReceipt(string receiptNumber, CancellationToken ct = default)
        {
            var lookup = await _paymentService.GetReceiptForDownloadAsync(receiptNumber, ct);
            if (lookup == null)
            {
                return NotFound(new { code = "RECEIPT_NOT_FOUND", message = "Receipt not found." });
            }

            if (!await CanAccessPaymentAsync(lookup.ChurchId, lookup.CreatedBy, lookup.MemberId, ct))
            {
                return StatusCode(StatusCodes.Status403Forbidden, new
                {
                    code = "PAYMENT_ACCESS_FORBIDDEN",
                    message = "You are not authorized to download this receipt."
                });
            }

            var pdfBytes = _receiptService.GeneratePdfReceipt(lookup.Receipt);
            return File(pdfBytes, "application/pdf", $"Receipt_{lookup.Receipt.ReceiptNumber}.pdf");
        }

        [AllowAnonymous]
        [HttpGet("verify/{receiptNumber}")]
        public async Task<IActionResult> VerifyReceipt(string receiptNumber, CancellationToken ct = default)
        {
            var result = await _paymentService.VerifyReceiptAsync(receiptNumber, ct);

            var (statusCode, heading, badgeClass, summary) = result.State switch
            {
                ReceiptVerificationState.Verified => (
                    StatusCodes.Status200OK,
                    "OFFICIAL RECEIPT VERIFIED",
                    "valid",
                    "This receipt matches a completed payment record in the ledger."),
                ReceiptVerificationState.Pending => (
                    StatusCodes.Status200OK,
                    "PAYMENT PENDING VERIFICATION",
                    "pending",
                    "This receipt exists, but the payment is still pending confirmation."),
                ReceiptVerificationState.Reversed => (
                    StatusCodes.Status200OK,
                    "RECEIPT REVERSED / VOIDED",
                    "invalid",
                    "This payment was reversed, failed, or voided and is no longer valid."),
                ReceiptVerificationState.Invalid => (
                    StatusCodes.Status400BadRequest,
                    "INVALID RECEIPT FORMAT",
                    "invalid",
                    "The supplied receipt number format is invalid."),
                _ => (
                    StatusCodes.Status404NotFound,
                    "RECEIPT NOT FOUND",
                    "invalid",
                    "No payment record matches this receipt number.")
            };

            // Never expose personal or sensitive financial details (donor name, member ID, bank reference, or amounts) on a public page.
            var encodedReceipt = WebUtility.HtmlEncode(result.ReceiptNumber);
            var metadataHtml = result.State is ReceiptVerificationState.Verified or ReceiptVerificationState.Pending or ReceiptVerificationState.Reversed
                ? $"<p><strong>Church:</strong> {WebUtility.HtmlEncode(result.ChurchName ?? "Authorized Parish")}</p>" +
                  $"<p><strong>Recorded Date (UTC):</strong> {result.PaymentDateUtc:yyyy-MM-dd HH:mm}</p>" +
                  $"<p><strong>Recorded Status:</strong> {WebUtility.HtmlEncode(result.StatusLabel ?? string.Empty)}</p>"
                : string.Empty;

            string html = $@"
            <html>
            <head>
                <title>Receipt Verification - Tewahedo Finance</title>
                <style>
                    body {{ font-family: 'Inter', sans-serif; background-color: #F8FAFC; padding: 40px; text-align: center; }}
                    .card {{ background: white; padding: 30px; border-radius: 12px; box-shadow: 0 4px 6px rgba(0,0,0,0.1); border-top: 4px solid #D4AF37; max-width: 500px; margin: 0 auto; }}
                    h1 {{ color: #0F172A; }}
                    .valid {{ color: #059669; font-weight: bold; font-size: 1.2em; }}
                    .pending {{ color: #D97706; font-weight: bold; font-size: 1.2em; }}
                    .invalid {{ color: #DC2626; font-weight: bold; font-size: 1.2em; }}
                </style>
            </head>
            <body>
                <div class='card'>
                    <h1>Holy Synod Financial Audit</h1>
                    <p class='{badgeClass}'>{heading}</p>
                    <p><strong>Receipt Number:</strong> {encodedReceipt}</p>
                    {metadataHtml}
                    <p>{WebUtility.HtmlEncode(summary)}</p>
                </div>
            </body>
            </html>";

            return new ContentResult
            {
                StatusCode = statusCode,
                ContentType = "text/html; charset=utf-8",
                Content = html
            };
        }

        private bool IsOrdinaryMemberOnly() =>
            User.IsInRole(Constants.AppRoles.Member) &&
            !User.IsInRole(Constants.AppRoles.Treasurer) &&
            !User.IsInRole(Constants.AppRoles.ChurchAdmin) &&
            !User.IsInRole(Constants.AppRoles.IntermediateUnitAdmin) &&
            !User.IsInRole(Constants.AppRoles.DioceseAdmin) &&
            !User.IsInRole(Constants.AppRoles.SynodAdmin) &&
            !User.IsInRole(Constants.AppRoles.FinancialController);

        private async Task<bool> CanAccessPaymentAsync(long churchId, long createdBy, long? memberId, CancellationToken ct)
        {
            if (!await _scopeService.CanAccessChurchAsync(User, churchId, ct))
            {
                return false;
            }

            if (!IsOrdinaryMemberOnly())
            {
                return true;
            }

            var scope = _scopeService.GetUserScope(User);
            return scope != null && (createdBy == scope.UserId || memberId == scope.UserId);
        }
    }
}
