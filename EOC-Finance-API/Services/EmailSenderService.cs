using System.Net;
using System.Net.Mail;

namespace EOC.Finance.API.Services
{
    public interface IEmailSender
    {
        Task SendPasswordResetOtpAsync(
            string recipientEmail,
            string recipientName,
            string otp,
            DateTime expiresAtUtc,
            CancellationToken ct = default);
    }

    public class SmtpEmailSender : IEmailSender
    {
        private readonly IConfiguration _config;
        private readonly ILogger<SmtpEmailSender> _logger;

        public SmtpEmailSender(IConfiguration config, ILogger<SmtpEmailSender> logger)
        {
            _config = config;
            _logger = logger;
        }

        public async Task SendPasswordResetOtpAsync(
            string recipientEmail,
            string recipientName,
            string otp,
            DateTime expiresAtUtc,
            CancellationToken ct = default)
        {
            var host = _config["Email:SmtpHost"];
            var senderEmail = _config["Email:SenderEmail"];
            var senderPassword = _config["Email:SenderPassword"];
            var port = _config.GetValue<int?>("Email:SmtpPort") ?? 587;
            var enableSsl = _config.GetValue<bool?>("Email:EnableSsl") ?? true;

            if (string.IsNullOrWhiteSpace(host) ||
                string.IsNullOrWhiteSpace(senderEmail) ||
                string.IsNullOrWhiteSpace(senderPassword))
            {
                _logger.LogWarning(
                    "SMTP configuration is incomplete; password reset email was not dispatched for {Email}.",
                    recipientEmail);
                return;
            }

            using var client = new SmtpClient(host, port)
            {
                EnableSsl = enableSsl,
                Credentials = new NetworkCredential(senderEmail, senderPassword),
                Timeout = 10000
            };

            using var message = new MailMessage
            {
                From = new MailAddress(senderEmail, "Tewahedo Connect"),
                Subject = "Password Reset Verification Code - Tewahedo Connect",
                Body =
                    $"Peace be with you {recipientName},\n\n" +
                    $"Your password reset verification code is: {otp}\n\n" +
                    $"This code expires at {expiresAtUtc:yyyy-MM-dd HH:mm:ss} UTC and can only be used once.\n\n" +
                    "If you did not request a password reset, please ignore this email.\n\n" +
                    "Blessings,\nTewahedo Connect Team"
            };
            message.To.Add(recipientEmail);

            ct.ThrowIfCancellationRequested();
            await client.SendMailAsync(message, ct);
        }
    }
}
