using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Text.Json;

namespace EOC.Finance.API.Services
{
    public sealed record GatewayCheckoutResult(string ProviderKey, string CheckoutUrl, bool IsLiveProvider);
    public sealed record GatewayVerifyResult(bool Verified, string Status, string? ProviderTransactionId);

    public interface IPaymentGatewayRouter
    {
        string NormalizeProviderKey(string? methodOrProvider);
        Task<GatewayCheckoutResult> CreateCheckoutSessionAsync(
            string paymentMethod,
            string receiptNumber,
            decimal amountEtb,
            CancellationToken ct = default);
        Task<GatewayVerifyResult?> VerifyWithProviderAsync(
            string paymentMethod,
            string receiptNumber,
            CancellationToken ct = default);
    }

    public sealed class HttpPaymentGatewayRouter : IPaymentGatewayRouter
    {
        private readonly IHttpClientFactory _httpClientFactory;
        private readonly IConfiguration _config;

        public HttpPaymentGatewayRouter(IHttpClientFactory httpClientFactory, IConfiguration config)
        {
            _httpClientFactory = httpClientFactory;
            _config = config;
        }

        public string NormalizeProviderKey(string? methodOrProvider)
        {
            var raw = (methodOrProvider ?? string.Empty).Trim().ToLowerInvariant();
            return raw switch
            {
                "telebirr" => "telebirr",
                "cbe" or "cbebirr" or "cbe birr" => "cbebirr",
                "chapa" => "chapa",
                "mpesa" or "m-pesa" => "mpesa",
                "paypal" => "paypal",
                "stripe" => "stripe",
                _ => raw.Replace(" ", string.Empty)
            };
        }

        public async Task<GatewayCheckoutResult> CreateCheckoutSessionAsync(
            string paymentMethod,
            string receiptNumber,
            decimal amountEtb,
            CancellationToken ct = default)
        {
            var providerKey = NormalizeProviderKey(paymentMethod);
            var section = _config.GetSection($"PaymentGateway:Providers:{providerKey}");
            var baseUrl = section["BaseUrl"];
            var apiKey = section["ApiKey"];

            if (!string.IsNullOrWhiteSpace(baseUrl) && !string.IsNullOrWhiteSpace(apiKey))
            {
                var client = _httpClientFactory.CreateClient($"gateway-{providerKey}");
                client.BaseAddress = new Uri(baseUrl.TrimEnd('/') + "/");
                client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", apiKey);

                var response = await client.PostAsJsonAsync("transactions/initialize", new
                {
                    tx_ref = receiptNumber,
                    amount = amountEtb,
                    currency = "ETB",
                    callback_url = $"{(_config["PaymentGateway:BaseCheckoutUrl"] ?? "https://api.tewahedo-finance.org").TrimEnd('/')}/api/v1/payment/webhook/{providerKey}"
                }, ct);

                if (!response.IsSuccessStatusCode)
                {
                    throw new PaymentOperationException(StatusCodes.Status502BadGateway, "GATEWAY_INITIALIZATION_FAILED",
                        $"Payment provider '{providerKey}' rejected checkout initialization.");
                }

                var payload = await response.Content.ReadFromJsonAsync<JsonElement>(cancellationToken: ct);
                var checkoutUrl = payload.TryGetProperty("checkout_url", out var urlProp)
                    ? urlProp.GetString()
                    : null;

                if (!string.IsNullOrWhiteSpace(checkoutUrl))
                {
                    return new GatewayCheckoutResult(providerKey, checkoutUrl, true);
                }
            }

            var fallbackBase = (_config["PaymentGateway:BaseCheckoutUrl"] ?? "https://api.tewahedo-finance.org").TrimEnd('/');
            return new GatewayCheckoutResult(providerKey, $"{fallbackBase}/checkout/{providerKey}/{receiptNumber}", false);
        }

        public async Task<GatewayVerifyResult?> VerifyWithProviderAsync(
            string paymentMethod,
            string receiptNumber,
            CancellationToken ct = default)
        {
            var providerKey = NormalizeProviderKey(paymentMethod);
            var section = _config.GetSection($"PaymentGateway:Providers:{providerKey}");
            var baseUrl = section["BaseUrl"];
            var apiKey = section["ApiKey"];

            if (string.IsNullOrWhiteSpace(baseUrl) || string.IsNullOrWhiteSpace(apiKey))
            {
                return null;
            }

            var client = _httpClientFactory.CreateClient($"gateway-{providerKey}");
            client.BaseAddress = new Uri(baseUrl.TrimEnd('/') + "/");
            client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", apiKey);

            var response = await client.GetAsync($"transactions/verify/{Uri.EscapeDataString(receiptNumber)}", ct);
            if (!response.IsSuccessStatusCode)
            {
                return new GatewayVerifyResult(false, "Pending", null);
            }

            var payload = await response.Content.ReadFromJsonAsync<JsonElement>(cancellationToken: ct);
            var status = payload.TryGetProperty("status", out var sProp) ? sProp.GetString() ?? "Pending" : "Pending";
            var providerTxId = payload.TryGetProperty("transaction_id", out var txProp) ? txProp.GetString() : null;
            var verified = string.Equals(status, "success", StringComparison.OrdinalIgnoreCase) ||
                           string.Equals(status, "completed", StringComparison.OrdinalIgnoreCase);

            return new GatewayVerifyResult(verified, verified ? "Completed" : status, providerTxId);
        }
    }
}
