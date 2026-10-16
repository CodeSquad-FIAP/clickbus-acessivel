namespace ClickBusAcessivel.Domain.Ports;

public sealed record VoiceSessionRequest(string UserId, string DisplayName, bool PreferShortAnswers);

public sealed record VoiceToolSchema(string Name, string Description, string ParametersJson);

/// <summary>
/// Credencial da sessao de voz. No modo realtime, EphemeralKey e uma credencial efemera criada pelo
/// servidor (a chave padrao da OpenAI nunca vai para o navegador). No modo simulado nao existe chave.
/// </summary>
public sealed record VoiceSessionCredential(
    string Mode, string? EphemeralKey, DateTime? ExpiresAt, string Model, string Voice,
    string Instructions, string CallsUrl, IReadOnlyList<VoiceToolSchema> Tools, string Disclaimer);

public sealed record ToolCallRequest(string Name, string ArgumentsJson);

public sealed record ToolCallResult(string Name, bool Ok, string? ErrorCode, string? ErrorMessage, object? Data);

/// <summary>
/// Porta da integracao de voz. A implementacao escolhida em tempo de execucao define se o modo e
/// realtime (chave configurada) ou simulado (sem chave, com mock local executavel em testes).
/// </summary>
public interface IVoiceSessionProvider
{
    string Mode { get; }
    bool IsSimulated { get; }
    Task<VoiceSessionCredential> CreateSessionAsync(VoiceSessionRequest request, CancellationToken ct = default);
}
