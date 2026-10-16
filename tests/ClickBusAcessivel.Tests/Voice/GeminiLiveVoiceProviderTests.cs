using System.Net;
using System.Text;
using ClickBusAcessivel.App.Features.Voice;
using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Ports;
using Microsoft.Extensions.Logging.Abstractions;
using Xunit;

namespace ClickBusAcessivel.Tests.Voice;

/// <summary>
/// Prova o que da para provar sem chave real: o pedido de token efemero sai para o endpoint certo,
/// com o cabecalho certo, e a credencial devolvida ao aparelho e a URL do WebSocket com o token.
/// </summary>
public class GeminiLiveVoiceProviderTests
{
    private sealed class FabricaFalsa : IHttpClientFactory
    {
        private readonly HttpMessageHandler _manipulador;
        public FabricaFalsa(HttpMessageHandler manipulador) => _manipulador = manipulador;
        public HttpClient CreateClient(string name) => new(_manipulador, disposeHandler: false);
    }

    private sealed class ManipuladorFalso : HttpMessageHandler
    {
        private readonly HttpStatusCode _status;
        private readonly string _corpo;
        public HttpRequestMessage? Pedido { get; private set; }
        public string? CorpoEnviado { get; private set; }

        public ManipuladorFalso(HttpStatusCode status, string corpo) { _status = status; _corpo = corpo; }

        protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage pedido, CancellationToken ct)
        {
            Pedido = pedido;
            CorpoEnviado = pedido.Content is null ? null : await pedido.Content.ReadAsStringAsync(ct);
            return new HttpResponseMessage(_status) { Content = new StringContent(_corpo, Encoding.UTF8, "application/json") };
        }
    }

    [Fact]
    public async Task Cria_token_efemero_e_devolve_a_url_do_websocket_com_o_token()
    {
        var manipulador = new ManipuladorFalso(HttpStatusCode.OK, "{\"name\":\"ephemeral/tok-123\"}");
        var provedor = new GeminiLiveVoiceProvider(new FabricaFalsa(manipulador), "chave-de-teste", NullLogger<GeminiLiveVoiceProvider>.Instance);

        var credencial = await provedor.CreateSessionAsync(new VoiceSessionRequest("u1", "Pessoa", true));

        Assert.Equal("realtime-gemini", credencial.Mode);
        Assert.False(provedor.IsSimulated);
        Assert.Equal("ephemeral/tok-123", credencial.EphemeralKey);
        Assert.Equal(GeminiLiveVoiceProvider.AuthTokensUrl, manipulador.Pedido!.RequestUri!.ToString());
        Assert.True(manipulador.Pedido.Headers.Contains("x-goog-api-key"));
        Assert.Contains("\"uses\":1", manipulador.CorpoEnviado);
        Assert.Contains("BidiGenerateContentConstrained", credencial.CallsUrl);
        Assert.Contains("access_token=ephemeral%2Ftok-123", credencial.CallsUrl);
        Assert.Equal(VoiceInstructions.Full, credencial.Instructions);
        Assert.NotEmpty(credencial.Tools);
    }

    [Fact]
    public async Task Erro_do_servico_vira_mensagem_em_portugues_sem_expor_detalhe_tecnico()
    {
        var manipulador = new ManipuladorFalso(HttpStatusCode.Unauthorized, "{\"error\":{\"message\":\"API key not valid\"}}");
        var provedor = new GeminiLiveVoiceProvider(new FabricaFalsa(manipulador), "chave-invalida", NullLogger<GeminiLiveVoiceProvider>.Instance);

        var erro = await Assert.ThrowsAsync<DomainValidationException>(
            () => provedor.CreateSessionAsync(new VoiceSessionRequest("u1", "Pessoa", true)));

        Assert.DoesNotContain("API key", erro.Message);
        Assert.DoesNotContain("401", erro.Message);
        Assert.Contains("tela", erro.Message, StringComparison.OrdinalIgnoreCase);
    }

    [Fact]
    public async Task Resposta_sem_token_vira_erro_tratado()
    {
        var manipulador = new ManipuladorFalso(HttpStatusCode.OK, "{}");
        var provedor = new GeminiLiveVoiceProvider(new FabricaFalsa(manipulador), "chave-de-teste", NullLogger<GeminiLiveVoiceProvider>.Instance);

        await Assert.ThrowsAsync<DomainValidationException>(
            () => provedor.CreateSessionAsync(new VoiceSessionRequest("u1", "Pessoa", true)));
    }
}
