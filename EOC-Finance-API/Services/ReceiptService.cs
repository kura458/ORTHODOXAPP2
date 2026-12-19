using EOC.Finance.API.Models;
using EOC.Finance.API.DTOs;
using System.Globalization;
using System.Net;
using System.Text;

namespace EOC.Finance.API.Services
{
    public interface IReceiptService
    {
        string GenerateHtmlReceipt(PaymentReceiptDto receipt);
        byte[] GeneratePdfReceipt(PaymentReceiptDto receipt);
    }

    public class ReceiptService : IReceiptService
    {
        public string GenerateHtmlReceipt(PaymentReceiptDto receipt)
        {
            var sb = new StringBuilder();
            sb.Append("<html><head><style>");
            sb.Append("body { font-family: 'Arial', sans-serif; padding: 50px; color: #0F172A; }");
            sb.Append(".receipt-box { border: 2px solid #D4AF37; padding: 30px; border-radius: 10px; max-width: 600px; margin: auto; }");
            sb.Append(".header { text-align: center; border-bottom: 2px solid #eee; padding-bottom: 20px; }");
            sb.Append(".amount { font-size: 32px; font-weight: bold; text-align: center; margin: 20px 0; color: #0F172A; }");
            sb.Append(".details { margin-top: 20px; }");
            sb.Append(".footer { margin-top: 30px; font-size: 12px; color: gray; text-align: center; }");
            sb.Append("</style></head><body>");

            sb.Append("<div class='receipt-box'>");
            sb.Append("<div class='header'>");
            sb.Append($"<h1>{WebUtility.HtmlEncode(receipt.ChurchName)}</h1>");
            sb.Append("<p>Official Ecclesiastical Receipt</p>");
            sb.Append("</div>");

            sb.Append($"<div class='amount'>{receipt.Amount:N2} ETB</div>");

            sb.Append("<div class='details'>");
            sb.Append($"<p><strong>Receipt No:</strong> {WebUtility.HtmlEncode(receipt.ReceiptNumber)}</p>");
            sb.Append($"<p><strong>Date:</strong> {receipt.PaymentDate:yyyy-MM-dd HH:mm} UTC</p>");
            sb.Append($"<p><strong>Payment Type:</strong> {WebUtility.HtmlEncode(receipt.PaymentType)}</p>");
            sb.Append($"<p><strong>Method:</strong> {WebUtility.HtmlEncode(receipt.PaymentMethod)}</p>");
            if (!string.IsNullOrEmpty(receipt.MemberName))
                sb.Append($"<p><strong>Member:</strong> {WebUtility.HtmlEncode(receipt.MemberName)}</p>");
            sb.Append("</div>");

            sb.Append("<div class='footer'>");
            sb.Append($"<p>Verification Code: {receipt.PaymentId}</p>");
            sb.Append($"<p>Scan the QR code on the mobile app to verify authenticity.</p>");
            sb.Append("</div>");
            sb.Append("</div></body></html>");

            return sb.ToString();
        }

        public byte[] GeneratePdfReceipt(PaymentReceiptDto receipt)
        {
            var lines = new List<string>
            {
                "TEWAHEDO CONNECT - OFFICIAL ECCLESIASTICAL RECEIPT",
                "----------------------------------------------------",
                $"Church: {receipt.ChurchName}",
                $"Receipt Number: {receipt.ReceiptNumber}",
                $"Date (UTC): {receipt.PaymentDate:yyyy-MM-dd HH:mm:ss}",
                $"Amount (ETB): {receipt.Amount.ToString("N2", CultureInfo.InvariantCulture)} ETB",
                $"Payment Type: {receipt.PaymentType}",
                $"Payment Method: {receipt.PaymentMethod}",
                $"Verification ID: {receipt.PaymentId}"
            };

            if (!string.IsNullOrWhiteSpace(receipt.MemberName))
            {
                lines.Add($"Member: {receipt.MemberName}");
            }
            if (!string.IsNullOrWhiteSpace(receipt.ReferenceNumber))
            {
                lines.Add($"Reference: {receipt.ReferenceNumber}");
            }

            return BuildSimplePdf(lines);
        }

        private static byte[] BuildSimplePdf(IReadOnlyList<string> lines)
        {
            var content = new StringBuilder();
            content.AppendLine("BT");
            content.AppendLine("/F1 12 Tf");
            content.AppendLine("50 750 Td");
            content.AppendLine("18 TL");

            for (int i = 0; i < lines.Count; i++)
            {
                var escaped = EscapePdfText(lines[i]);
                content.AppendLine(i == 0 ? $"({escaped}) Tj" : $"T* ({escaped}) Tj");
            }
            content.AppendLine("ET");

            var streamText = content.ToString();
            var streamByteCount = Encoding.ASCII.GetByteCount(streamText);

            var objects = new List<string>
            {
                "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
                "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
                "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n",
                $"4 0 obj\n<< /Length {streamByteCount} >>\nstream\n{streamText}endstream\nendobj\n",
                "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"
            };

            var pdf = new StringBuilder();
            pdf.Append("%PDF-1.4\n");

            var offsets = new List<int> { 0 };
            foreach (var obj in objects)
            {
                offsets.Add(Encoding.ASCII.GetByteCount(pdf.ToString()));
                pdf.Append(obj);
            }

            var xrefOffset = Encoding.ASCII.GetByteCount(pdf.ToString());
            pdf.Append($"xref\n0 {objects.Count + 1}\n");
            pdf.Append("0000000000 65535 f \n");
            for (int i = 1; i < offsets.Count; i++)
            {
                pdf.Append($"{offsets[i]:D10} 00000 n \n");
            }

            pdf.Append("trailer\n");
            pdf.Append($"<< /Size {objects.Count + 1} /Root 1 0 R >>\n");
            pdf.Append("startxref\n");
            pdf.Append($"{xrefOffset}\n");
            pdf.Append("%%EOF");

            return Encoding.ASCII.GetBytes(pdf.ToString());
        }

        private static string EscapePdfText(string input)
        {
            var sb = new StringBuilder(input.Length);
            foreach (var ch in input)
            {
                if (ch == '\\' || ch == '(' || ch == ')')
                {
                    sb.Append('\\').Append(ch);
                }
                else if (ch >= 32 && ch <= 126)
                {
                    sb.Append(ch);
                }
                else
                {
                    sb.Append('?');
                }
            }
            return sb.ToString();
        }
    }
}
