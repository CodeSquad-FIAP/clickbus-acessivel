using System.Security.Cryptography;
using System.Text;
using ClickBusAcessivel.Domain.Entities;
using QRCoder;

namespace ClickBusAcessivel.App.Features.Bookings;

/// <summary>Codigo e QR DEMONSTRATIVOS: identificam o pedido do prototipo, nao valem embarque real.</summary>
public static class TicketCode
{
    public static string For(string bookingId)
    {
        var hash = SHA256.HashData(Encoding.UTF8.GetBytes(bookingId));
        return "CB" + Convert.ToHexString(hash)[..10];
    }

    public static string QrPayload(Booking booking, string tripId, IEnumerable<int> seats)
        => $"CLICKBUS-ACESSIVEL|SIMULADO|{booking.ConfirmationCode}|{tripId}|assentos:{string.Join("-", seats)}";

    /// <summary>
    /// PNG em data URI (PngByteQRCode): funciona no navegador sem dependencia de System.Drawing.
    /// </summary>
    public static string PngDataUri(string payload)
    {
        using var generator = new QRCodeGenerator();
        using var data = generator.CreateQrCode(payload, QRCodeGenerator.ECCLevel.M);
        var png = new PngByteQRCode(data).GetGraphic(10);
        return "data:image/png;base64," + Convert.ToBase64String(png);
    }
}
