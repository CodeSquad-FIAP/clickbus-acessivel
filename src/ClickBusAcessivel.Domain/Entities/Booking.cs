namespace ClickBusAcessivel.Domain.Entities;

public class Booking
{
    public string Id { get; set; } = "";
    public string UserId { get; set; } = "";
    public string TripId { get; set; } = "";
    public BookingStatus Status { get; set; } = BookingStatus.Draft;
    public List<BookingSeat> Seats { get; set; } = new();
    public decimal TotalPriceBrl { get; set; }
    public string PassengerName { get; set; } = "";
    public DateTime CreatedAt { get; set; }
    public DateTime? ConfirmedAt { get; set; }
    public DateTime? CancelledAt { get; set; }
    public decimal? RefundBrl { get; set; }
    public int ChangeCount { get; set; }
    public string? ConfirmationCode { get; set; }
    /// <summary>Chave de idempotencia: repeticao de fala/reconexao nao pode duplicar a compra.</summary>
    public string? IdempotencyKey { get; set; }
    /// <summary>Pagamento SEMPRE simulado neste prototipo: nenhuma transacao financeira real acontece.</summary>
    public bool PaymentIsSimulated { get; set; } = true;
}

public class BookingSeat
{
    public string Id { get; set; } = "";
    public string BookingId { get; set; } = "";
    public int SeatNumber { get; set; }
}
