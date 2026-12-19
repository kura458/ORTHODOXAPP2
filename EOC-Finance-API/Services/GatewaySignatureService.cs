using System.Security.Cryptography;
using System.Text;

namespace EOC.Finance.API.Services
{
    public interface IGatewaySignatureService
    {
        bool VerifyWebhookSignature(string provider, string payload, string? providedSignature);
        string ComputeSignature(string provider, string payload);
    }

    public class GatewaySignatureService : IGatewaySignatureService
    {
        private readonly IConfiguration _config;

        public GatewaySignatureService(IConfiguration config)
        {
            _config = config;
        }

        public bool VerifyWebhookSignature(string provider, string payload, string? providedSignature)
        {
            if (string.IsNullOrWhiteSpace(providedSignature))
            {
                return false;
            }

            var secret = GetSecret(provider);
            if (string.IsNullOrWhiteSpace(secret))
            {
                return false;
            }

            var expectedHex = ComputeHmacHex(secret, payload);
            var normalizedProvided = providedSignature.Trim();
            if (normalizedProvided.StartsWith("sha256=", StringComparison.OrdinalIgnoreCase))
            {
                normalizedProvided = normalizedProvided["sha256=".Length..];
            }

            try
            {
                var expectedBytes = Convert.FromHexString(expectedHex);
                var actualBytes = Convert.FromHexString(normalizedProvided);
                return CryptographicOperations.FixedTimeEquals(expectedBytes, actualBytes);
            }
            catch (FormatException)
            {
                return false;
            }
        }

        public string ComputeSignature(string provider, string payload)
        {
            var secret = GetSecret(provider);
            if (string.IsNullOrWhiteSpace(secret))
            {
                throw new InvalidOperationException($"Webhook secret is not configured for provider '{provider}'.");
            }
            return ComputeHmacHex(secret, payload);
        }

        private string? GetSecret(string provider)
        {
            var normalizedProvider = (provider ?? string.Empty).Trim();
            return _config[$"PaymentGateway:WebhookSecrets:{normalizedProvider}"]
                ?? _config["PaymentGateway:WebhookSecret"];
        }

        private static string ComputeHmacHex(string secret, string payload)
        {
            using var hmac = new HMACSHA256(Encoding.UTF8.GetBytes(secret));
            var hash = hmac.ComputeHash(Encoding.UTF8.GetBytes(payload));
            return Convert.ToHexString(hash);
        }
    }
}
