using System.Text.Json;
using ClickBusAcessivel.App.Features.Bookings;
using ClickBusAcessivel.App.Features.Trips;
using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Ports;

namespace ClickBusAcessivel.App.Features.Voice;

/// <summary>
/// Fronteira entre conversa e regras de negocio: o modelo pede uma ferramenta tipada, o backend valida
/// identidade, argumentos e regras, executa e devolve o resultado VERDADEIRO. Nada de SQL nem de mutacao
/// direta pelo modelo.
/// </summary>
public class VoiceService
{
    private readonly IVoiceSessionProvider _provider;
    private readonly TripSearchService _trips;
    private readonly BookingService _bookings;

    public VoiceService(IVoiceSessionProvider provider, TripSearchService trips, BookingService bookings)
    {
        _provider = provider;
        _trips = trips;
        _bookings = bookings;
    }

    public bool IsSimulated => _provider.IsSimulated;
    public string Mode => _provider.Mode;

    public async Task<VoiceSessionCredential> CreateSessionAsync(string userId, string displayName, bool preferShortAnswers, CancellationToken ct = default)
        => await _provider.CreateSessionAsync(new VoiceSessionRequest(userId, displayName, preferShortAnswers), ct);

    public async Task<ToolCallResult> ExecuteAsync(string userId, ToolCallRequest request, CancellationToken ct = default)
    {
        var name = (request.Name ?? "").Trim();
        if (name.Length == 0) return Error(name, "validacao", "Informe a ferramenta a executar.");

        try
        {
            using var args = new ToolArgs(request.ArgumentsJson);
            switch (name)
            {
                case "search_trips":
                {
                    var date = args.Date("date") ?? throw new DomainValidationException("Informe a data da viagem.");
                    var result = await _trips.SearchAsync(
                        args.String("origin") ?? "", args.String("destination") ?? "", date, args.Int("passengers") ?? 1, ct);
                    return Ok(name, result);
                }
                case "get_trip_details":
                    return Ok(name, await _trips.GetDetailsAsync(args.String("trip_id") ?? "", ct));

                case "select_seat":
                {
                    var tripId = args.String("trip_id") ?? throw new DomainValidationException("Informe a viagem.");
                    var seatNumber = args.Int("seat_number") ?? throw new DomainValidationException("Informe o assento.");
                    var details = await _trips.GetDetailsAsync(tripId, ct);
                    var seat = details.Seats.FirstOrDefault(s => s.Number == seatNumber)
                        ?? throw new DomainValidationException($"O assento {seatNumber:00} nao existe nessa viagem.");
                    if (!seat.IsAvailable)
                        throw new DomainValidationException($"O assento {seatNumber:00} ja esta ocupado. Quer que eu sugira outro?");
                    return Ok(name, seat);
                }
                case "create_booking_draft":
                {
                    var tripId = args.String("trip_id") ?? throw new DomainValidationException("Informe a viagem.");
                    var seats = args.IntArray("seats") ?? throw new DomainValidationException("Informe os assentos.");
                    var passenger = args.String("passenger_name") ?? throw new DomainValidationException("Informe o nome do passageiro.");
                    var key = args.String("idempotency_key");
                    var draft = await _bookings.CreateDraftAsync(userId, tripId, seats, passenger, key, seats.Length, ct);
                    return Ok(name, new { draft.BookingId, draft.Status, draft.PriceLabel, draft.Seats, aviso = "Reserva preparada, sem cobranca. Peca a confirmacao explicita antes de concluir." });
                }
                case "confirm_purchase":
                    return Ok(name, await _bookings.ConfirmAsync(userId, args.String("booking_id") ?? "", args.String("confirmation"), ct));

                case "list_my_trips":
                    return Ok(name, await _bookings.ListMineAsync(userId, ct));

                case "get_ticket":
                    return Ok(name, await _bookings.GetTicketAsync(userId, args.String("booking_id") ?? "", ct));

                case "change_booking":
                    return Ok(name, await _bookings.ChangeAsync(userId, args.String("booking_id") ?? "",
                        args.String("new_trip_id"), args.IntArray("seats"), args.String("confirmation"), ct));

                case "cancel_booking":
                    return Ok(name, await _bookings.CancelAsync(userId, args.String("booking_id") ?? "", args.String("confirmation"), ct));

                case "get_boarding_info":
                {
                    var tripId = args.String("trip_id") ?? throw new DomainValidationException("Informe a viagem.");
                    var boarding = await _trips.GetBoardingAsync(tripId, ct);
                    return Ok(name, boarding);
                }
                case "get_terminal_directions":
                {
                    var tripId = args.String("trip_id") ?? throw new DomainValidationException("Informe a viagem.");
                    var boarding = await _trips.GetBoardingAsync(tripId, ct);
                    return Ok(name, new
                    {
                        boarding,
                        passos = new[]
                        {
                            "Fique no saguão principal e siga as placas de embarque interestadual.",
                            $"Procure o {boarding.Platform}.",
                            $"O {boarding.Gate} fica ao lado do painel de partidas.",
                            $"Embarque previsto para as {boarding.BoardingStartsAt}."
                        },
                        aviso = "Orientacao de demonstracao: nao usa mapa nem localizacao real."
                    });
                }
                case "request_human_help":
                    return Ok(name, new
                    {
                        disponivel = false,
                        mensagem = "Neste prototipo nao existe canal de atendimento real. Posso continuar te ajudando por voz ou pela tela.",
                        alternativa = "Guichê de atendimento do terminal (orientacao simulada)."
                    });

                default:
                    return Error(name, "ferramenta_desconhecida", $"A ferramenta {name} nao existe neste prototipo.");
            }
        }
        catch (DomainValidationException ex) { return Error(name, "validacao", ex.Message); }
        catch (ConfirmationRequiredException ex) { return Error(name, "confirmacao_obrigatoria", ex.Message); }
        catch (EntityNotFoundException ex) { return Error(name, "nao_encontrado", ex.Message); }
        catch (JsonException) { return Error(name, "validacao", "Nao entendi os argumentos dessa acao."); }
    }

    private static ToolCallResult Ok(string name, object? data) => new(name, true, null, null, data);
    private static ToolCallResult Error(string name, string code, string message) => new(name, false, code, message, null);

    /// <summary>Leitura tolerante dos argumentos: tipo errado vira erro de validacao, nunca excecao solta.</summary>
    private sealed class ToolArgs : IDisposable
    {
        private readonly JsonDocument _doc;

        public ToolArgs(string? json)
        {
            try { _doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(json) ? "{}" : json); }
            catch (JsonException) { throw new DomainValidationException("Nao entendi os argumentos dessa acao."); }
        }

        public string? String(string name)
            => _doc.RootElement.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() : null;

        public int? Int(string name)
            => _doc.RootElement.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.Number && v.TryGetInt32(out var i) ? i : null;

        public int[]? IntArray(string name)
        {
            if (!_doc.RootElement.TryGetProperty(name, out var v) || v.ValueKind != JsonValueKind.Array) return null;
            var list = new List<int>();
            foreach (var item in v.EnumerateArray())
            {
                if (item.ValueKind != JsonValueKind.Number || !item.TryGetInt32(out var i)) return null;
                list.Add(i);
            }
            return list.ToArray();
        }

        public DateOnly? Date(string name)
            => DateOnly.TryParse(String(name), out var d) ? d : null;

        public void Dispose() => _doc.Dispose();
    }
}
