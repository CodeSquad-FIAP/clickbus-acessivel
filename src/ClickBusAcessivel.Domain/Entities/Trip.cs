namespace ClickBusAcessivel.Domain.Entities;

/// <summary>Partida ofertada (grade sintetica de demonstracao).</summary>
public class Trip
{
    public string Id { get; set; } = "";
    public string CompanyId { get; set; } = "";
    public string OriginCityId { get; set; } = "";
    public string DestinationCityId { get; set; } = "";
    public DateTime Departure { get; set; }
    public DateTime Arrival { get; set; }
    public decimal PriceBrl { get; set; }
    public string ServiceClass { get; set; } = "Convencional";

    public TransportCompany? Company { get; set; }
    public City? Origin { get; set; }
    public City? Destination { get; set; }
    public List<Seat> Seats { get; set; } = new();

    public TimeSpan Duration => Arrival - Departure;
}
