namespace ClickBusAcessivel.Domain.Entities;

public class Seat
{
    public string Id { get; set; } = "";
    public string TripId { get; set; } = "";
    public int Number { get; set; }
    public bool IsAvailable { get; set; } = true;
}
