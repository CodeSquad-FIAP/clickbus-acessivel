using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.Domain;
using ClickBusAcessivel.Domain.Entities;
using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Models;
using ClickBusAcessivel.Domain.Ports;
using ClickBusAcessivel.Domain.Services;
using Microsoft.EntityFrameworkCore;

namespace ClickBusAcessivel.App.Features.Bookings;

/// <summary>
/// Caso de uso de compra e gestao. Toda acao com efeito exige "sim, confirmo" explicito,
/// usa idempotencia contra fala repetida/reconexao e devolve somente o resultado verdadeiro.
/// </summary>
public class BookingService
{
    public const string Disclaimer = "Compra simulada: nenhuma cobranca real foi feita e nenhum dado de cartao e armazenado.";
    private const int MaxTicketChanges = BookingPolicy.MaxChangesPerBooking;

    private readonly AppDbContext _db;
    private readonly ITripCatalog _catalog;

    public BookingService(AppDbContext db, ITripCatalog catalog)
    {
        _db = db;
        _catalog = catalog;
    }

    public async Task<BookingSummaryDto> CreateDraftAsync(
        string userId, string? tripId, int[]? seats, string? passengerName, string? idempotencyKey, int? passengers, CancellationToken ct = default)
    {
        if (string.IsNullOrWhiteSpace(tripId)) throw new DomainValidationException("Informe a viagem escolhida.");
        if (string.IsNullOrWhiteSpace(passengerName)) throw new DomainValidationException("Informe o nome do passageiro.");
        if (seats is null || seats.Length == 0) throw new DomainValidationException("Escolha pelo menos um assento.");
        if (passengers.HasValue && passengers.Value != seats.Length)
            throw new DomainValidationException("A quantidade de assentos precisa bater com o numero de passageiros.");

        var distinct = seats.Distinct().OrderBy(s => s).ToArray();
        if (distinct.Length != seats.Length) throw new DomainValidationException("Ha assento repetido no pedido.");
        if (distinct.Any(s => s < 1 || s > DemoScheduleLimits.SeatsPerTrip))
            throw new DomainValidationException($"Assento invalido: use de 1 a {DemoScheduleLimits.SeatsPerTrip}.");

        // Idempotencia: a mesma chave devolve o mesmo rascunho em vez de criar outro pedido.
        if (!string.IsNullOrWhiteSpace(idempotencyKey))
        {
            var existing = await LoadByKeyAsync(userId, idempotencyKey!, ct);
            if (existing is not null) return await MapAsync(existing, ct);
        }

        var trip = await _db.Trips.Include(t => t.Seats).Include(t => t.Company).Include(t => t.Origin).Include(t => t.Destination)
            .FirstOrDefaultAsync(t => t.Id == tripId, ct)
            ?? throw new EntityNotFoundException("Nao encontrei essa viagem.");

        var chosen = trip.Seats.Where(s => distinct.Contains(s.Number)).ToList();
        if (chosen.Count != distinct.Length) throw new DomainValidationException("Um dos assentos nao existe nessa viagem.");
        var occupied = chosen.Where(s => !s.IsAvailable).Select(s => s.Number).ToList();
        if (occupied.Count > 0) throw new DomainValidationException($"O assento {occupied[0]:00} ja esta ocupado. Escolha outro.");

        foreach (var seat in chosen) seat.IsAvailable = false;   // reserva temporaria no rascunho

        var booking = new Booking
        {
            Id = Guid.NewGuid().ToString("N"),
            UserId = userId,
            TripId = trip.Id,
            Status = BookingStatus.Draft,
            TotalPriceBrl = trip.PriceBrl * chosen.Count,
            PassengerName = passengerName.Trim(),
            CreatedAt = DateTime.UtcNow,
            IdempotencyKey = string.IsNullOrWhiteSpace(idempotencyKey) ? null : idempotencyKey!.Trim(),
            PaymentIsSimulated = true
        };
        booking.Seats = chosen.Select(s => new BookingSeat
        {
            Id = Guid.NewGuid().ToString("N"),
            BookingId = booking.Id,
            SeatNumber = s.Number
        }).ToList();

        _db.Bookings.Add(booking);
        await _db.SaveChangesAsync(ct);
        return await MapAsync(booking, ct);
    }

    public async Task<BookingSummaryDto> ConfirmAsync(string userId, string bookingId, string? confirmation, CancellationToken ct = default)
    {
        var booking = await LoadAsync(userId, bookingId, ct);

        // A confirmacao explicita e exigida SEMPRE, inclusive na repeticao: acao com efeito nunca
        // responde sucesso a um "sim" generico so porque ela ja havia sido aplicada.
        ConfirmationPolicy.RequireExplicitConfirmation(confirmation, "confirmar a compra");
        if (booking.Status == BookingStatus.Confirmed) return await MapAsync(booking, ct);  // repeticao nao duplica a compra

        booking.Status = BookingStatus.Confirmed;
        booking.ConfirmedAt = DateTime.UtcNow;
        booking.ConfirmationCode = TicketCode.For(booking.Id);
        _db.Tickets.Add(new Ticket
        {
            Id = Guid.NewGuid().ToString("N"),
            BookingId = booking.Id,
            Code = booking.ConfirmationCode,
            QrPayload = TicketCode.QrPayload(booking, booking.TripId, booking.Seats.Select(s => s.SeatNumber))
        });
        await _db.SaveChangesAsync(ct);
        return await MapAsync(booking, ct);
    }

    public async Task<IReadOnlyList<BookingSummaryDto>> ListMineAsync(string userId, CancellationToken ct = default)
    {
        var bookings = await Query().Where(b => b.UserId == userId).OrderByDescending(b => b.CreatedAt).ToListAsync(ct);
        var result = new List<BookingSummaryDto>(bookings.Count);
        foreach (var booking in bookings) result.Add(await MapAsync(booking, ct));
        return result;
    }

    public async Task<BookingSummaryDto> GetAsync(string userId, string bookingId, CancellationToken ct = default)
        => await MapAsync(await LoadAsync(userId, bookingId, ct), ct);

    /// <summary>Apresenta as condicoes do cancelamento SEM executar nada (etapa obrigatoria antes da confirmacao).</summary>
    public async Task<RefundQuote> QuoteCancelAsync(string userId, string bookingId, CancellationToken ct = default)
    {
        var booking = await LoadAsync(userId, bookingId, ct);
        var trip = await _db.Trips.FirstAsync(t => t.Id == booking.TripId, ct);
        BookingPolicy.EnsureCanCancel(booking, trip.Departure, DateTime.Now);
        return BookingPolicy.QuoteCancellation(trip.Departure, DateTime.Now, booking.TotalPriceBrl);
    }

    public async Task<BookingSummaryDto> CancelAsync(string userId, string bookingId, string? confirmation, CancellationToken ct = default)
    {
        var booking = await LoadAsync(userId, bookingId, ct);
        if (booking.Status == BookingStatus.Cancelled)
        {
            ConfirmationPolicy.RequireExplicitConfirmation(confirmation, "confirmar o cancelamento");
            return await MapAsync(booking, ct);
        }

        var trip = await _db.Trips.Include(t => t.Seats).FirstAsync(t => t.Id == booking.TripId, ct);
        BookingPolicy.EnsureCanCancel(booking, trip.Departure, DateTime.Now);
        var quote = BookingPolicy.QuoteCancellation(trip.Departure, DateTime.Now, booking.TotalPriceBrl);

        ConfirmationPolicy.RequireExplicitConfirmation(confirmation, $"cancelar a viagem (reembolso simulado de {quote.RefundBrl:C})");

        booking.Status = BookingStatus.Cancelled;
        booking.CancelledAt = DateTime.UtcNow;
        booking.RefundBrl = quote.RefundBrl;
        ReleaseSeats(trip, booking.Seats.Select(s => s.SeatNumber));
        await _db.SaveChangesAsync(ct);
        return await MapAsync(booking, ct);
    }

    public async Task<BookingSummaryDto> ChangeAsync(string userId, string bookingId, string? newTripId, int[]? newSeats, string? confirmation, CancellationToken ct = default)
    {
        var booking = await LoadAsync(userId, bookingId, ct);
        var trip = await _db.Trips.Include(t => t.Seats).FirstAsync(t => t.Id == booking.TripId, ct);
        BookingPolicy.EnsureCanChange(booking, trip.Departure, DateTime.Now);

        if (string.IsNullOrWhiteSpace(newTripId)) throw new DomainValidationException("Informe a nova viagem.");
        if (string.Equals(newTripId, booking.TripId, StringComparison.Ordinal)) throw new DomainValidationException("A nova viagem precisa ser diferente da atual.");
        if (newSeats is null || newSeats.Length != booking.Seats.Count)
            throw new DomainValidationException($"Escolha {booking.Seats.Count} assento(s) na nova viagem.");

        var target = await _db.Trips.Include(t => t.Seats).Include(t => t.Company).Include(t => t.Origin).Include(t => t.Destination)
            .FirstOrDefaultAsync(t => t.Id == newTripId, ct)
            ?? throw new EntityNotFoundException("Nao encontrei a nova viagem.");
        if (target.OriginCityId != trip.OriginCityId || target.DestinationCityId != trip.DestinationCityId)
            throw new DomainValidationException("A remarcacao neste prototipo mantem a mesma origem e o mesmo destino.");

        var distinct = newSeats.Distinct().OrderBy(s => s).ToArray();
        var chosen = target.Seats.Where(s => distinct.Contains(s.Number)).ToList();
        if (chosen.Count != distinct.Length) throw new DomainValidationException("Um dos assentos nao existe na nova viagem.");
        var occupied = chosen.Where(s => !s.IsAvailable).Select(s => s.Number).ToList();
        if (occupied.Count > 0) throw new DomainValidationException($"O assento {occupied[0]:00} ja esta ocupado na nova viagem.");

        var difference = (target.PriceBrl - trip.PriceBrl) * chosen.Count;
        var money = difference > 0 ? $"custo adicional simulado de {difference:C}" : difference < 0 ? $"credito simulado de {Math.Abs(difference):C}" : "sem diferenca de preco";
        ConfirmationPolicy.RequireExplicitConfirmation(confirmation, $"remarcar para {target.Departure:dd/MM 'as' HH:mm} ({money})");

        ReleaseSeats(trip, booking.Seats.Select(s => s.SeatNumber));
        foreach (var seat in chosen) seat.IsAvailable = false;

        booking.TripId = target.Id;
        booking.TotalPriceBrl = target.PriceBrl * chosen.Count;
        booking.ChangeCount++;
        booking.Seats = chosen.Select(s => new BookingSeat
        {
            Id = Guid.NewGuid().ToString("N"),
            BookingId = booking.Id,
            SeatNumber = s.Number
        }).ToList();

        var ticket = await _db.Tickets.FirstOrDefaultAsync(t => t.BookingId == booking.Id, ct);
        if (ticket is not null)
            ticket.QrPayload = TicketCode.QrPayload(booking, booking.TripId, booking.Seats.Select(s => s.SeatNumber));

        await _db.SaveChangesAsync(ct);
        return await MapAsync(booking, ct);
    }

    public async Task<TicketDto> GetTicketAsync(string userId, string bookingId, CancellationToken ct = default)
    {
        var booking = await LoadAsync(userId, bookingId, ct);
        if (booking.Status != BookingStatus.Confirmed)
            throw new DomainValidationException("O bilhete so existe depois da compra confirmada.");

        var trip = await _db.Trips.Include(t => t.Company).Include(t => t.Origin).Include(t => t.Destination)
            .FirstAsync(t => t.Id == booking.TripId, ct);
        var ticket = await _db.Tickets.FirstOrDefaultAsync(t => t.BookingId == booking.Id, ct)
            ?? throw new EntityNotFoundException("Bilhete nao encontrado.");
        var boarding = await _catalog.GetBoardingInfoAsync(trip.Id, ct);

        return new TicketDto(
            booking.Id, ticket.Code, TicketCode.PngDataUri(ticket.QrPayload),
            $"{trip.Origin?.DisplayName} -> {trip.Destination?.DisplayName} ({trip.Company?.Name})", booking.PassengerName,
            trip.Departure.ToString("dd/MM/yyyy 'as' HH:mm"),
            booking.Seats.Select(s => s.SeatNumber).OrderBy(n => n).ToList(),
            boarding is null ? "Consulte a plataforma no painel do terminal." : $"{boarding.Platform}, {boarding.Gate}. {boarding.Instructions}",
            "Bilhete demonstrativo: nao vale embarque real.");
    }

    private IQueryable<Booking> Query() => _db.Bookings.Include(b => b.Seats);

    private async Task<Booking> LoadAsync(string userId, string bookingId, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(bookingId)) throw new DomainValidationException("Informe o pedido.");
        var booking = await Query().FirstOrDefaultAsync(b => b.Id == bookingId, ct)
            ?? throw new EntityNotFoundException("Nao encontrei esse pedido.");
        // Autorizacao por dono: pedido de outra conta nao e acessivel (nem revela que existe).
        if (!string.Equals(booking.UserId, userId, StringComparison.Ordinal))
            throw new EntityNotFoundException("Nao encontrei esse pedido.");
        return booking;
    }

    private async Task<Booking?> LoadByKeyAsync(string userId, string key, CancellationToken ct)
        => await Query().FirstOrDefaultAsync(b => b.UserId == userId && b.IdempotencyKey == key, ct);

    private static void ReleaseSeats(Trip trip, IEnumerable<int> numbers)
    {
        var set = numbers.ToHashSet();
        foreach (var seat in trip.Seats.Where(s => set.Contains(s.Number))) seat.IsAvailable = true;
    }

    private async Task<BookingSummaryDto> MapAsync(Booking booking, CancellationToken ct)
    {
        var trip = await _db.Trips.Include(t => t.Company).Include(t => t.Origin).Include(t => t.Destination)
            .FirstAsync(t => t.Id == booking.TripId, ct);

        var statusLabel = booking.Status switch
        {
            BookingStatus.Draft => "Rascunho: ainda nao comprado",
            BookingStatus.Confirmed => "Compra confirmada (simulada)",
            _ => "Cancelada"
        };
        var nextStep = booking.Status switch
        {
            BookingStatus.Draft => "Revise os dados e diga \"sim, confirmo\" para comprar.",
            BookingStatus.Confirmed => "Bilhete disponivel. Pec por \"onde eu embarco\" quando estiver no terminal.",
            _ => "Pedido cancelado."
        };

        return new BookingSummaryDto(
            booking.Id, booking.Status.ToString(), statusLabel,
            trip.Id, trip.Company?.Name ?? "", trip.Origin?.DisplayName ?? "", trip.Destination?.DisplayName ?? "",
            trip.Departure.ToString("dd/MM/yyyy 'as' HH:mm"),
            $"{(int)trip.Duration.TotalHours}h{trip.Duration.Minutes:00}",
            booking.Seats.Select(s => s.SeatNumber).OrderBy(n => n).ToList(),
            booking.TotalPriceBrl, booking.TotalPriceBrl.ToString("C", new System.Globalization.CultureInfo("pt-BR")),
            booking.ConfirmationCode, booking.PaymentIsSimulated,
            booking.Status == BookingStatus.Confirmed && booking.ChangeCount < MaxTicketChanges,
            booking.RefundBrl.HasValue ? $"Reembolso simulado: {booking.RefundBrl.Value.ToString("C", new System.Globalization.CultureInfo("pt-BR"))}" : null,
            booking.CreatedAt.ToString("dd/MM 'as' HH:mm"),
            nextStep, Disclaimer);
    }
}

/// <summary>Limite de assentos usado na validacao, alinhado ao gerador de grade.</summary>
public static class DemoScheduleLimits
{
    public const int SeatsPerTrip = 44;
}
