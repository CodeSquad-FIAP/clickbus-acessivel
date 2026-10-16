using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Models;
using ClickBusAcessivel.Domain.Ports;
using Microsoft.EntityFrameworkCore;

namespace ClickBusAcessivel.App.Features.Trips;

/// <summary>
/// Caso de uso de consulta de viagens. Nao fala com o banco direto: usa a porta ITripCatalog (adaptador),
/// o que permite trocar a fonte de dados sem reescrever a aplicacao.
/// </summary>
public class TripSearchService
{
    public const string Disclaimer = "Horarios e valores podem mudar ate o embarque; o valor final aparece antes de confirmar.";

    private readonly ITripCatalog _catalog;
    private readonly AppDbContext _db;

    public TripSearchService(ITripCatalog catalog, AppDbContext db)
    {
        _catalog = catalog;
        _db = db;
    }

    /// <summary>Aceita o id da cidade ou o nome falado ("sao paulo", "São Paulo/SP", "rio").</summary>
    private async Task<string> ResolverCidadeAsync(string valor, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(valor)) return valor;
        var cidades = await _db.Cities.AsNoTracking().Select(c => new { c.Id, c.Name, c.State }).ToListAsync(ct);
        if (cidades.Any(c => string.Equals(c.Id, valor, StringComparison.OrdinalIgnoreCase))) return valor;

        var alvo = NormalizarTexto(valor);
        var exata = cidades.FirstOrDefault(c => NormalizarTexto(c.Name) == alvo || NormalizarTexto(c.Name + " " + c.State) == alvo);
        if (exata != null) return exata.Id;
        var parcial = cidades.FirstOrDefault(c => NormalizarTexto(c.Name).StartsWith(alvo) || alvo.StartsWith(NormalizarTexto(c.Name)));
        if (parcial != null) return parcial.Id;
        var apelidos = new Dictionary<string, string>
        {
            ["rio"] = "Rio de Janeiro", ["sp"] = "São Paulo", ["bh"] = "Belo Horizonte", ["floripa"] = "Florianópolis"
        };
        if (apelidos.TryGetValue(alvo, out var nome))
            return cidades.FirstOrDefault(c => c.Name == nome)?.Id ?? valor;
        return valor;
    }

    private static string NormalizarTexto(string texto)
        => string.Join(' ', new string(texto.ToLowerInvariant().Normalize(System.Text.NormalizationForm.FormD)
            .Where(c => System.Globalization.CharUnicodeInfo.GetUnicodeCategory(c) != System.Globalization.UnicodeCategory.NonSpacingMark)
            .Select(c => char.IsLetterOrDigit(c) ? c : ' ').ToArray())
            .Split(' ', StringSplitOptions.RemoveEmptyEntries));

    public bool IsSimulated => _catalog.SourceKind == "demonstracao";

    public async Task<TripSearchResponse> SearchAsync(
        string origin, string destination, DateOnly date, int passengers, CancellationToken ct = default)
    {
        var origemId = await ResolverCidadeAsync(origin, ct);
        var destinoId = await ResolverCidadeAsync(destination, ct);
        var query = new TripSearchQuery(origemId, destinoId, date.ToDateTime(TimeOnly.MinValue), passengers);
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
            boarding.UpdatedAt.ToString("dd/MM 'às' HH:mm"), _catalog.SourceKind, IsSimulated,
            "Chegue ao terminal com 30 minutos de antecedencia.");
    }

    private static TripOptionDto Map(TripOption o) => new(
        o.TripId, o.CompanyName, o.OriginCity, o.DestinationCity,
        o.Departure.ToString("dd/MM/yyyy"), o.Departure.ToString("HH:mm"), o.Arrival.ToString("HH:mm"),
        Duration(o.Duration), o.PriceBrl, Money(o.PriceBrl), o.AvailableSeats, o.ServiceClass);

    private static string Label(DateTime dt) => dt.ToString("dd/MM/yyyy 'às' HH:mm");
    private static string Money(decimal v) => v.ToString("C", new System.Globalization.CultureInfo("pt-BR"));
    private static string Duration(TimeSpan d) => $"{(int)d.TotalHours}h{d.Minutes:00}";
}
