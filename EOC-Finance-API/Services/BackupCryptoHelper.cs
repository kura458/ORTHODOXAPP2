using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace EOC.Finance.API.Services
{
    public sealed class EncryptedBackupEnvelope
    {
        public int FormatVersion { get; set; } = 1;
        public DateTime CreatedAtUtc { get; set; }
        public string PayloadSha256 { get; set; } = string.Empty;
        public string NonceBase64 { get; set; } = string.Empty;
        public string TagBase64 { get; set; } = string.Empty;
        public string CiphertextBase64 { get; set; } = string.Empty;
    }

    public static class BackupCryptoHelper
    {
        public static string SanitizeBackupFileName(string fileName)
        {
            var trimmed = (fileName ?? string.Empty).Trim();
            if (string.IsNullOrWhiteSpace(trimmed) ||
                trimmed.Contains("..") ||
                trimmed.Contains('/') ||
                trimmed.Contains('\\') ||
                Path.GetFileName(trimmed) != trimmed ||
                (!trimmed.EndsWith(".eocbak", StringComparison.OrdinalIgnoreCase) &&
                 !trimmed.EndsWith(".bak", StringComparison.OrdinalIgnoreCase)))
            {
                throw new ArgumentException("Invalid backup file name.", nameof(fileName));
            }
            return trimmed;
        }

        public static byte[] DeriveAes256Key(string configuredKey)
        {
            if (string.IsNullOrWhiteSpace(configuredKey) || configuredKey.Length < 32)
            {
                throw new InvalidOperationException(
                    "Backup:EncryptionKey must be configured with at least 32 characters.");
            }
            return SHA256.HashData(Encoding.UTF8.GetBytes(configuredKey));
        }

        public static string EncryptPayload(string plaintextJson, byte[] key)
        {
            var plaintextBytes = Encoding.UTF8.GetBytes(plaintextJson);
            var payloadHash = Convert.ToHexString(SHA256.HashData(plaintextBytes));

            var nonce = RandomNumberGenerator.GetBytes(AesGcm.NonceByteSizes.MaxSize);
            var ciphertext = new byte[plaintextBytes.Length];
            var tag = new byte[AesGcm.TagByteSizes.MaxSize];

            using var aes = new AesGcm(key, AesGcm.TagByteSizes.MaxSize);
            aes.Encrypt(nonce, plaintextBytes, ciphertext, tag);

            var envelope = new EncryptedBackupEnvelope
            {
                FormatVersion = 1,
                CreatedAtUtc = DateTime.UtcNow,
                PayloadSha256 = payloadHash,
                NonceBase64 = Convert.ToBase64String(nonce),
                TagBase64 = Convert.ToBase64String(tag),
                CiphertextBase64 = Convert.ToBase64String(ciphertext)
            };

            return JsonSerializer.Serialize(envelope, new JsonSerializerOptions { WriteIndented = true });
        }

        public static string DecryptAndVerifyPayload(string envelopeJson, byte[] key)
        {
            var envelope = JsonSerializer.Deserialize<EncryptedBackupEnvelope>(envelopeJson)
                ?? throw new InvalidDataException("Backup envelope is malformed.");

            if (envelope.FormatVersion != 1 ||
                string.IsNullOrWhiteSpace(envelope.PayloadSha256) ||
                string.IsNullOrWhiteSpace(envelope.NonceBase64) ||
                string.IsNullOrWhiteSpace(envelope.TagBase64) ||
                string.IsNullOrWhiteSpace(envelope.CiphertextBase64))
            {
                throw new InvalidDataException("Backup envelope is incomplete or unsupported.");
            }

            var nonce = Convert.FromBase64String(envelope.NonceBase64);
            var tag = Convert.FromBase64String(envelope.TagBase64);
            var ciphertext = Convert.FromBase64String(envelope.CiphertextBase64);
            var plaintextBytes = new byte[ciphertext.Length];

            using var aes = new AesGcm(key, AesGcm.TagByteSizes.MaxSize);
            aes.Decrypt(nonce, ciphertext, tag, plaintextBytes);

            var actualHash = Convert.ToHexString(SHA256.HashData(plaintextBytes));
            var expectedBytes = Convert.FromHexString(envelope.PayloadSha256);
            var actualBytes = Convert.FromHexString(actualHash);
            if (!CryptographicOperations.FixedTimeEquals(expectedBytes, actualBytes))
            {
                throw new CryptographicException("Backup payload checksum verification failed.");
            }

            return Encoding.UTF8.GetString(plaintextBytes);
        }
    }
}
