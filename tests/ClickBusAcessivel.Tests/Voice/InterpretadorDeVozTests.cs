using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.App.Features.Bookings;
using ClickBusAcessivel.App.Features.Trips;
using ClickBusAcessivel.App.Features.Voice;
using ClickBusAcessivel.App.Integrations;
using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Logging.Abstractions;
using Xunit;

namespace ClickBusAcessivel.Tests.Voice;

/// <summary>
/// Prova que a conversa SEM CHAVE realmente EXECUTA o fluxo: busca na grade, escolhe viagem, lê
/// assentos livres/ocupados, prepara a reserva, exige a frase exata de confirmação, conclui a compra
/// e devolve bilhete e embarque. Nenhuma chamada externa: e o caminho gratuito.
/// </summary>
public class InterpretadorDeVozTests : IDisposable
{
    private readonly SqliteConnection _conn;
    private readonly AppDbContext _db;
    private readonly InterpretadorDeVoz _interprete;
    private static readonly DateTime Hoje = DateTime.Today;

    public InterpretadorDeVozTests()
    {
        _conn = new SqliteConnection("Filename=:memory:");
        _conn.Open();
        _db = new AppDbContext(new DbContextOptionsBuilder<AppDbContext>().UseSqlite(_conn).Options);
        _db.Database.EnsureCreated();
        DemoSchedule.EnsureSeededAsync(_db, Hoje).GetAwaiter().GetResult();

        var catalogo = new DemoTripCatalog(_db);
        var viagens = new TripSearchService(catalogo, _db);
        var reservas = new BookingService(_db, catalogo);
        var voz = new VoiceService(new MockVoiceSessionProvider(), viagens, reservas);
        _interprete = new InterpretadorDeVoz(voz, _db, NullLogger<InterpretadorDeVoz>.Instance);
    }

    public void Dispose() { _db.Dispose(); _conn.Dispose(); }

    private async Task<RespostaDeVoz> Dizer(string texto, ContextoDeVoz contexto)
        => await _interprete.InterpretarAsync("usuario-demo", texto, contexto);

    [Fact]
    public async Task Busca_por_voz_le_opcoes_reais_com_horario_preco_e_assentos()
    {
        var resposta = await Dizer("quero ir de São Paulo para o Rio de Janeiro amanhã", new ContextoDeVoz());

        Assert.Equal("resultados", resposta.Acao);
        Assert.Contains("opções", resposta.Fala);
        Assert.Contains(":", resposta.Fala);            // horario real (06:30)
        Assert.Contains("R$", resposta.Fala);           // preco real
        Assert.Contains("assentos livres", resposta.Fala);
        Assert.Equal("cidade-sao-paulo", resposta.Contexto.OrigemId);
        Assert.Equal("cidade-rio-de-janeiro", resposta.Contexto.DestinoId);
        Assert.Equal(Hoje.AddDays(1).ToString("yyyy-MM-dd"), resposta.Contexto.Data);
    }

    [Fact]
    public async Task Escolher_horario_traz_assentos_livres_da_viagem()
    {
        var busca = await Dizer("de São Paulo para o Rio de Janeiro amanhã", new ContextoDeVoz());
        var escolha = await Dizer("quero a das 06:30", busca.Contexto);

        Assert.Equal("assentos", escolha.Acao);
        Assert.False(string.IsNullOrWhiteSpace(escolha.ViagemId));
        Assert.Contains("assentos livres", escolha.Fala);
        Assert.Contains("Qual assento", escolha.Fala);
    }

    [Fact]
    public async Task Assento_ocupado_e_recusado_com_sugestao()
    {
        var busca = await Dizer("de São Paulo para o Rio de Janeiro amanhã", new ContextoDeVoz());
        var escolha = await Dizer("a primeira", busca.Contexto);

        // descobre um assento ocupado na viagem escolhida
        var ocupado = Enumerable.Range(1, 44).First(n => !DemoSchedule.IsSeatAvailable(escolha.ViagemId!, n));
        var recusa = await Dizer($"quero o assento {ocupado}", escolha.Contexto);

        Assert.False(recusa.Ok);
        Assert.Contains("ocupado", recusa.Fala);
        Assert.Contains("livres", recusa.Fala);
    }

    [Fact]
    public async Task Assento_livre_e_guardado_e_a_compra_e_preparada_com_pedido_de_confirmacao()
    {
        var busca = await Dizer("de São Paulo para o Rio de Janeiro amanhã", new ContextoDeVoz());
        var escolha = await Dizer("a primeira", busca.Contexto);
        var livre = Enumerable.Range(1, 44).First(n => DemoSchedule.IsSeatAvailable(escolha.ViagemId!, n));

        var guardado = await Dizer($"assento {livre}", escolha.Contexto);
        Assert.True(guardado.Ok);
        Assert.Contains(livre.ToString(), guardado.Fala);
        Assert.Contains(livre, guardado.Contexto.Assentos);

        var rascunho = await Dizer("quero comprar", guardado.Contexto);
        Assert.Contains("sim, confirmo", rascunho.Fala);
        Assert.Equal("confirmacao", rascunho.Contexto.Etapa);
        Assert.False(string.IsNullOrWhiteSpace(rascunho.Contexto.ReservaId));
    }

    [Fact]
    public async Task Compra_so_conclui_com_a_frase_exata_e_devolve_codigo()
    {
        var busca = await Dizer("de São Paulo para o Rio de Janeiro amanhã", new ContextoDeVoz());
        var escolha = await Dizer("a primeira", busca.Contexto);
        var livre = Enumerable.Range(1, 44).First(n => DemoSchedule.IsSeatAvailable(escolha.ViagemId!, n));
        var guardado = await Dizer($"assento {livre}", escolha.Contexto);
        var rascunho = await Dizer("quero comprar", guardado.Contexto);

        var soSim = await Dizer("sim", rascunho.Contexto);
        Assert.DoesNotContain("Compra confirmada", soSim.Fala);

        var confirmado = await Dizer("sim, confirmo", rascunho.Contexto);
        Assert.True(confirmado.Ok);
        Assert.Contains("Compra confirmada", confirmado.Fala);
        Assert.Contains("código", confirmado.Fala);
        Assert.Equal("bilhete", confirmado.Acao);
    }

    [Fact]
    public async Task Depois_de_comprar_responde_bilhete_minhas_viagens_e_embarque()
    {
        var busca = await Dizer("de São Paulo para o Rio de Janeiro amanhã", new ContextoDeVoz());
        var escolha = await Dizer("a primeira", busca.Contexto);
        var livre = Enumerable.Range(1, 44).First(n => DemoSchedule.IsSeatAvailable(escolha.ViagemId!, n));
        var guardado = await Dizer($"assento {livre}", escolha.Contexto);
        var rascunho = await Dizer("quero comprar", guardado.Contexto);
        var comprado = await Dizer("sim, confirmo", rascunho.Contexto);

        var minhas = await Dizer("minhas viagens", comprado.Contexto);
        Assert.Contains("viagem", minhas.Fala);

        var embarque = await Dizer("onde eu embarco", comprado.Contexto);
        Assert.Contains("Plataforma", embarque.Fala);

        var bilhete = await Dizer("meu bilhete", comprado.Contexto);
        Assert.Contains("código", bilhete.Fala);
    }

    [Fact]
    public async Task Pedido_sem_trajeto_pede_exemplo_curto()
    {
        var resposta = await Dizer("bom dia, tudo bem?", new ContextoDeVoz());
        Assert.False(resposta.Ok);
        Assert.Contains("São Paulo", resposta.Fala);
    }

    [Fact]
    public async Task Cancelamento_exige_confirmacao_explicita()
    {
        var busca = await Dizer("de São Paulo para o Rio de Janeiro amanhã", new ContextoDeVoz());
        var escolha = await Dizer("a primeira", busca.Contexto);
        var livre = Enumerable.Range(1, 44).First(n => DemoSchedule.IsSeatAvailable(escolha.ViagemId!, n));
        var guardado = await Dizer($"assento {livre}", escolha.Contexto);
        var rascunho = await Dizer("quero comprar", guardado.Contexto);
        var comprado = await Dizer("sim, confirmo", rascunho.Contexto);

        var inicio = await Dizer("quero cancelar", comprado.Contexto);
        Assert.Equal("cancelamento", inicio.Contexto.Etapa);
        Assert.Contains("confirmo", inicio.Fala);

        var feito = await Dizer("sim, confirmo", inicio.Contexto);
        Assert.Contains("Cancelamento", feito.Fala);
    }

    [Theory]
    [InlineData("eu quero fazer a compra de uma passagem de São Paulo para o Rio amanhã")]
    [InlineData("quero ir pro Rio saindo de São Paulo amanhã")]
    [InlineData("tem ônibus de São Paulo para o Rio de Janeiro amanhã?")]
    [InlineData("me leva de São Paulo para o Rio de Janeiro amanhã")]
    [InlineData("quero viajar de São Paulo para o Rio de Janeiro amanhã")]
    public async Task Entende_variacoes_naturais_da_fala(string fala)
    {
        var resposta = await Dizer(fala, new ContextoDeVoz());

        Assert.Equal("resultados", resposta.Acao);
        Assert.Equal("cidade-sao-paulo", resposta.Contexto.OrigemId);
        Assert.Equal("cidade-rio-de-janeiro", resposta.Contexto.DestinoId);
        Assert.Contains("R$", resposta.Fala);
    }

    [Fact]
    public async Task Sem_data_assume_hoje_e_sem_numero_assume_um_passageiro()
    {
        var resposta = await Dizer("quero passagem de São Paulo para o Rio", new ContextoDeVoz());
        Assert.Equal(Hoje.ToString("yyyy-MM-dd"), resposta.Contexto.Data);
        Assert.Equal(1, resposta.Contexto.Passageiros);
    }

    [Fact]
    public async Task Entende_duas_passagens_e_assento_dito_de_forma_solta()
    {
        var busca = await Dizer("quero 2 passagens de São Paulo para o Rio de Janeiro amanhã", new ContextoDeVoz());
        Assert.Equal(2, busca.Contexto.Passageiros);

        var escolha = await Dizer("a primeira", busca.Contexto);
        var livre = Enumerable.Range(1, 44).First(n => DemoSchedule.IsSeatAvailable(escolha.ViagemId!, n));
        var guardado = await Dizer($"pode marcar o assento {livre}", escolha.Contexto);

        Assert.True(guardado.Ok, guardado.Fala);
        Assert.Contains(livre, guardado.Contexto.Assentos);
    }

    [Fact]
    public async Task Só_o_destino_depois_ja_ter_a_origem()
    {
        var primeira = await Dizer("de São Paulo para o Rio de Janeiro amanhã", new ContextoDeVoz());
        var segunda = await Dizer("e para Curitiba amanhã?", primeira.Contexto);

        Assert.Equal("resultados", segunda.Acao);
        Assert.Equal("cidade-sao-paulo", segunda.Contexto.OrigemId);
        Assert.Equal("cidade-curitiba", segunda.Contexto.DestinoId);
    }
}
