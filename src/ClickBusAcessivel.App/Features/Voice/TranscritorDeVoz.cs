using System.Net.Http.Headers;
using System.Text.Json;

namespace ClickBusAcessivel.App.Features.Voice;

/// <summary>Converte o audio gravado no aparelho em texto. Sem chave, nao existe: o app usa o reconhecedor dele.</summary>
public interface ITranscritorDeVoz
{
    bool Disponivel { get; }
    Task<string?> TranscreverAsync(byte[] audio, string contentType, CancellationToken ct = default);
}

/// <summary>Transcritor compativel com a API da OpenAI (Groq: whisper-large-v3-turbo).</summary>
public class WhisperTranscritor : ITranscritorDeVoz
{
    private readonly IHttpClientFactory _factory;
    private readonly string _url;
    private readonly string _apiKey;
    private readonly string _modelo;
    private readonly ILogger<WhisperTranscritor> _log;

    public WhisperTranscritor(IHttpClientFactory factory, string url, string apiKey, string modelo, ILogger<WhisperTranscritor> log)
    {
        _factory = factory;
        _url = url.TrimEnd('/');
        _apiKey = apiKey;
        _modelo = modelo;
        _log = log;
    }

    public bool Disponivel => true;

    public async Task<string?> TranscreverAsync(byte[] audio, string contentType, CancellationToken ct = default)
    {
        using var http = _factory.CreateClient();
        http.Timeout = TimeSpan.FromSeconds(40);
        using var form = new MultipartFormDataContent();
        var arquivo = new ByteArrayContent(audio);
        arquivo.Headers.ContentType = new MediaTypeHeaderValue("audio/wav");
        form.Add(arquivo, "file", "fala.wav");
        form.Add(new StringContent(_modelo), "model");
        form.Add(new StringContent("pt"), "language");
        form.Add(new StringContent("json"), "response_format");
        form.Add(new StringContent("Venda de passagens rodoviarias no Brasil."), "prompt");

        using var pedido = new HttpRequestMessage(HttpMethod.Post, $"{_url}/audio/transcriptions") { Content = form };
        pedido.Headers.Authorization = new AuthenticationHeaderValue("Bearer", _apiKey);
        using var resposta = await http.SendAsync(pedido, ct);
        var corpo = await resposta.Content.ReadAsStringAsync(ct);

        if (!resposta.IsSuccessStatusCode)
        {
            _log.LogWarning("Transcricao falhou: status {Status}", (int)resposta.StatusCode);
            return null;
        }
        try
        {
            using var doc = JsonDocument.Parse(corpo);
            var texto = doc.RootElement.TryGetProperty("text", out var t) ? t.GetString() : null;
            return string.IsNullOrWhiteSpace(texto) ? null : texto!.Trim();
        }
        catch (JsonException)
        {
            return string.IsNullOrWhiteSpace(corpo) ? null : corpo.Trim();
        }
    }
}

/// <summary>Sem chave de transcricao: diz que nao ha e o app segue com a voz do proprio aparelho.</summary>
public class SemTranscritor : ITranscritorDeVoz
{
    public bool Disponivel => false;
    public Task<string?> TranscreverAsync(byte[] audio, string contentType, CancellationToken ct = default)
        => Task.FromResult<string?>(null);
}
