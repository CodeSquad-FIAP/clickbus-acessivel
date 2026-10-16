namespace ClickBusAcessivel.Domain.Entities;

public class Ticket
{
    public string Id { get; set; } = "";
    public string BookingId { get; set; } = "";
    public string Code { get; set; } = "";
    public string QrPayload { get; set; } = "";
}
