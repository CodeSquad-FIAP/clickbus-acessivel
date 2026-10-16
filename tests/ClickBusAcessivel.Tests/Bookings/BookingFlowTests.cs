using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.App.Features.Bookings;
using ClickBusAcessivel.App.Integrations;
using ClickBusAcessivel.Domain;
using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Models;
using ClickBusAcessivel.Domain.Services;
using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Xunit;

namespace ClickBusAcessivel.Tests.Bookings;

/// <summary>
/// Fluxos criticos de compra, alteracao e cancelamento (Fases 4-11 e 5-03): casos de uso reais sobre
/// SQLite em memoria, sem rede, sem chave e sem servico externo.
/// </summary>
public class BookingFlowTests : IDisposable
{
    private const string Usuario = "usuario-teste";
    private const string OutroUsuario = "usuario-intruso";
    private readonly SqliteConnection _conn;
    private readonly AppDbContext _db;
    private readonly BookingService _service;
    private readonly DemoTripCatalog _catalog;
    private readonly DateTime _hoje = DateTime.Today.AddDays(3);

    public BookingFlowTests()
    {
        _conn = new SqliteConnection("Filename=:memory:");
        _conn.Open();
        _db = new AppDbContext(new DbContextOptionsBuilder<AppDbContext>().UseSqlite(_conn).Options);
        _db.Database.EnsureCreated();
        DemoSchedule.EnsureSeededAsync(_db, _hoje).GetAwaiter().GetResult();
        _catalog = new DemoTripCatalog(_db);
        _service = new BookingService(_db, _catalog);
    }

    public void Dispose()
    {
        _db.Dispose();
        _conn.Dispose();
    }

    private async Task<TripDetails> ViagemAsync(string destino = "cidade-rio-de-janeiro")
    {
        var busca = await _catalog.SearchTripsAsync(new TripSearchQuery("cidade-sao-paulo", destino, _hoje, 1));
        return (await _catalog.GetTripDetailsAsync(busca.First().TripId))!;
    }

    private static int[] Livres(TripDetails viagem, int quantos)
        => viagem.Seats.Where(s => s.IsAvailable).Take(quantos).Select(s => s.Number).ToArray();

    [Fact]
    public async Task Rascunho_calcula_total_e_segura_os_assentos()
    {
        var viagem = await ViagemAsync();
        var assentos = Livres(viagem, 2);

        var rascunho = await _service.CreateDraftAsync(Usuario, viagem.TripId, assentos, "Pessoa Teste", null, 2);

        Assert.Equal(BookingStatus.Draft.ToString(), rascunho.Status);
        Assert.Equal(viagem.PriceBrl * 2, rascunho.TotalPriceBrl);
        Assert.Equal(assentos.OrderBy(n => n), rascunho.Seats);
        Assert.True(rascunho.PaymentIsSimulated);

        var depois = await _catalog.GetTripDetailsAsync(viagem.TripId);
        Assert.All(assentos, n => Assert.False(depois!.Seats.First(s => s.Number == n).IsAvailable));
    }

    [Fact]
    public async Task Assento_ocupado_e_inexistente_sao_recusados()
    {
        var viagem = await ViagemAsync();
        var ocupado = viagem.Seats.First(s => !s.IsAvailable).Number;

        await Assert.ThrowsAsync<DomainValidationException>(() =>
            _service.CreateDraftAsync(Usuario, viagem.TripId, new[] { ocupado }, "Pessoa Teste", null, 1));
        await Assert.ThrowsAsync<DomainValidationException>(() =>
            _service.CreateDraftAsync(Usuario, viagem.TripId, new[] { 999 }, "Pessoa Teste", null, 1));
    }

    [Fact]
    public async Task Rascunho_exige_assento_e_nome()
    {
        var viagem = await ViagemAsync();
        await Assert.ThrowsAsync<DomainValidationException>(() =>
            _service.CreateDraftAsync(Usuario, viagem.TripId, Array.Empty<int>(), "Pessoa Teste", null, null));
        await Assert.ThrowsAsync<DomainValidationException>(() =>
            _service.CreateDraftAsync(Usuario, viagem.TripId, Livres(viagem, 1), "   ", null, null));
    }

    [Fact]
    public async Task Idempotencia_do_rascunho_nao_duplica_pedido()
    {
        var viagem = await ViagemAsync();
        var assentos = Livres(viagem, 1);

        var primeiro = await _service.CreateDraftAsync(Usuario, viagem.TripId, assentos, "Pessoa Teste", "chave-1", 1);
        var segundo = await _service.CreateDraftAsync(Usuario, viagem.TripId, assentos, "Pessoa Teste", "chave-1", 1);

        Assert.Equal(primeiro.BookingId, segundo.BookingId);
        Assert.Equal(1, await _db.Bookings.CountAsync(b => b.UserId == Usuario));
    }

    [Fact]
    public async Task Compra_exige_confirmacao_explicita()
    {
        var viagem = await ViagemAsync();
        var rascunho = await _service.CreateDraftAsync(Usuario, viagem.TripId, Livres(viagem, 1), "Pessoa Teste", null, 1);

        foreach (var generica in new[] { "ta", "ok", "beleza", "sim", "", null })
            await Assert.ThrowsAsync<ConfirmationRequiredException>(() =>
                _service.ConfirmAsync(Usuario, rascunho.BookingId, generica));

        Assert.Equal(BookingStatus.Draft.ToString(), (await _service.GetAsync(Usuario, rascunho.BookingId)).Status);
    }

    [Fact]
    public async Task Compra_confirmada_gera_codigo_e_bilhete_com_qr()
    {
        var viagem = await ViagemAsync();
        var rascunho = await _service.CreateDraftAsync(Usuario, viagem.TripId, Livres(viagem, 1), "Pessoa Teste", null, 1);

        var confirmada = await _service.ConfirmAsync(Usuario, rascunho.BookingId, "sim, confirmo");
        Assert.Equal(BookingStatus.Confirmed.ToString(), confirmada.Status);
        Assert.False(string.IsNullOrWhiteSpace(confirmada.ConfirmationCode));

        var bilhete = await _service.GetTicketAsync(Usuario, rascunho.BookingId);
        Assert.Equal(confirmada.ConfirmationCode, bilhete.Code);
        Assert.StartsWith("data:image/png;base64,", bilhete.QrImageDataUri);
        // O bilhete do cliente nao fala mais em "demonstrativo": traz a orientacao de embarque.
        Assert.Contains("documento com foto", bilhete.Disclaimer, StringComparison.OrdinalIgnoreCase);
        Assert.DoesNotContain("demonstrativo", bilhete.Disclaimer, StringComparison.OrdinalIgnoreCase);
    }

    [Fact]
    public async Task Repetir_acao_ja_aplicada_com_frase_generica_continua_recusada()
    {
        var viagem = await ViagemAsync();
        var rascunho = await _service.CreateDraftAsync(Usuario, viagem.TripId, Livres(viagem, 1), "Pessoa Teste", null, 1);
        await _service.ConfirmAsync(Usuario, rascunho.BookingId, "sim, confirmo");

        // Repetir a compra com "sim, confirmo" e idempotente...
        var repetida = await _service.ConfirmAsync(Usuario, rascunho.BookingId, "sim, confirmo");
        Assert.Equal(BookingStatus.Confirmed.ToString(), repetida.Status);

        // ...mas repetir com frase generica continua sendo recusado, mesmo ja estando aplicada.
        await Assert.ThrowsAsync<ConfirmationRequiredException>(() =>
            _service.ConfirmAsync(Usuario, rascunho.BookingId, "ta"));
    }

    [Fact]
    public async Task Cancelamento_apresenta_condicoes_exige_confirmacao_e_libera_assento()
    {
        var viagem = await ViagemAsync();
        var assentos = Livres(viagem, 1);
        var rascunho = await _service.CreateDraftAsync(Usuario, viagem.TripId, assentos, "Pessoa Teste", null, 1);
        await _service.ConfirmAsync(Usuario, rascunho.BookingId, "sim, confirmo");

        var cotacao = await _service.QuoteCancelAsync(Usuario, rascunho.BookingId);
        Assert.Equal(rascunho.TotalPriceBrl, cotacao.FeeBrl + cotacao.RefundBrl);
        Assert.False(string.IsNullOrWhiteSpace(cotacao.Explanation));

        await Assert.ThrowsAsync<ConfirmationRequiredException>(() =>
            _service.CancelAsync(Usuario, rascunho.BookingId, "ok"));

        var cancelada = await _service.CancelAsync(Usuario, rascunho.BookingId, "sim, confirmo");
        Assert.Equal(BookingStatus.Cancelled.ToString(), cancelada.Status);
        var persistido = await _db.Bookings.FirstAsync(x => x.Id == rascunho.BookingId);
        Assert.Equal(cotacao.RefundBrl, persistido.RefundBrl!.Value);
        Assert.Contains("Reembolso", cancelada.RefundLabel);

        var depois = await _catalog.GetTripDetailsAsync(viagem.TripId);
        Assert.All(assentos, n => Assert.True(depois!.Seats.First(s => s.Number == n).IsAvailable));

        await Assert.ThrowsAsync<ConfirmationRequiredException>(() =>
            _service.CancelAsync(Usuario, rascunho.BookingId, "beleza"));
    }

    [Fact]
    public async Task Remarcacao_exige_confirmacao_e_respeita_o_limite_de_uma_vez()
    {
        var busca = await _catalog.SearchTripsAsync(new TripSearchQuery("cidade-sao-paulo", "cidade-rio-de-janeiro", _hoje, 1));
        var viagem = (await _catalog.GetTripDetailsAsync(busca[0].TripId))!;
        var novaViagem = (await _catalog.GetTripDetailsAsync(busca[1].TripId))!;

        var rascunho = await _service.CreateDraftAsync(Usuario, viagem.TripId, Livres(viagem, 1), "Pessoa Teste", null, 1);
        await _service.ConfirmAsync(Usuario, rascunho.BookingId, "sim, confirmo");

        await Assert.ThrowsAsync<ConfirmationRequiredException>(() =>
            _service.ChangeAsync(Usuario, rascunho.BookingId, novaViagem.TripId, Livres(novaViagem, 1), "muda ai"));

        var remarcada = await _service.ChangeAsync(Usuario, rascunho.BookingId, novaViagem.TripId, Livres(novaViagem, 1), "sim, confirmo");
        Assert.Equal(novaViagem.TripId, remarcada.TripId);
        Assert.False(remarcada.ChangeAvailable);

        await Assert.ThrowsAsync<DomainValidationException>(() =>
            _service.ChangeAsync(Usuario, rascunho.BookingId, viagem.TripId, Livres(viagem, 1), "sim, confirmo"));
    }

    [Fact]
    public async Task Remarcacao_exige_mesma_origem_e_destino()
    {
        var viagem = await ViagemAsync();
        var outraRota = (await _catalog.GetTripDetailsAsync(
            (await _catalog.SearchTripsAsync(new TripSearchQuery("cidade-sao-paulo", "cidade-curitiba", _hoje, 1))).First().TripId))!;

        var rascunho = await _service.CreateDraftAsync(Usuario, viagem.TripId, Livres(viagem, 1), "Pessoa Teste", null, 1);
        await _service.ConfirmAsync(Usuario, rascunho.BookingId, "sim, confirmo");

        await Assert.ThrowsAsync<DomainValidationException>(() =>
            _service.ChangeAsync(Usuario, rascunho.BookingId, outraRota.TripId, Livres(outraRota, 1), "sim, confirmo"));
    }

    [Fact]
    public async Task Pedido_de_outra_conta_nao_e_acessivel()
    {
        var viagem = await ViagemAsync();
        var rascunho = await _service.CreateDraftAsync(Usuario, viagem.TripId, Livres(viagem, 1), "Pessoa Teste", null, 1);

        await Assert.ThrowsAsync<EntityNotFoundException>(() => _service.GetAsync(OutroUsuario, rascunho.BookingId));
        await Assert.ThrowsAsync<EntityNotFoundException>(() =>
            _service.ConfirmAsync(OutroUsuario, rascunho.BookingId, "sim, confirmo"));
        await Assert.ThrowsAsync<EntityNotFoundException>(() =>
            _service.GetTicketAsync(OutroUsuario, rascunho.BookingId));
    }

    [Fact]
    public async Task Lista_de_viagens_traz_apenas_os_pedidos_da_propria_conta()
    {
        var viagem = await ViagemAsync();
        var meu = await _service.CreateDraftAsync(Usuario, viagem.TripId, Livres(viagem, 1), "Pessoa Teste", null, 1);
        await _service.ConfirmAsync(Usuario, meu.BookingId, "sim, confirmo");

        var minhas = await _service.ListMineAsync(Usuario);
        Assert.Single(minhas);
        Assert.Empty(await _service.ListMineAsync(OutroUsuario));
    }

    [Theory]
    [InlineData(48, 0.05)]
    [InlineData(10, 0.50)]
    [InlineData(1, 1.00)]
    public void Regra_de_cancelamento_varia_com_a_antecedencia(int horasAte, decimal taxaEsperada)
    {
        var agora = DateTime.Now;
        var cotacao = BookingPolicy.QuoteCancellation(agora.AddHours(horasAte), agora, 200m);
        Assert.Equal(taxaEsperada, cotacao.FeeRate);
        Assert.Equal(200m - cotacao.FeeBrl, cotacao.RefundBrl);
    }
}
