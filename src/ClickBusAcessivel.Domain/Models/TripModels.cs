using ClickBusAcessivel.Domain.Exceptions;

namespace ClickBusAcessivel.Domain.Models;

/// <summary>Consulta de viagem. Validacao no dominio, com mensagens curtas para leitura em voz.</summary>
public sealed record TripSearchQuery(string OriginCityId, string DestinationCityId, DateTime Date, int Passengers = 1)
{
    public const int MaxPassengers = 10;
    public const int MaxAdvanceDays = 400;

    public void Validate()
    {
        if (string.IsNullOrWhiteSpace(OriginCityId))
            throw new DomainValidationException("Informe a cidade de origem.");
        if (string.IsNullOrWhiteSpace(DestinationCityId))
            throw new DomainValidationException("Informe a cidade de destino.");
        if (string.Equals(OriginCityId, DestinationCityId, StringComparison.OrdinalIgnoreCase))
            throw new DomainValidationException("Origem e destino precisam ser diferentes.");
        if (Date.Date < DateTime.Today)
            throw new DomainValidationException("A data precisa ser hoje ou uma data futura.");
        if (Date.Date > DateTime.Today.AddDays(MaxAdvanceDays))
            throw new DomainValidationException($"A data nao pode passar de {MaxAdvanceDays} dias.");
        if (Passengers < 1)
            throw new DomainValidationException("Informe pelo menos um passageiro.");
        if (Passengers > MaxPassengers)
            throw new DomainValidationException($"No maximo {MaxPassengers} passageiros por compra neste prototipo.");
    }
}

public sealed record TripOption(
    string TripId, string CompanyName, string OriginCity, string DestinationCity,
    DateTime Departure, DateTime Arrival, TimeSpan Duration, decimal PriceBrl,
    int AvailableSeats, string ServiceClass);

public sealed record SeatOption(int Number, bool IsAvailable);

public sealed record TripDetails(
    string TripId, string CompanyName, string OriginCity, string DestinationCity,
    DateTime Departure, DateTime Arrival, decimal PriceBrl, string ServiceClass,
    IReadOnlyList<SeatOption> Seats, IReadOnlyList<string> Conditions);

public sealed record BoardingSnapshot(
    string TripId, string Status, string Platform, string Gate, DateTime BoardingStartsAt,
    string Instructions, DateTime UpdatedAt);
