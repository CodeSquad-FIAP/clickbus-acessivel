using System.Globalization;
using System.Text.RegularExpressions;
using System.Text;
using System.Text.Json;
using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.App.Features.Bookings;
using ClickBusAcessivel.App.Features.Trips;
using ClickBusAcessivel.Domain.Ports;
using Microsoft.EntityFrameworkCore;

namespace ClickBusAcessivel.App.Features.Voice;

/// <summary>
/// Interpretador de voz SEM CHAVE e SEM CUSTO: entende o pedido em portugues do Brasil por regras,
/// chama as MESMAS ferramentas do servidor (busca, assentos, reserva, compra, bilhete, embarque) e
/// responde falando os dados REAIS que voltaram. E o caminho que funciona em qualquer aparelho,
/// mesmo sem nenhuma chave configurada. Quando existe uma chave de modelo configurada, o mesmo
/// endpoint pode usar o modelo (ver ProvedoresDeCerebro) — a conversa fica mais solta, o resultado igual.
/// </summary>
public class InterpretadorDeVoz : ICerebroDeVoz
{
    public string Nome => "regras";

    private readonly VoiceService _voz;
    private readonly AppDbContext _db;
    private readonly ILogger<InterpretadorDeVoz> _log;

    public InterpretadorDeVoz(VoiceService voz, AppDbContext db, ILogger<InterpretadorDeVoz> log)
    {
        _voz = voz;
        _db = db;
        _log = log;
    }

    private static readonly CultureInfo PtBr = CultureInfo.GetCultureInfo("pt-BR");

    private static readonly Dictionary<string, int> NumerosPorExtenso = new()
    {
        ["um"] = 1, ["uma"] = 1, ["dois"] = 2, ["duas"] = 2, ["tres"] = 3, ["quatro"] = 4,
        ["cinco"] = 5, ["seis"] = 6, ["sete"] = 7, ["oito"] = 8, ["nove"] = 9, ["dez"] = 10
    };

    public async Task<RespostaDeVoz> InterpretarAsync(string userId, string texto, ContextoDeVoz contexto, CancellationToken ct = default)
    {
        var fala = Normalizar(texto);
        if (fala.Length == 0)
            return new RespostaDeVoz("Não ouvi nada. Pode repetir?", "nenhuma", contexto, Ok: false);

        _log.LogInformation("Voz: turno interpretado localmente (etapa {Etapa})", contexto.Etapa ?? "inicial");

        // 1) confirmacao (compra ou cancelamento) — sempre pela frase exata, nunca por "sim" solto
        if (EhConfirmacao(fala) && !string.IsNullOrWhiteSpace(contexto.ReservaId))
        {
            return contexto.Etapa == "cancelamento"
                ? await CancelarConfirmadoAsync(userId, contexto, ct)
                : await ConfirmarCompraAsync(userId, contexto, ct);
        }

        // 2) assuntos independentes da busca
        if (Contem(fala, "minhas viagens", "meus bilhetes", "minhas passagens", "meus pedidos", "minhas compras"))
            return await MinhasViagensAsync(userId, contexto, ct);

        if (Contem(fala, "onde eu embarco", "qual plataforma", "qual portao", "informacao de embarque", "que horas o embarque"))
            return await EmbarqueAsync(userId, contexto, ct);

        if (Contem(fala, "meu bilhete", "mostra o bilhete", "mostrar bilhete", "codigo do bilhete", "quero meu codigo"))
            return await BilheteAsync(userId, contexto, ct);

        if (Contem(fala, "cancelar viagem", "cancelar a viagem", "quero cancelar", "cancela a viagem", "desistir da viagem", "cancelamento"))
            return await IniciarCancelamentoAsync(userId, contexto, ct);

        if (Contem(fala, "ajuda", "o que voce faz", "como funciona"))
            return new RespostaDeVoz(
                "Posso buscar viagens, mostrar horários, preços e assentos livres, reservar, comprar, mostrar seu bilhete, dizer onde você embarca e cancelar. Por exemplo: de São Paulo para o Rio amanhã.",
                "nenhuma", contexto);

        // 3) quer comprar a viagem ja escolhida?
        if (Contem(fala, "quero comprar", "pode comprar", "vou comprar", "fechar a compra", "quero reservar", "pode reservar", "quero essa", "quero esse"))
            return await PrepararCompraAsync(userId, contexto, ct);

        // 4) escolha de assento (numero) ou consulta de assentos
        var numerosDeAssento = ExtrairNumerosDeAssento(fala);
        if (string.IsNullOrWhiteSpace(contexto.ViagemId) && numerosDeAssento.Count > 0 && !string.IsNullOrWhiteSpace(contexto.OrigemId))
        {
            var escolhida = await EscolherViagemAsync(userId, contexto, fala, ct, contexto.OrigemId!, contexto.DestinoId!, contexto.Data!, contexto.Passageiros);
            if (escolhida != null) contexto = escolhida.Contexto;
        }

        if (numerosDeAssento.Count > 0 && !string.IsNullOrWhiteSpace(contexto.ViagemId))
            return await EscolherAssentosAsync(userId, contexto, numerosDeAssento, ct);

        if (Contem(fala, "assento", "assentos", "poltrona", "cadeira"))
            return await MostrarAssentosAsync(userId, contexto, ct);

        // 5) escolha de viagem entre as opcoes ja encontradas
        if (!string.IsNullOrWhiteSpace(contexto.OrigemId) && !string.IsNullOrWhiteSpace(contexto.Data) && EscolhaDeViagem(fala))
        {
            var escolhida = await EscolherViagemAsync(userId, contexto, fala, ct, contexto.OrigemId!, contexto.DestinoId!, contexto.Data!, contexto.Passageiros);
            if (escolhida != null) return escolhida;
        }

        // 6) busca de viagens (com trajeto e, quando dito, data e passageiros)
        var busca = await BuscarAsync(userId, fala, contexto, ct);
        if (busca != null) return busca;

        // 7) mais opcoes quando ela ja pediu um trajeto antes
        if (Contem(fala, "mais opcoes", "mais horarios", "outros horarios", "tem outro") && !string.IsNullOrWhiteSpace(contexto.OrigemId))
        {
            var novamente = await EscolherViagemAsync(userId, contexto, "todas", ct, contexto.OrigemId!, contexto.DestinoId!, contexto.Data!, contexto.Passageiros, listar: true);
            if (novamente != null) return novamente;
        }

        return new RespostaDeVoz(
            "Não entendi o pedido. Você pode dizer: quero ir de São Paulo para o Rio amanhã.",
            "nenhuma", contexto, Ok: false);
    }

    // ------------------------------------------------------------------ intenções

    private async Task<RespostaDeVoz> BuscarAsync(string userId, string fala, ContextoDeVoz contexto, CancellationToken ct)
    {
        var cidades = await _db.Cities.AsNoTracking().Select(c => new { c.Id, c.Name, c.State }).ToListAsync(ct);
        var (origem, destino) = AcharTrajeto(fala, cidades.Select(c => (c.Id, c.Name, c.State)).ToList(), contexto);
        if (origem == null || destino == null) return null!;

        var data = AcharData(fala) ?? DateTime.Today;
        var passageiros = AcharPassageiros(fala) ?? Math.Max(1, contexto.Passageiros);
        var nova = contexto with
        {
            OrigemId = origem.Value.Id,
            DestinoId = destino.Value.Id,
            Data = data.ToString("yyyy-MM-dd"),
            Passageiros = passageiros,
            ViagemId = null,
            Etapa = "busca"
        };

        var resposta = await ChamarAsync<TripSearchResponse>(userId, "search_trips", new
        {
            origin = origem.Value.Id,
            destination = destino.Value.Id,
            date = nova.Data,
            passengers = passageiros
        }, ct);
        if (resposta.Dados == null)
            return new RespostaDeVoz(AvisoDeErro(resposta.Erro), "nenhuma", nova, Ok: false);

        var opcoes = resposta.Dados.Options;
        if (opcoes.Count == 0)
            return new RespostaDeVoz(
                $"Para {rotulo(origem.Value)} a {(passageiros > 1 ? passageiros + " passageiros" : "1 passageiro")} em {DiaFalado(data)} eu não encontrei horários. Quer tentar outra data?",
                "nenhuma", nova, Ok: false);

        var maisBarata = opcoes.OrderBy(o => o.PriceBrl).First();
        var maisConfortavel = opcoes.OrderByDescending(o => PrecoDaClasse(o.ServiceClass)).ThenByDescending(o => o.PriceBrl).First();
        var primeira = opcoes.OrderBy(o => o.DepartureTime).First();

        var fala2 = new StringBuilder();
        fala2.Append($"Achei {opcoes.Count} opções de {rotulo(origem.Value)} para {rotulo(destino.Value)} {DiaFalado(data)}. ");
        fala2.Append($"A primeira sai {primeira.DepartureTime}, {primeira.Company}, classe {primeira.ServiceClass}, {primeira.PriceLabel}, com {primeira.AvailableSeats} assentos livres. ");
        if (maisConfortavel.TripId != maisBarata.TripId)
            fala2.Append($"A mais barata é {maisBarata.DepartureTime}, {maisBarata.PriceLabel}; a mais confortável é {maisConfortavel.DepartureTime}, classe {maisConfortavel.ServiceClass}, {maisConfortavel.PriceLabel}. ");
        fala2.Append("Qual você quer?");

        return new RespostaDeVoz(fala2.ToString(), "resultados", nova);
    }

    private async Task<RespostaDeVoz> EscolherViagemAsync(
        string userId, ContextoDeVoz contexto, string fala, CancellationToken ct,
        string origemId, string destinoId, string data, int passageiros, bool listar = false)
    {
        var resposta = await ChamarAsync<TripSearchResponse>(userId, "search_trips", new
        {
            origin = origemId, destination = destinoId, date = data, passengers = passageiros
        }, ct);
        if (resposta.Dados == null) return new RespostaDeVoz(AvisoDeErro(resposta.Erro), "nenhuma", contexto, Ok: false);

        var opcoes = resposta.Dados.Options.OrderBy(o => o.DepartureTime).ToList();
        if (opcoes.Count == 0) return new RespostaDeVoz("Não encontrei opções para esse dia.", "nenhuma", contexto, Ok: false);

        var escolhida = listar ? null : AcharOpcao(opcoes, fala);
        if (escolhida == null && !listar)
            return null!;

        if (listar)
        {
            var lista = string.Join("; ", opcoes.Take(6).Select(o => $"{o.DepartureTime} {o.Company} {o.ServiceClass} {o.PriceLabel}"));
            return new RespostaDeVoz($"Essas são as opções: {lista}. Qual você quer?", "resultados", contexto);
        }

        var detalhes = await ChamarAsync<TripDetailsDto>(userId, "get_trip_details", new { trip_id = escolhida!.TripId }, ct);
        var nova = contexto with { ViagemId = escolhida.TripId, Etapa = "assentos" };
        if (detalhes.Dados == null)
            return new RespostaDeVoz($"Escolhi a viagem das {escolhida.DepartureTime}. Quer escolher o assento?", "assentos", nova, escolhida.TripId);

        var livres = detalhes.Dados.Seats.Where(s => s.IsAvailable).Select(s => s.Number).ToList();
        var amostra = string.Join(", ", livres.Take(5));
        return new RespostaDeVoz(
            $"Viagem das {escolhida.DepartureTime}, {escolhida.Company}, classe {escolhida.ServiceClass}, {escolhida.PriceLabel}. " +
            $"Tem {livres.Count} assentos livres, por exemplo {amostra}. Qual assento você quer?",
            "assentos", nova, escolhida.TripId);
    }

    private async Task<RespostaDeVoz> MostrarAssentosAsync(string userId, ContextoDeVoz contexto, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(contexto.ViagemId))
            return new RespostaDeVoz("Primeiro me diga o trajeto e escolha uma viagem, que eu mostro os assentos livres.", "nenhuma", contexto, Ok: false);

        var detalhes = await ChamarAsync<TripDetailsDto>(userId, "get_trip_details", new { trip_id = contexto.ViagemId }, ct);
        if (detalhes.Dados == null) return new RespostaDeVoz(AvisoDeErro(detalhes.Erro), "nenhuma", contexto, Ok: false);

        var livres = detalhes.Dados.Seats.Where(s => s.IsAvailable).Select(s => s.Number).ToList();
        var ocupados = detalhes.Dados.Seats.Where(s => !s.IsAvailable).Select(s => s.Number).ToList();
        return new RespostaDeVoz(
            $"Tem {livres.Count} assentos livres nesta viagem, entre eles {string.Join(", ", livres.Take(8))}. " +
            $"Ocupados são {ocupados.Count}. Qual assento você quer?",
            "assentos", contexto, contexto.ViagemId);
    }

    private async Task<RespostaDeVoz> EscolherAssentosAsync(string userId, ContextoDeVoz contexto, List<int> numeros, CancellationToken ct)
    {
        var viagemId = contexto.ViagemId!;
        var detalhes = await ChamarAsync<TripDetailsDto>(userId, "get_trip_details", new { trip_id = viagemId }, ct);
        if (detalhes.Dados == null) return new RespostaDeVoz(AvisoDeErro(detalhes.Erro), "nenhuma", contexto, Ok: false);

        var aceitos = new List<int>();
        var recusados = new List<int>();
        foreach (var numero in numeros)
        {
            var verificar = await ChamarAsync<SeatOptionDto>(userId, "select_seat", new { trip_id = viagemId, seat_number = numero }, ct);
            if (verificar.Dados != null) aceitos.Add(numero); else recusados.Add(numero);
        }

        var livres = detalhes.Dados.Seats.Where(s => s.IsAvailable).Select(s => s.Number).ToList();
        var nova = contexto with { Assentos = aceitos.Count > 0 ? aceitos : contexto.Assentos, Etapa = "assentos" };

        if (aceitos.Count == 0)
        {
            var sugestao = livres.Where(n => recusados.Count > 0 && Math.Abs(n - recusados[0]) <= 2).Take(4).ToList();
            if (sugestao.Count == 0) sugestao = livres.Take(4).ToList();
            return new RespostaDeVoz(
                $"O assento {string.Join(" e ", recusados)} já está ocupado. Perto dali estão livres {string.Join(", ", sugestao)}. Qual você prefere?",
                "assentos", nova, viagemId, Assentos: nova.Assentos, Ok: false);
        }

        var preco = detalhes.Dados.PriceBrl * aceitos.Count;
        return new RespostaDeVoz(
            $"Assento {string.Join(", ", aceitos)} guardado para você. Total {preco.ToString("C", PtBr)}. Quer que eu prepare a compra?",
            "assentos", nova, viagemId, Assentos: nova.Assentos);
    }

    private async Task<RespostaDeVoz> PrepararCompraAsync(string userId, ContextoDeVoz contexto, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(contexto.ViagemId))
            return new RespostaDeVoz("Ainda não escolhemos a viagem. Diga o trajeto e a data, que eu busco as opções.", "nenhuma", contexto, Ok: false);

        var detalhes = await ChamarAsync<TripDetailsDto>(userId, "get_trip_details", new { trip_id = contexto.ViagemId }, ct);
        if (detalhes.Dados == null) return new RespostaDeVoz(AvisoDeErro(detalhes.Erro), "nenhuma", contexto, Ok: false);

        var assentos = contexto.Assentos.ToList();
        if (assentos.Count < Math.Max(1, contexto.Passageiros))
        {
            var livres = detalhes.Dados.Seats.Where(s => s.IsAvailable).Select(s => s.Number).ToList();
            foreach (var numero in livres)
            {
                if (assentos.Count >= Math.Max(1, contexto.Passageiros)) break;
                assentos.Add(numero);
            }
        }

        var rascunho = await ChamarAsync<BookingSummaryDto>(userId, "create_booking_draft", new
        {
            trip_id = contexto.ViagemId,
            seats = assentos,
            passenger_name = "Viajante",
            idempotency_key = $"voz-{contexto.ViagemId}-{string.Join("-", assentos)}"
        }, ct);
        if (rascunho.Dados == null) return new RespostaDeVoz(AvisoDeErro(rascunho.Erro), "nenhuma", contexto, Ok: false);

        var nova = contexto with { ReservaId = rascunho.Dados.BookingId, Assentos = assentos, Etapa = "confirmacao" };
        var de = Texto(rascunho.Dados.Origin, detalhes.Dados.Origin);
        var para = Texto(rascunho.Dados.Destination, detalhes.Dados.Destination);
        var quando = Texto(rascunho.Dados.DepartureLabel, detalhes.Dados.DepartureLabel);
        var empresa = Texto(rascunho.Dados.Company, detalhes.Dados.Company);
        var valor = Texto(rascunho.Dados.PriceLabel, detalhes.Dados.PriceLabel);
        return new RespostaDeVoz(
            $"Resumo: {de} para {para}, {quando}, com a {empresa}, assento {string.Join(", ", assentos)}, total {valor}. " +
            "Para concluir, diga: sim, confirmo.",
            "nenhuma", nova, contexto.ViagemId, rascunho.Dados.BookingId, assentos);
    }

    private async Task<RespostaDeVoz> ConfirmarCompraAsync(string userId, ContextoDeVoz contexto, CancellationToken ct)
    {
        var compra = await ChamarAsync<BookingSummaryDto>(userId, "confirm_purchase", new
        {
            booking_id = contexto.ReservaId,
            confirmation = "sim, confirmo"
        }, ct);
        if (compra.Dados == null) return new RespostaDeVoz(AvisoDeErro(compra.Erro), "nenhuma", contexto, Ok: false);

        var bilhete = await ChamarAsync<TicketDto>(userId, "get_ticket", new { booking_id = contexto.ReservaId }, ct);
        var embarque = await ChamarAsync<BoardingInfoDto>(userId, "get_boarding_info", new { trip_id = compra.Dados.TripId }, ct);

        var fala = new StringBuilder("Compra confirmada. ");
        if (bilhete.Dados != null) fala.Append($"Seu código é {Soletrar(bilhete.Dados.Code)}. ");
        if (embarque.Dados != null) fala.Append($"O embarque é na {embarque.Dados.Platform}, {embarque.Dados.Gate}, começando às {embarque.Dados.BoardingStartsAt}. ");
        fala.Append("Leve um documento com foto.");

        var nova = contexto with { Etapa = "comprado", ViagemId = compra.Dados.TripId };
        return new RespostaDeVoz(fala.ToString(), "bilhete", nova, compra.Dados.TripId, contexto.ReservaId);
    }

    private async Task<RespostaDeVoz> IniciarCancelamentoAsync(string userId, ContextoDeVoz contexto, CancellationToken ct)
    {
        var reservaId = contexto.ReservaId;
        if (string.IsNullOrWhiteSpace(reservaId))
        {
            var minhas = await ChamarAsync<List<BookingSummaryDto>>(userId, "list_my_trips", new { }, ct);
            reservaId = minhas.Dados?.FirstOrDefault(b => b.StatusLabel.Contains("confirmada", StringComparison.OrdinalIgnoreCase))?.BookingId;
        }
        if (string.IsNullOrWhiteSpace(reservaId))
            return new RespostaDeVoz("Não encontrei nenhuma viagem confirmada para cancelar.", "nenhuma", contexto, Ok: false);

        var anterior = contexto with { ReservaId = reservaId, Etapa = "cancelamento" };
        var teste = await ChamarAsync<BookingSummaryDto>(userId, "cancel_booking", new { booking_id = reservaId, confirmation = "sim" }, ct);
        var aviso = teste.Erro ?? "Para cancelar eu preciso de uma confirmação explícita.";
        return new RespostaDeVoz($"Certo. {aviso}", "nenhuma", anterior, ReservaId: reservaId, Ok: false);
    }

    private async Task<RespostaDeVoz> CancelarConfirmadoAsync(string userId, ContextoDeVoz contexto, CancellationToken ct)
    {
        var cancelamento = await ChamarAsync<BookingSummaryDto>(userId, "cancel_booking", new
        {
            booking_id = contexto.ReservaId,
            confirmation = "sim, confirmo"
        }, ct);
        if (cancelamento.Dados == null) return new RespostaDeVoz(AvisoDeErro(cancelamento.Erro), "nenhuma", contexto, Ok: false);

        var nova = contexto with { Etapa = "cancelado", ViagemId = null, Assentos = Array.Empty<int>() };
        return new RespostaDeVoz(
            $"Cancelamento feito. {cancelamento.Dados.StatusLabel}. {cancelamento.Dados.NextStep}",
            "viagens", nova, ReservaId: contexto.ReservaId);
    }

    private async Task<RespostaDeVoz> MinhasViagensAsync(string userId, ContextoDeVoz contexto, CancellationToken ct)
    {
        var minhas = await ChamarAsync<List<BookingSummaryDto>>(userId, "list_my_trips", new { }, ct);
        if (minhas.Dados == null) return new RespostaDeVoz(AvisoDeErro(minhas.Erro), "nenhuma", contexto, Ok: false);
        if (minhas.Dados.Count == 0)
            return new RespostaDeVoz("Você ainda não tem viagens compradas. Quer que eu busque uma?", "viagens", contexto);

        var proxima = minhas.Dados.OrderBy(b => b.DepartureLabel).First();
        var nova = contexto with { ReservaId = proxima.BookingId, ViagemId = proxima.TripId };
        return new RespostaDeVoz(
            $"Você tem {minhas.Dados.Count} viagem{(minhas.Dados.Count > 1 ? "s" : "")}. " +
            $"A primeira é {proxima.Origin} para {proxima.Destination}, {proxima.DepartureLabel}, com a {proxima.Company}, {proxima.StatusLabel}. " +
            "Quer o bilhete ou o embarque?",
            "viagens", nova, proxima.TripId, proxima.BookingId);
    }

    private async Task<RespostaDeVoz> BilheteAsync(string userId, ContextoDeVoz contexto, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(contexto.ReservaId))
        {
            var minhas = await ChamarAsync<List<BookingSummaryDto>>(userId, "list_my_trips", new { }, ct);
            contexto = contexto with { ReservaId = minhas.Dados?.FirstOrDefault()?.BookingId };
        }
        if (string.IsNullOrWhiteSpace(contexto.ReservaId))
            return new RespostaDeVoz("Você ainda não tem bilhete. Quer que eu busque uma viagem?", "nenhuma", contexto, Ok: false);

        var bilhete = await ChamarAsync<TicketDto>(userId, "get_ticket", new { booking_id = contexto.ReservaId }, ct);
        if (bilhete.Dados == null) return new RespostaDeVoz(AvisoDeErro(bilhete.Erro), "nenhuma", contexto, Ok: false);

        return new RespostaDeVoz(
            $"Seu bilhete é {bilhete.Dados.TripLabel}, assento {string.Join(", ", bilhete.Dados.Seats)}. O código é {Soletrar(bilhete.Dados.Code)}. {bilhete.Dados.BoardingHint}",
            "bilhete", contexto, contexto.ViagemId, contexto.ReservaId);
    }

    private async Task<RespostaDeVoz> EmbarqueAsync(string userId, ContextoDeVoz contexto, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(contexto.ViagemId))
        {
            var minhas = await ChamarAsync<List<BookingSummaryDto>>(userId, "list_my_trips", new { }, ct);
            var primeira = minhas.Dados?.FirstOrDefault();
            if (primeira != null) contexto = contexto with { ViagemId = primeira.TripId, ReservaId = primeira.BookingId };
        }
        if (string.IsNullOrWhiteSpace(contexto.ViagemId))
            return new RespostaDeVoz("Ainda não tenho uma viagem sua para informar o embarque.", "nenhuma", contexto, Ok: false);

        var embarque = await ChamarAsync<BoardingInfoDto>(userId, "get_boarding_info", new { trip_id = contexto.ViagemId }, ct);
        if (embarque.Dados == null) return new RespostaDeVoz(AvisoDeErro(embarque.Erro), "nenhuma", contexto, Ok: false);

        return new RespostaDeVoz(
            $"{embarque.Dados.Status}. {embarque.Dados.Platform}, {embarque.Dados.Gate}, a partir das {embarque.Dados.BoardingStartsAt}.",
            "bilhete", contexto, contexto.ViagemId, contexto.ReservaId);
    }

    // ------------------------------------------------------------------ ferramentas

    private static readonly JsonSerializerOptions OpcoesJson = new()
    {
        PropertyNameCaseInsensitive = true,
        NumberHandling = System.Text.Json.Serialization.JsonNumberHandling.AllowReadingFromString
    };

    /// <summary>
    /// Executa a ferramenta no servidor e devolve o resultado tipado. A conversao passa por JSON de
    /// proposito: aceita lista, colecao somente-leitura e objeto anonimo sem depender do tipo concreto.
    /// </summary>
    private async Task<(T? Dados, string? Erro)> ChamarAsync<T>(string userId, string ferramenta, object argumentos, CancellationToken ct) where T : class
    {
        var resultado = await _voz.ExecuteAsync(userId, new ToolCallRequest(ferramenta, JsonSerializer.Serialize(argumentos)), ct);
        if (!resultado.Ok) return (null, resultado.ErrorMessage);
        if (resultado.Data is null) return (null, "A ferramenta não devolveu dados.");
        try
        {
            var json = JsonSerializer.Serialize(resultado.Data);
            return (JsonSerializer.Deserialize<T>(json, OpcoesJson), null);
        }
        catch (JsonException)
        {
            return (null, "Não consegui ler a resposta da ferramenta.");
        }
    }

    /// <summary>Primeiro texto nao vazio (o rascunho da reserva nem sempre traz tudo preenchido).</summary>
    private static string Texto(string? preferido, string? alternativa)
        => !string.IsNullOrWhiteSpace(preferido) ? preferido! : (alternativa ?? string.Empty);

    private static string AvisoDeErro(string? erro)
        => string.IsNullOrWhiteSpace(erro) ? "Não consegui concluir essa ação agora." : erro!;

    // ------------------------------------------------------------------ leitura do texto

    public static string Normalizar(string texto)
    {
        var semAcento = new string(texto.ToLowerInvariant().Normalize(NormalizationForm.FormD)
            .Where(c => CharUnicodeInfo.GetUnicodeCategory(c) != UnicodeCategory.NonSpacingMark).ToArray());
        var limpo = new StringBuilder();
        foreach (var c in semAcento)
            limpo.Append(char.IsLetterOrDigit(c) ? c : ' ');
        return string.Join(' ', limpo.ToString().Split(' ', StringSplitOptions.RemoveEmptyEntries));
    }

    private static bool Contem(string texto, params string[] termos) => termos.Any(t => texto.Contains(t, StringComparison.Ordinal));

    private static bool EhConfirmacao(string fala)
    {
        if (Contem(fala, "nao confirmo", "nao, confirmo", "ainda nao")) return false;
        return fala == "sim confirmo" || fala == "confirmo" || fala == "pode confirmar"
            || Contem(fala, "sim confirmo", "pode confirmar");
    }

    private static bool EscolhaDeViagem(string fala)
    {
        if (Contem(fala, "primeira", "primeiro", "mais barata", "mais barato", "mais confortavel", "melhor",
                   "leito", "cama", "executivo", "semi leito", "convencional", "quero a das", "pega a das", "a das")) return true;
        return RegexHorario().IsMatch(fala);
    }

    private static System.Text.RegularExpressions.Regex RegexHorario()
        => new(@"\b([0-2]?\d)\s*(?::|h|hora)?\s*([0-5]\d)?\b");

    /// <summary>Hora falada, mesmo sem dois pontos: "06 30", "6h30", "as 6", "18 45".</summary>
    internal static (int Hora, int Minuto)? AcharHora(string fala)
    {
        var comMinuto = Regex.Match(fala, @"\b([01]?\d|2[0-3])\s*(?::|h|hora)?\s*([0-5]\d)\b");
        if (comMinuto.Success)
            return (int.Parse(comMinuto.Groups[1].Value), int.Parse(comMinuto.Groups[2].Value));
        var soHora = Regex.Match(fala, @"\b(?:as|a|das)\s+([01]?\d|2[0-3])\b");
        if (soHora.Success)
            return (int.Parse(soHora.Groups[1].Value), 0);
        return null;
    }

    private static List<int> ExtrairNumerosDeAssento(string fala)
    {
        var numeros = new List<int>();
        var casar = Regex.Matches(fala, @"(?:assento|assentos|poltrona|cadeira)\s+(\d{1,2})(?:\s*(?:e|,|e o)\s*(\d{1,2}))*");
        foreach (System.Text.RegularExpressions.Match m in casar)
            foreach (System.Text.RegularExpressions.Group g in m.Groups.Cast<System.Text.RegularExpressions.Group>().Skip(1))
                if (g.Success && int.TryParse(g.Value, out var n) && n is > 0 and <= 44) numeros.Add(n);
        return numeros.Distinct().ToList();
    }

    private static int? AcharPassageiros(string fala)
    {
        var m = Regex.Match(fala, @"(\d{1,2}|" + string.Join("|", NumerosPorExtenso.Keys) + @")\s*(?:pessoas|passageiros|passagens|assentos|bilhetes)");
        if (!m.Success) return null;
        var valor = m.Groups[1].Value;
        if (int.TryParse(valor, out var n)) return Math.Clamp(n, 1, 10);
        return NumerosPorExtenso.TryGetValue(valor, out var porExtenso) ? porExtenso : null;
    }

    private static DateTime? AcharData(string fala)
    {
        if (Contem(fala, "depois de amanha")) return DateTime.Today.AddDays(2);
        if (Contem(fala, "amanha")) return DateTime.Today.AddDays(1);
        if (Contem(fala, "hoje", "hoje mesmo", "daqui a pouco")) return DateTime.Today;

        var completa = Regex.Match(fala, @"(\d{1,2})\s*(?:/|de|\s)\s*(\d{1,2})(?:\s*(?:/|de|\s)\s*(\d{4}))?");
        if (completa.Success && int.TryParse(completa.Groups[1].Value, out var dia) && int.TryParse(completa.Groups[2].Value, out var mes))
        {
            var ano = completa.Groups[3].Success ? int.Parse(completa.Groups[3].Value) : DateTime.Today.Year;
            if (dia is >= 1 and <= 31 && mes is >= 1 and <= 12)
            {
                var candidata = new DateTime(ano, mes, Math.Min(dia, DateTime.DaysInMonth(ano, mes)));
                if (candidata.Date < DateTime.Today) candidata = candidata.AddYears(1);
                return candidata.Date;
            }
        }
        var soDia = Regex.Match(fala, @"\bdia\s+(\d{1,2})\b");
        if (soDia.Success && int.TryParse(soDia.Groups[1].Value, out var d))
        {
            var candidata = new DateTime(DateTime.Today.Year, DateTime.Today.Month, Math.Min(d, DateTime.DaysInMonth(DateTime.Today.Year, DateTime.Today.Month)));
            if (candidata.Date < DateTime.Today) candidata = candidata.AddMonths(1);
            return candidata.Date;
        }
        return null;
    }

    /// <summary>Cidades citadas no texto, na ordem em que aparecem (aceita apelido e nome parcial).</summary>
    private static List<((string Id, string Name, string State) Cidade, int Posicao)> AcharCidadesNoTexto(
        string fala, List<(string Id, string Name, string State)> cidades)
    {
        var achados = new List<((string Id, string Name, string State) Cidade, int Posicao)>();

        foreach (var cidade in cidades)
        {
            var nome = Normalizar(cidade.Name);
            var posicao = fala.IndexOf(nome, StringComparison.Ordinal);
            if (posicao < 0) posicao = PosicaoDaPalavra(fala, nome);
            if (posicao >= 0) achados.Add((cidade, posicao));
        }

        // Apelidos falados ("rio", "sp", "bh", "floripa").
        foreach (var (apelido, nomeCompleto) in Apelidos)
        {
            var posicao = PosicaoDaPalavra(fala, apelido);
            if (posicao < 0) continue;
            var cidade = cidades.FirstOrDefault(c => c.Name == nomeCompleto);
            if (cidade != default) achados.Add((cidade, posicao));
        }

        return achados
            .GroupBy(a => a.Cidade.Id)
            .Select(g => g.OrderBy(x => x.Posicao).First())
            .OrderBy(a => a.Posicao)
            .ThenByDescending(a => Popularidade(a.Cidade.Name))
            .ToList();
    }

    /// <summary>Posicao do nome dentro do texto considerando palavras inteiras (evita "rio" casar com "Rondonopolis").</summary>
    private static int PosicaoDaPalavra(string fala, string termo)
    {
        if (termo.Length == 0) return -1;
        var palavras = fala.Split(' ', StringSplitOptions.RemoveEmptyEntries);
        var inicio = 0;
        foreach (var palavra in palavras)
        {
            if (palavra == termo) return inicio;
            inicio += palavra.Length + 1;
        }
        // nome parcial: "rio" casa com "rio de janeiro"
        if (termo.Length >= 3)
        {
            var indice = fala.IndexOf(termo + " ", StringComparison.Ordinal);
            if (indice < 0 &&
                fala.StartsWith(termo + " ", StringComparison.Ordinal)) indice = 0;
            if (indice < 0 && fala.EndsWith(" " + termo, StringComparison.Ordinal)) indice = fala.Length - termo.Length;
            if (indice >= 0) return indice;
            // qualquer palavra que COMECE com o termo falado ("floripa" -> Florianopolis)
            foreach (var palavra in palavras)
                if (palavra.StartsWith(termo, StringComparison.Ordinal)) return fala.IndexOf(palavra, StringComparison.Ordinal);
        }
        return -1;
    }

    /// <summary>Entre cidades ambiguas, prefere a mais conhecida (ex.: "rio" = Rio de Janeiro).</summary>
    private static int Popularidade(string nome) => nome switch
    {
        "São Paulo" => 100,
        "Rio de Janeiro" => 95,
        "Belo Horizonte" => 90,
        "Brasília" => 85,
        "Salvador" => 80,
        "Curitiba" => 78,
        "Recife" => 76,
        "Fortaleza" => 74,
        "Porto Alegre" => 72,
        "Florianópolis" => 70,
        "Campinas" => 68,
        "Goiânia" => 60,
        "Vitória" => 58,
        "Manaus" => 56,
        "Belém" => 54,
        "São Luís" => 52,
        "Natal" => 50,
        "Maceió" => 48,
        "João Pessoa" => 46,
        "Aracaju" => 44,
        "Teresina" => 42,
        "Cuiabá" => 40,
        "Campo Grande" => 38,
        _ => 20
    };

    private static readonly Dictionary<string, string> Apelidos = new()
    {
        ["rio"] = "Rio de Janeiro",
        ["sp"] = "São Paulo",
        ["bh"] = "Belo Horizonte",
        ["floripa"] = "Florianópolis",
        ["brasilia"] = "Brasília",
        ["poa"] = "Porto Alegre",
        ["sao paulo capital"] = "São Paulo"
    };

    private static ((string Id, string Name, string State)? Origem, (string Id, string Name, string State)? Destino)
        AcharTrajeto(string fala, List<(string Id, string Name, string State)> cidades, ContextoDeVoz contexto)
    {
        var achadas = AcharCidadesNoTexto(fala, cidades);

        // Os marcadores da fala mandam mais que a ordem das palavras: "saindo de X" é a origem e
        // "para Y" é o destino — vale mesmo em "quero ir pro Rio saindo de São Paulo".
        (string Id, string Name, string State)? origemMarcada = null;
        (string Id, string Name, string State)? destinoMarcada = null;
        foreach (var (cidade, posicao) in achadas)
        {
            var antes = fala.Substring(Math.Max(0, posicao - 24), Math.Min(24, posicao)).TrimEnd();
            if (origemMarcada == null && Regex.IsMatch(antes, @"(saindo de|partindo de|sair de|de)(\s+(o|a|os|as))?$"))
                origemMarcada = cidade;
            if (destinoMarcada == null && Regex.IsMatch(antes, @"(para|ate|pra|pro)(\s+(o|a|os|as))?$"))
                destinoMarcada = cidade;
        }
        if (origemMarcada != null && destinoMarcada != null && origemMarcada.Value.Id != destinoMarcada.Value.Id)
            return (origemMarcada, destinoMarcada);

        if (achadas.Count >= 2) return (achadas[0].Cidade, achadas[1].Cidade);

        if (achadas.Count == 1)
        {
            var unica = achadas[0].Cidade;
            var origemAnterior = cidades.FirstOrDefault(c => c.Id == contexto.OrigemId);
            var destinoAnterior = cidades.FirstOrDefault(c => c.Id == contexto.DestinoId);

            // "para o Rio" dito depois de já termos a origem: é o destino.
            if (origemAnterior != default && origemAnterior.Id != unica.Id && Contem(fala, "para", "ate", "pra", "pro", "destino"))
                return (origemAnterior, unica);
            // "saindo de Campinas": a cidade citada é a origem.
            if (Contem(fala, "saindo de", "partindo de", "sair de", "de ")) return (unica, destinoAnterior == default ? null : destinoAnterior);
            if (origemAnterior != default && origemAnterior.Id != unica.Id) return (origemAnterior, unica);
        }
        return (null, null);
    }

    private static TripOptionDto? AcharOpcao(List<TripOptionDto> opcoes, string fala)
    {
        if (Contem(fala, "mais barata", "mais barato")) return opcoes.OrderBy(o => o.PriceBrl).First();
        if (Contem(fala, "mais confortavel", "melhor")) return opcoes.OrderByDescending(o => PrecoDaClasse(o.ServiceClass)).ThenByDescending(o => o.PriceBrl).First();
        if (Contem(fala, "primeira", "primeiro")) return opcoes.First();
        if (Contem(fala, "ultima", "ultimo")) return opcoes.Last();

        var hora = AcharHora(fala);
        if (hora != null)
        {
            var (h, min) = hora.Value;
            var alvo = $"{h:00}:{min:00}";
            var achada = opcoes.FirstOrDefault(o => o.DepartureTime == alvo)
                ?? opcoes.FirstOrDefault(o => o.DepartureTime.StartsWith($"{h:00}:"));
            if (achada != null) return achada;
        }

        foreach (var classe in new[] { "Cama", "Leito", "Semi-leito", "Executivo", "Convencional" })
            if (fala.Contains(Normalizar(classe), StringComparison.Ordinal))
                return opcoes.FirstOrDefault(o => Normalizar(o.ServiceClass) == Normalizar(classe));

        return null;
    }

    private static int PrecoDaClasse(string classe) => classe switch
    {
        "Cama" => 5,
        "Leito" => 4,
        "Semi-leito" => 3,
        "Executivo" => 2,
        _ => 1
    };

    private static string rotulo((string Id, string Name, string State) cidade) => $"{cidade.Name}/{cidade.State}";

    private static string DiaFalado(DateTime data)
        => data.Date == DateTime.Today ? "hoje"
        : data.Date == DateTime.Today.AddDays(1) ? "amanhã"
        : data.Date == DateTime.Today.AddDays(2) ? "depois de amanhã"
        : $"dia {data:dd/MM}";

    /// <summary>Soletra o codigo para a voz: "CB104C9546D5" vira "C B 1 0 4 ...".</summary>
    private static string Soletrar(string codigo) => string.Join(" ", codigo.ToCharArray());
}
