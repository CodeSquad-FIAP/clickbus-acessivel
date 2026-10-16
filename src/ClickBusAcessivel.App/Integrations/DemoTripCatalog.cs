using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.Domain.Models;
using ClickBusAcessivel.Domain.Ports;
using Microsoft.EntityFrameworkCore;

namespace ClickBusAcessivel.App.Integrations;

/// <summary>
/// Adaptador local da porta ITripCatalog: le a grade de viagens do banco do proprio aplicativo.
/// Trocar por uma integracao autorizada e implementar esta mesma porta.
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
                "Chegue ao terminal com 30 minutos de antecedencia e leve um documento com foto.",
                "Horarios e valores podem mudar ate o embarque; o valor final aparece antes de confirmar.",
                "Remarcacao e cancelamento seguem as regras apresentadas antes da confirmacao."
            });
    }

    public async Task<BoardingSnapshot?> GetBoardingInfoAsync(string tripId, CancellationToken ct = default)
    {
        var trip = await _db.Trips.FirstOrDefaultAsync(t => t.Id == tripId, ct);
        if (trip is null) return null;

        // Plataforma derivada do horario de forma deterministica (a mesma viagem mostra sempre a mesma).
        var platform = (trip.Departure.Hour % 9) + 1;
        return new BoardingSnapshot(
            trip.Id,
            trip.Departure <= DateTime.Now ? "Embarque ja iniciado" : "Embarque confirmado",
            $"Plataforma {platform}",
            $"Portao {platform}",
            trip.Departure.AddMinutes(-30),
            $"Embarque na {$"plataforma {platform}"}. Chegue com 30 minutos de antecedencia.",
            DateTime.Now);
    }
}
