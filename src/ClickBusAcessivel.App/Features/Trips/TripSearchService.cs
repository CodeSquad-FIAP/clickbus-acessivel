using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Models;
using ClickBusAcessivel.Domain.Ports;

namespace ClickBusAcessivel.App.Features.Trips;

/// <summary>
/// Caso de uso de consulta de viagens. Nao fala com o banco direto: usa a porta ITripCatalog (adaptador),
/// o que mantem a troca do modo demonstracao por integracao autorizada sem reescrever a aplicacao.
/// </summary>
public class TripSearchService
{
    public const string Disclaimer = "Dados de demonstracao: horarios, precos e assentos sao sinteticos e nao representam a ClickBus.";

    private readonly ITripCatalog _catalog;

    public TripSearchService(ITripCatalog catalog) => _catalog = catalog;

    public bool IsSimulated => _catalog.SourceKind == "demonstracao";

    public async Task<TripSearchResponse> SearchAsync(
        string origin, string destination, DateOnly date, int passengers, CancellationToken ct = default)
    {
        var query = new TripSearchQuery(origin, destination, date.ToDateTime(TimeOnly.MinValue), passengers);
        var options = await _catalog.SearchTripsAsync(query, ct);
        return new TripSearchResponse(
            _catalog.SourceKind, IsSimulated, options.Count,
            options.Select(Map).ToList(), Disclaimer);
    }

    public async Task<TripDetailsDto> GetDetailsAsync(string tripId, CancellationToken ct = default)
    {
        if (string.IsNullOrWhiteSpace(tripId))
            throw new DomainValidationException("Informe a viagem que voce quer consultar.");

        var details = await _catalog.GetTripDetailsAsync(tripId, ct)
            ?? throw new EntityNotFoundException("Nao encontrei essa viagem.");

        return new TripDetailsDto(
            details.TripId, details.CompanyName, details.OriginCity, details.DestinationCity,
            Label(details.Departure), Label(details.Arrival), details.PriceBrl, Money(details.PriceBrl),
            details.ServiceClass,
            details.Seats.Select(s => new SeatOptionDto(s.Number, s.IsAvailable, $"Assento {s.Number:00}")).ToList(),
            details.Conditions, Disclaimer);
    }

    public async Task<BoardingInfoDto> GetBoardingAsync(string tripId, CancellationToken ct = default)
    {
        if (string.IsNullOrWhiteSpace(tripId))
            throw new DomainValidationException("Informe a viagem.");

        var boarding = await _catalog.GetBoardingInfoAsync(tripId, ct)
            ?? throw new EntityNotFoundException("Nao encontrei informacao de embarque para essa viagem.");

        return new BoardingInfoDto(
            boarding.TripId, boarding.Status, boarding.Platform, boarding.Gate,
            boarding.BoardingStartsAt.ToString("HH:mm"), boarding.Instructions,
            boarding.UpdatedAt.ToString("dd/MM 'as' HH:mm"), _catalog.SourceKind, IsSimulated,
            "Informacao de embarque de demonstracao: plataforma e portao sao simulados.");
    }

    private static TripOptionDto Map(TripOption o) => new(
        o.TripId, o.CompanyName, o.OriginCity, o.DestinationCity,
        o.Departure.ToString("dd/MM/yyyy"), o.Departure.ToString("HH:mm"), o.Arrival.ToString("HH:mm"),
        Duration(o.Duration), o.PriceBrl, Money(o.PriceBrl), o.AvailableSeats, o.ServiceClass);

    private static string Label(DateTime dt) => dt.ToString("dd/MM/yyyy 'as' HH:mm");
    private static string Money(decimal v) => v.ToString("C", new System.Globalization.CultureInfo("pt-BR"));
    private static string Duration(TimeSpan d) => $"{(int)d.TotalHours}h{d.Minutes:00}";
}
