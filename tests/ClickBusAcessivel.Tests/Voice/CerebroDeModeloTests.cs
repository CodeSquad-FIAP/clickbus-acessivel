using System.Net;
using System.Text;
using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.App.Features.Bookings;
using ClickBusAcessivel.App.Features.Trips;
using ClickBusAcessivel.App.Features.Voice;
using ClickBusAcessivel.App.Integrations;
using ClickBusAcessivel.Domain.Ports;
using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Logging.Abstractions;
using Xunit;

namespace ClickBusAcessivel.Tests.Voice;

/// <summary>
/// Prova o caminho do "cerebro de modelo" (Groq/OpenRouter/Ollama, todos compativeis com a API da
/// OpenAI) sem depender de internet: um manipulador HTTP falso faz o papel do provedor.
///  - quando o modelo pede ferramenta, o SERVIDOR executa e o contexto/tela sao atualizados;
///  - quando o provedor falha (chave errada, sem rede), a conversa cai nas regras locais e nao morre.
/// </summary>
public class CerebroDeModeloTests : IDisposable
{
    private readonly SqliteConnection _conn;
    private readonly AppDbContext _db;
    private readonly VoiceService _servico;
    private static readonly DateTime Hoje = DateTime.Today;

    public CerebroDeModeloTests()
    {
        _conn = new SqliteConnection("Filename=:memory:");
        _conn.Open();
        _db = new AppDbContext(new DbContextOptionsBuilder<AppDbContext>().UseSqlite(_conn).Options);
        _db.Database.EnsureCreated();
        DemoSchedule.EnsureSeededAsync(_db, Hoje).GetAwaiter().GetResult();

        var catalogo = new DemoTripCatalog(_db);
        _servico = new VoiceService(
            new MockVoiceSessionProvider(),
            new TripSearchService(catalogo, _db),
            new BookingService(_db, catalogo));
    }

    public void Dispose() { _db.Dispose(); _conn.Dispose(); }

    private sealed class FabricaFalsa : IHttpClientFactory
    {
        private readonly HttpMessageHandler _manipulador;
        public FabricaFalsa(HttpMessageHandler manipulador) => _manipulador = manipulador;
        public HttpClient CreateClient(string name) => new(_manipulador, disposeHandler: false);
    }

    private sealed class ManipuladorSequencia : HttpMessageHandler
    {
        private readonly Queue<(HttpStatusCode Status, string Corpo)> _respostas;
        public ManipuladorSequencia(params (HttpStatusCode, string)[] respostas) => _respostas = new(respostas);
        public string? UltimoCorpo { get; private set; }

        protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage pedido, CancellationToken ct)
        {
            UltimoCorpo = pedido.Content is null ? null : await pedido.Content.ReadAsStringAsync(ct);
            var (status, corpo) = _respostas.Count > 0 ? _respostas.Dequeue() : (HttpStatusCode.InternalServerError, "{}");
            return new HttpResponseMessage(status) { Content = new StringContent(corpo, Encoding.UTF8, "application/json") };
        }
    }

    /// <summary>Monta a resposta do provedor pedindo uma ferramenta (JSON montado por serializador, sem escape na mao).</summary>
    private static string ChamadaDeFerramenta(string nome, object argumentos) =>
        System.Text.Json.JsonSerializer.Serialize(new
        {
            choices = new[]
            {
                new
                {
                    message = new
                    {
                        role = "assistant",
                        content = (string?)null,
                        tool_calls = new[]
                        {
                            new
                            {
                                id = "c1",
                                type = "function",
                                function = new { name = nome, arguments = System.Text.Json.JsonSerializer.Serialize(argumentos) }
                            }
                        }
                    }
                }
            }
        });

    private static string RespostaDeTexto(string texto) =>
        System.Text.Json.JsonSerializer.Serialize(new { choices = new[] { new { message = new { role = "assistant", content = texto } } } });

    [Fact]
    public async Task Modelo_pede_busca_o_servidor_executa_e_a_tela_recebe_resultados()
    {
        var data = Hoje.AddDays(1).ToString("yyyy-MM-dd");
        var argumentos = new { origin = "cidade-sao-paulo", destination = "cidade-rio-de-janeiro", date = data, passengers = 1 };
        var manipulador = new ManipuladorSequencia(
            (HttpStatusCode.OK, ChamadaDeFerramenta("search_trips", argumentos)),
            (HttpStatusCode.OK, RespostaDeTexto("Achei 6 opções para amanhã. A primeira sai 06:30.")));
        var cerebro = new CerebroDeModelo(_servico, new FabricaFalsa(manipulador), "https://exemplo/v1", "chave", "modelo", NullLogger<CerebroDeModelo>.Instance);

        var resposta = await cerebro.InterpretarAsync("usuario-demo", "quero ir de São Paulo para o Rio amanhã", new ContextoDeVoz());

        Assert.Equal("resultados", resposta.Acao);
        Assert.Equal("cidade-sao-paulo", resposta.Contexto.OrigemId);
        Assert.Equal("cidade-rio-de-janeiro", resposta.Contexto.DestinoId);
        Assert.Equal(data, resposta.Contexto.Data);
        Assert.Contains("06:30", resposta.Fala);
        // as ferramentas foram oferecidas ao modelo no corpo do pedido
        Assert.Contains("search_trips", manipulador.UltimoCorpo);
    }

    [Fact]
    public async Task Provedor_com_chave_errada_nao_mata_a_conversa_cai_nas_regras()
    {
        var manipulador = new ManipuladorSequencia((HttpStatusCode.Unauthorized, "{\"error\":\"chave invalida\"}"));
        var cerebroDeModelo = new CerebroDeModelo(_servico, new FabricaFalsa(manipulador), "https://exemplo/v1", "errada", "modelo", NullLogger<CerebroDeModelo>.Instance);
        var regras = new InterpretadorDeVoz(_servico, _db, NullLogger<InterpretadorDeVoz>.Instance);
        var reserva = new CerebroComReserva(cerebroDeModelo, regras, NullLogger<CerebroComReserva>.Instance);

        var resposta = await reserva.InterpretarAsync("usuario-demo", "de São Paulo para o Rio de Janeiro amanhã", new ContextoDeVoz());

        Assert.Equal("resultados", resposta.Acao);
        Assert.Contains("Achei", resposta.Fala);
    }

    [Fact]
    public async Task Transcricao_devolve_o_texto_do_whisper()
    {
        var manipulador = new ManipuladorSequencia((HttpStatusCode.OK, "{\"text\":\"quero passagem de São Paulo para o Rio amanhã\"}"));
        var transcritor = new WhisperTranscritor(new FabricaFalsa(manipulador), "https://exemplo/v1", "chave", "whisper-large-v3-turbo", NullLogger<WhisperTranscritor>.Instance);

        var audio = new byte[5_000];
        var texto = await transcritor.TranscreverAsync(audio, "audio/wav");

        Assert.Equal("quero passagem de São Paulo para o Rio amanhã", texto);
        Assert.Contains("whisper-large-v3-turbo", manipulador.UltimoCorpo);
    }

    [Fact]
    public async Task Transcricao_com_falha_nao_inventa_texto()
    {
        var manipulador = new ManipuladorSequencia((HttpStatusCode.Unauthorized, "{\"error\":\"sem chave\"}"));
        var transcritor = new WhisperTranscritor(new FabricaFalsa(manipulador), "https://exemplo/v1", "errada", "whisper-large-v3-turbo", NullLogger<WhisperTranscritor>.Instance);

        Assert.Null(await transcritor.TranscreverAsync(new byte[5_000], "audio/wav"));
        Assert.False(new SemTranscritor().Disponivel);
    }
}
