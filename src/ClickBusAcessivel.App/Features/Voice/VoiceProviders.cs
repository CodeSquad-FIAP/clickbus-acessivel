using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;
using ClickBusAcessivel.Domain.Ports;

namespace ClickBusAcessivel.App.Features.Voice;

/// <summary>
/// Provider SIMULADO: usado quando nao ha chave configurada. Nao faz chamada externa nenhuma,
/// o que permite rodar testes e a demonstracao completa sem chave paga.
/// </summary>
public class MockVoiceSessionProvider : IVoiceSessionProvider
{
    public string Mode => "simulado";
    public bool IsSimulated => true;

    public Task<VoiceSessionCredential> CreateSessionAsync(VoiceSessionRequest request, CancellationToken ct = default)
        => Task.FromResult(new VoiceSessionCredential(
            Mode, null, null, "mock-local", "voz-simulada",
            VoiceInstructions.Full + "\n\n(Modo simulado: nao ha conexao com a API de voz.)",
            "", VoiceToolCatalog.All(),
            "Modo simulado: nenhuma chave esta configurada e nenhuma chamada externa foi feita."));
}

/// <summary>
/// Provider REALTIME (OpenAI Realtime API, fluxo oficial com credencial efemera):
/// POST /v1/realtime/client_secrets com a chave padrao SOMENTE no servidor.
/// O navegador recebe apenas a credencial efemera (ek_...) e conecta via WebRTC em /v1/realtime/calls.
/// </summary>
public class OpenAiRealtimeVoiceProvider : IVoiceSessionProvider
{
    public const string ClientSecretsUrl = "https://api.openai.com/v1/realtime/client_secrets";
    public const string CallsUrl = "https://api.openai.com/v1/realtime/calls";

    private readonly IHttpClientFactory _factory;
    private readonly string _apiKey;
    private readonly ILogger<OpenAiRealtimeVoiceProvider> _log;

    public OpenAiRealtimeVoiceProvider(IHttpClientFactory factory, string apiKey, ILogger<OpenAiRealtimeVoiceProvider> log)
    {
        _factory = factory;
        _apiKey = apiKey;
        _log = log;
    }

    public string Mode => "realtime";
    public bool IsSimulated => false;
    public string Model { get; init; } = "gpt-realtime-2.1";
    public string Voice { get; init; } = "marin";

    public async Task<VoiceSessionCredential> CreateSessionAsync(VoiceSessionRequest request, CancellationToken ct = default)
    {
        var payload = new
        {
            session = new
            {
                type = "realtime",
                model = Model,
                audio = new { output = new { voice = Voice } },
                instructions = VoiceInstructions.Full,
                tools = VoiceToolCatalog.All().Select(t => new
                {
                    type = "function",
                    name = t.Name,
                    description = t.Description,
                    parameters = JsonDocument.Parse(t.ParametersJson).RootElement
                }).ToArray()
            }
        };

        using var http = _factory.CreateClient();
        using var message = new HttpRequestMessage(HttpMethod.Post, ClientSecretsUrl);
        message.Headers.Authorization = new AuthenticationHeaderValue("Bearer", _apiKey);
        // Identificador de seguranca: valor opaco derivado do usuario (nao expoe identidade).
        message.Headers.TryAddWithoutValidation("OpenAI-Safety-Identifier", SafetyIdentifier(request.UserId));
        message.Content = new StringContent(JsonSerializer.Serialize(payload), Encoding.UTF8, "application/json");

        using var response = await http.SendAsync(message, ct);
        var body = await response.Content.ReadAsStringAsync(ct);

        if (!response.IsSuccessStatusCode)
        {
            _log.LogWarning("Falha ao criar credencial efemera de voz: status {Status}", (int)response.StatusCode);
            throw new ClickBusAcessivel.Domain.Exceptions.DomainValidationException(
                "Nao consegui iniciar a conversa por voz agora. Voce pode continuar pela tela.");
        }

        using var doc = JsonDocument.Parse(body);
        var root = doc.RootElement;
        var key = root.TryGetProperty("value", out var v) ? v.GetString() : null;
        DateTime? expires = null;
        if (root.TryGetProperty("expires_at", out var exp) && exp.ValueKind == JsonValueKind.Number)
            expires = DateTimeOffset.FromUnixTimeSeconds(exp.GetInt64()).UtcDateTime;

        var model = root.TryGetProperty("session", out var s) && s.TryGetProperty("model", out var m) ? m.GetString() ?? Model : Model;

        return new VoiceSessionCredential(
            Mode, key, expires, model ?? Model, Voice,
            VoiceInstructions.Full, CallsUrl, VoiceToolCatalog.All(),
            "Sessao de voz realtime com credencial efemera; dados de viagem continuam sendo de demonstracao.");
    }

    /// <summary>Hash estavel do usuario: permite abuso ser rastreado sem identificar a pessoa.</summary>
    public static string SafetyIdentifier(string userId)
    {
        var hash = System.Security.Cryptography.SHA256.HashData(Encoding.UTF8.GetBytes("clickbus-acessivel-demo:" + userId));
        return Convert.ToHexString(hash)[..32].ToLowerInvariant();
    }
}


/// <summary>
/// Provider REALTIME GRATUITO (Gemini Live API, plano gratuito do Google AI Studio).
/// O servidor cria um TOKEN EFEMERO (POST /v1beta/auth_tokens) com a chave permanente; o aparelho
/// conecta direto no WebSocket do Gemini usando apenas esse token curto. A chave nunca sai do servidor.
/// </summary>
public class GeminiLiveVoiceProvider : IVoiceSessionProvider
{
    public const string AuthTokensUrl = "https://generativelanguage.googleapis.com/v1beta/auth_tokens";
    public const string WebSocketUrl = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained";

    private readonly IHttpClientFactory _factory;
    private readonly string _apiKey;
    private readonly ILogger<GeminiLiveVoiceProvider> _log;

    public GeminiLiveVoiceProvider(IHttpClientFactory factory, string apiKey, ILogger<GeminiLiveVoiceProvider> log)
    {
        _factory = factory;
        _apiKey = apiKey;
        _log = log;
    }

    public string Mode => "realtime-gemini";
    public bool IsSimulated => false;

    /// <summary>Modelo de audio nativo do Live API. Trocavel por configuracao (GoogleAi:Model).</summary>
    public string Model { get; init; } = "gemini-3.8-live";

    /// <summary>Voz pre-definida do Gemini (ex.: Kore, Puck, Charon).</summary>
    public string Voice { get; init; } = "Kore";

    public async Task<VoiceSessionCredential> CreateSessionAsync(VoiceSessionRequest request, CancellationToken ct = default)
    {
        var agora = DateTimeOffset.UtcNow;
        var expira = agora.AddMinutes(30);
        var payload = new
        {
            uses = 1,
            expireTime = expira.ToString("yyyy-MM-dd'T'HH:mm:ss'Z'"),
            // 1 minuto para INICIAR a sessao (padrao do servico), 30 minutos de conversa.
            newSessionExpireTime = agora.AddMinutes(1).ToString("yyyy-MM-dd'T'HH:mm:ss'Z'")
        };

        using var http = _factory.CreateClient();
        using var message = new HttpRequestMessage(HttpMethod.Post, AuthTokensUrl);
        message.Headers.TryAddWithoutValidation("x-goog-api-key", _apiKey);
        message.Content = new StringContent(JsonSerializer.Serialize(payload), Encoding.UTF8, "application/json");

        using var response = await http.SendAsync(message, ct);
        var body = await response.Content.ReadAsStringAsync(ct);

        if (!response.IsSuccessStatusCode)
        {
            _log.LogWarning("Falha ao criar token efemero do Gemini: status {Status}", (int)response.StatusCode);
            throw new ClickBusAcessivel.Domain.Exceptions.DomainValidationException(
                "Nao consegui iniciar a conversa por voz gratuita agora. Voce pode continuar pela tela ou tentar de novo em instantes.");
        }

        using var doc = JsonDocument.Parse(body);
        var token = doc.RootElement.TryGetProperty("name", out var nome) ? nome.GetString() : null;
        if (string.IsNullOrWhiteSpace(token))
        {
            _log.LogWarning("Resposta do Gemini sem campo 'name' (token efemero ausente).");
            throw new ClickBusAcessivel.Domain.Exceptions.DomainValidationException(
                "A conversa por voz nao pode ser iniciada agora. Voce pode continuar pela tela.");
        }

        return new VoiceSessionCredential(
            Mode, token, expira.UtcDateTime, Model, Voice,
            VoiceInstructions.Full,
            $"{WebSocketUrl}?access_token={Uri.EscapeDataString(token!)}",
            VoiceToolCatalog.All(),
            "Conversa em tempo real com o Gemini Live (plano gratuito do Google). Viagens, precos, assentos e plataformas continuam sendo dados de demonstracao, sem integracao oficial com a ClickBus.");
    }
}
