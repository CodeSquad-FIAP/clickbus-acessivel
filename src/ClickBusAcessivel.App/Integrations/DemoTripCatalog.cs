using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.Domain.Models;
using ClickBusAcessivel.Domain.Ports;
using Microsoft.EntityFrameworkCore;

namespace ClickBusAcessivel.App.Integrations;

/// <summary>
/// ADAPTADOR DE DEMONSTRACAO da porta ITripCatalog. Le apenas a grade sintetica local.
/// Nao existe integracao com sistemas internos da ClickBus neste prototipo.
/// </summary>
public class DemoTripCatalog : ITripCatalog
{
    private readonly AppDbContext _db;

    public DemoTripCatalog(AppDbContext db) => _db = db;

    public string SourceKind => "demonstracao";

    public async Task<IReadOnlyList<TripOption>> SearchTripsAsync(TripSearchQuery query, CancellationToken ct = default)
    {
        query.Validate();
        var dayStart = query.Date.Date;
        var dayEnd = dayStart.AddDays(1);

        var trips = await _db.Trips
            .Include(t => t.Company).Include(t => t.Origin).Include(t => t.Destination).Include(t => t.Seats)
            .Where(t => t.OriginCityId == query.OriginCityId
                     && t.DestinationCityId == query.DestinationCityId
                     && t.Departure >= dayStart && t.Departure < dayEnd)
            .OrderBy(t => t.Departure)
            .ToListAsync(ct);

        return trips
            .Select(t => new TripOption(
                t.Id,
                t.Company?.Name ?? "Viacao nao informada",
                t.Origin?.DisplayName ?? t.OriginCityId,
                t.Destination?.DisplayName ?? t.DestinationCityId,
                t.Departure, t.Arrival, t.Duration, t.PriceBrl,
                t.Seats.Count(s => s.IsAvailable),
                t.ServiceClass))
            .Where(o => o.AvailableSeats >= query.Passengers)
            .ToList();
    }

    public async Task<TripDetails?> GetTripDetailsAsync(string tripId, CancellationToken ct = default)
    {
        var trip = await _db.Trips
            .Include(t => t.Company).Include(t => t.Origin).Include(t => t.Destination).Include(t => t.Seats)
            .FirstOrDefaultAsync(t => t.Id == tripId, ct);
        if (trip is null) return null;

        return new TripDetails(
            trip.Id,
            trip.Company?.Name ?? "Viacao nao informada",
            trip.Origin?.DisplayName ?? trip.OriginCityId,
            trip.Destination?.DisplayName ?? trip.DestinationCityId,
            trip.Departure, trip.Arrival, trip.PriceBrl, trip.ServiceClass,
            trip.Seats.OrderBy(s => s.Number).Select(s => new SeatOption(s.Number, s.IsAvailable)).ToList(),
            new[]
            {
                "Dados de demonstracao: horarios, precos e assentos nao sao reais.",
                "O pagamento deste prototipo e simulado e nao movimenta dinheiro.",
                "Remarcacao e cancelamento seguem regras simuladas, apresentadas antes de confirmar."
            });
    }

    public async Task<BoardingSnapshot?> GetBoardingInfoAsync(string tripId, CancellationToken ct = default)
    {
        var trip = await _db.Trips.FirstOrDefaultAsync(t => t.Id == tripId, ct);
        if (trip is null) return null;

        // Embarque simulado: plataforma derivada do horario (deterministico), sem dado operacional real.
        var platform = (trip.Departure.Hour % 9) + 1;
        return new BoardingSnapshot(
            trip.Id,
            trip.Departure <= DateTime.Now ? "Embarque encerrado (simulado)" : "Confirmado (simulado)",
            $"Plataforma {platform}",
            $"Portao {platform}",
            trip.Departure.AddMinutes(-30),
            $"Embarque simulado na plataforma {platform}. Chegue com 30 minutos de antecedencia.",
            DateTime.Now);
    }
}
