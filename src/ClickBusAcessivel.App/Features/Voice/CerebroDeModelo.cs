using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using ClickBusAcessivel.Domain.Ports;

namespace ClickBusAcessivel.App.Features.Voice;

/// <summary>
/// Cerebro baseado em modelo, falando a API compativel com a OpenAI (chat/completions + tools).
/// Serve para Groq (gratuito e muito rapido), OpenRouter (modelos ":free") e Ollama local -
/// basta apontar URL, chave e modelo. O modelo NAO executa regra de negocio: ele escolhe a
/// ferramenta, e quem valida e executa e o servidor (VoiceService), igual ao caminho por regras.
/// </summary>
public class CerebroDeModelo : ICerebroDeVoz
{
    private readonly VoiceService _voz;
    private readonly IHttpClientFactory _factory;
    private readonly string _url;
    private readonly string _apiKey;
    private readonly string _modelo;
    private readonly ILogger<CerebroDeModelo> _log;

    public CerebroDeModelo(VoiceService voz, IHttpClientFactory factory, string url, string apiKey, string modelo, ILogger<CerebroDeModelo> log)
    {
        _voz = voz;
        _factory = factory;
        _url = url.TrimEnd('/');
        _apiKey = apiKey;
        _modelo = modelo;
        _log = log;
    }

    public string Nome => "modelo";

    private const string PromptSistema = """
        Voce e a assistente de voz do ClickBus Acessivel, que vende passagens rodoviarias.
        Fale portugues do Brasil, frases curtas (no maximo duas), tom calmo, uma pergunta por vez.
        Use SEMPRE as ferramentas para qualquer acao real: nunca invente horario, preco, assento,
        plataforma ou sucesso de compra. Antes de comprar, remarcar ou cancelar, leia o resumo
        (trajeto, data, horario, assentos, valor) e peca confirmacao explicita: "Diga: sim, confirmo".
        "ok", "beleza" ou "sim" solto NAO confirmam. Se faltar a data, assuma hoje. Se faltar a cidade,
        pergunte. Responda sempre em uma ou duas frases, dizendo os numeros que a ferramenta devolveu.

        Contexto da conversa (pode estar vazio):
        {0}
        """;

    public async Task<RespostaDeVoz> InterpretarAsync(string userId, string texto, ContextoDeVoz contexto, CancellationToken ct = default)
    {
        var mensagens = new JsonArray
        {
            new JsonObject { ["role"] = "system", ["content"] = string.Format(PromptSistema, Descrever(contexto)) },
            new JsonObject { ["role"] = "user", ["content"] = texto }
        };

        var ferramentas = new JsonArray();
        foreach (var t in VoiceToolCatalog.All())
        {
            ferramentas.Add(new JsonObject
            {
                ["type"] = "function",
                ["function"] = new JsonObject
                {
                    ["name"] = t.Name,
                    ["description"] = t.Description,
                    ["parameters"] = JsonNode.Parse(t.ParametersJson)
                }
            });
        }

        var atual = contexto;
        var acao = "nenhuma";
        for (var passo = 0; passo < 4; passo++)
        {
            var (conteudo, chamadas) = await ConversarAsync(mensagens, ferramentas, ct);
            if (chamadas.Count == 0)
                return new RespostaDeVoz(Corrigir(conteudo, atual), acao, atual, atual.ViagemId, atual.ReservaId, atual.Assentos);

            mensagens.Add(new JsonObject
            {
                ["role"] = "assistant",
                ["content"] = conteudo,
                ["tool_calls"] = new JsonArray(chamadas.Select(c => (JsonNode)new JsonObject
                {
                    ["id"] = c.Id,
                    ["type"] = "function",
                    ["function"] = new JsonObject { ["name"] = c.Nome, ["arguments"] = c.Argumentos }
                }).ToArray())
            });

            foreach (var chamada in chamadas)
            {
                var resultado = await _voz.ExecuteAsync(userId, new ToolCallRequest(chamada.Nome, chamada.Argumentos), ct);
                (acao, atual) = AtualizarEstado(acao, atual, chamada, resultado);
                var saida = resultado.Ok
                    ? JsonSerializer.SerializeToNode(resultado.Data)
                    : new JsonObject { ["erro"] = resultado.ErrorMessage ?? "nao foi possivel concluir" };
                mensagens.Add(new JsonObject
                {
                    ["role"] = "tool",
                    ["tool_call_id"] = chamada.Id,
                    ["name"] = chamada.Nome,
                    ["content"] = saida?.ToJsonString() ?? "{}"
                });
            }
        }

        return new RespostaDeVoz("Não consegui concluir agora. Pode repetir, por favor?", acao, atual, Ok: false);
    }

    private static string Descrever(ContextoDeVoz contexto)
    {
        var partes = new List<string>();
        if (contexto.OrigemId != null) partes.Add($"origem={contexto.OrigemId}");
        if (contexto.DestinoId != null) partes.Add($"destino={contexto.DestinoId}");
        if (contexto.Data != null) partes.Add($"data={contexto.Data}");
        partes.Add($"passageiros={contexto.Passageiros}");
        if (contexto.ViagemId != null) partes.Add($"viagem={contexto.ViagemId}");
        if (contexto.ReservaId != null) partes.Add($"reserva={contexto.ReservaId}");
        if (contexto.Assentos.Count > 0) partes.Add($"assentos={string.Join("-", contexto.Assentos)}");
        if (contexto.Etapa != null) partes.Add($"etapa={contexto.Etapa}");
        return string.Join(", ", partes);
    }

    /// <summary>O modelo as vezes diz "R$ 183,99" no texto puro; nada a corrigir por padrao.</summary>
    private static string Corrigir(string conteudo, ContextoDeVoz contexto)
        => string.IsNullOrWhiteSpace(conteudo) ? "Certo. E agora, o que voce quer fazer?" : conteudo.Trim();

    /// <summary>Traduz a ferramenta usada para o que a tela precisa abrir e para o contexto atualizado.</summary>
    private static (string Acao, ContextoDeVoz Contexto) AtualizarEstado(string acao, ContextoDeVoz contexto, ChamadaFerramenta chamada, ToolCallResult resultado)
    {
        if (!resultado.Ok) return (acao, contexto);
        try
        {
            using var args = JsonDocument.Parse(string.IsNullOrWhiteSpace(chamada.Argumentos) ? "{}" : chamada.Argumentos);
            var raiz = args.RootElement;
            switch (chamada.Nome)
            {
                case "search_trips":
                    return ("resultados", contexto with
                    {
                        OrigemId = raiz.TryGetProperty("origin", out var o) ? o.GetString() ?? contexto.OrigemId : contexto.OrigemId,
                        DestinoId = raiz.TryGetProperty("destination", out var d) ? d.GetString() ?? contexto.DestinoId : contexto.DestinoId,
                        Data = raiz.TryGetProperty("date", out var dt) ? dt.GetString() ?? contexto.Data : contexto.Data,
                        Passageiros = raiz.TryGetProperty("passengers", out var p) && p.TryGetInt32(out var n) ? n : contexto.Passageiros,
                        ViagemId = null,
                        Etapa = "busca"
                    });
                case "get_trip_details":
                case "select_seat":
                    return ("assentos", contexto with
                    {
                        ViagemId = raiz.TryGetProperty("trip_id", out var tv) ? tv.GetString() ?? contexto.ViagemId : contexto.ViagemId,
                        Assentos = chamada.Nome == "select_seat" && raiz.TryGetProperty("seat_number", out var sn) && sn.TryGetInt32(out var numero)
                            ? contexto.Assentos.Concat(new[] { numero }).Distinct().ToList()
                            : contexto.Assentos,
                        Etapa = "assentos"
                    });
                case "create_booking_draft":
                {
                    var reserva = (resultado.Data as object) is null ? null : JsonSerializer.SerializeToNode(resultado.Data);
                    var id = reserva?["BookingId"]?.ToString() ?? reserva?["bookingId"]?.ToString();
                    var assentos = contexto.Assentos;
                    if (raiz.TryGetProperty("seats", out var st) && st.ValueKind == JsonValueKind.Array)
                        assentos = st.EnumerateArray().Where(x => x.TryGetInt32(out _)).Select(x => x.GetInt32()).ToList();
                    return ("nenhuma", contexto with { ReservaId = id ?? contexto.ReservaId, Assentos = assentos, Etapa = "confirmacao" });
                }
                case "confirm_purchase":
                    return ("bilhete", contexto with { Etapa = "comprado" });
                case "list_my_trips":
                    return ("viagens", contexto);
                case "get_ticket":
                case "get_boarding_info":
                    return ("bilhete", contexto);
                case "cancel_booking":
                    return ("viagens", contexto with { Etapa = "cancelado", ViagemId = null, Assentos = Array.Empty<int>() });
                default:
                    return (acao, contexto);
            }
        }
        catch (JsonException)
        {
            return (acao, contexto);
        }
    }

    // ------------------------------------------------------------------ HTTP

    private sealed record ChamadaFerramenta(string Id, string Nome, string Argumentos);

    private async Task<(string Conteudo, List<ChamadaFerramenta> Chamadas)> ConversarAsync(JsonArray mensagens, JsonArray ferramentas, CancellationToken ct)
    {
        var corpo = new JsonObject
        {
            ["model"] = _modelo,
            ["messages"] = mensagens.DeepClone(),
            ["tools"] = ferramentas.DeepClone(),
            ["tool_choice"] = "auto",
            ["temperature"] = 0.2,
            ["max_tokens"] = 400
        };

        using var http = _factory.CreateClient();
        http.Timeout = TimeSpan.FromSeconds(30);
        using var pedido = new HttpRequestMessage(HttpMethod.Post, $"{_url}/chat/completions");
        pedido.Headers.Authorization = new AuthenticationHeaderValue("Bearer", _apiKey);
        pedido.Content = new StringContent(corpo.ToJsonString(), Encoding.UTF8, "application/json");

        using var resposta = await http.SendAsync(pedido, ct);
        var texto = await resposta.Content.ReadAsStringAsync(ct);
        if (!resposta.IsSuccessStatusCode)
        {
            _log.LogWarning("Cerebro de voz falhou: status {Status}", (int)resposta.StatusCode);
            throw new InvalidOperationException("cerebro_indisponivel");
        }

        var raiz = JsonNode.Parse(texto) ?? new JsonObject();
        var mensagem = raiz["choices"]?[0]?["message"] ?? new JsonObject();
        var conteudo = mensagem["content"]?.ToString() ?? string.Empty;
        var chamadas = new List<ChamadaFerramenta>();
        if (mensagem["tool_calls"] is JsonArray lista)
        {
            foreach (var item in lista)
            {
                var id = item?["id"]?.ToString() ?? Guid.NewGuid().ToString("N");
                var nome = item?["function"]?["name"]?.ToString() ?? string.Empty;
                var argumentos = item?["function"]?["arguments"]?.ToString() ?? "{}";
                if (nome.Length > 0) chamadas.Add(new ChamadaFerramenta(id, nome, argumentos));
            }
        }
        return (conteudo, chamadas);
    }
}
