using System.Text.Json;
using System.Text.Json.Serialization;

namespace ClickBusAcessivel.App.Features.Voice;

/// <summary>
/// Memoria curta da conversa, devolvida ao aparelho a cada turno e reenviada no turno seguinte.
/// O servidor nao guarda sessao: o contexto viaja no proprio pedido (funciona com varias instancias).
/// </summary>
public sealed record ContextoDeVoz
{
    public string? OrigemId { get; init; }
    public string? DestinoId { get; init; }
    public string? Data { get; init; }
    public int Passageiros { get; init; } = 1;
    public string? ViagemId { get; init; }
    public string? ReservaId { get; init; }
    public IReadOnlyList<int> Assentos { get; init; } = Array.Empty<int>();
    /// <summary>busca | assentos | confirmacao | comprado</summary>
    public string? Etapa { get; init; }

    private static readonly JsonSerializerOptions Opcoes = new()
    {
        DefaultIgnoreCondition = JsonIgnoreCondition.WhenWritingNull,
        PropertyNameCaseInsensitive = true
    };

    public string Serializar() => JsonSerializer.Serialize(this, Opcoes);

    public static ContextoDeVoz Ler(string? json)
    {
        if (string.IsNullOrWhiteSpace(json)) return new ContextoDeVoz();
        try { return JsonSerializer.Deserialize<ContextoDeVoz>(json, Opcoes) ?? new ContextoDeVoz(); }
        catch (JsonException) { return new ContextoDeVoz(); }
    }
}

/// <summary>Resposta de um turno de conversa: o que falar e o que a tela deve fazer.</summary>
public sealed record RespostaDeVoz(
    string Fala,
    string Acao,
    ContextoDeVoz Contexto,
    string? ViagemId = null,
    string? ReservaId = null,
    IReadOnlyList<int>? Assentos = null,
    bool Ok = true);
