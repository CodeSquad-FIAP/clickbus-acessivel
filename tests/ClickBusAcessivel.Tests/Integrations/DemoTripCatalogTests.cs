using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.App.Integrations;
using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Models;
using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Xunit;

namespace ClickBusAcessivel.Tests.Integrations;

/// <summary>
/// Testes do adaptador local com SQLite real em memoria (integracao EF Core + consultas).
/// Nao depende de rede, chave ou servico externo.
/// </summary>
public class DemoTripCatalogTests : IDisposable
{
    private readonly SqliteConnection _conn;
    private readonly AppDbContext _db;
    // Relativo a hoje: o dominio recusa data passada (TripModels valida contra DateTime.Today),
    // entao uma data fixa apodrece. O seed gera a grade a partir deste dia, como antes.
    private static readonly DateTime Today = DateTime.Today;

    public DemoTripCatalogTests()
    {
        _conn = new SqliteConnection("Filename=:memory:");
        _conn.Open();
        var options = new DbContextOptionsBuilder<AppDbContext>().UseSqlite(_conn).Options;
        _db = new AppDbContext(options);
        _db.Database.EnsureCreated();
        DemoSchedule.EnsureSeededAsync(_db, Today).GetAwaiter().GetResult();
    }

    public void Dispose()
    {
        _db.Dispose();
        _conn.Dispose();
    }

    private DemoTripCatalog Catalog() => new(_db);

    [Fact]
    public async Task Busca_retorna_opcoes_na_grade_de_viagens()
    {
        var result = await Catalog().SearchTripsAsync(
            new TripSearchQuery("cidade-sao-paulo", "cidade-rio-de-janeiro", Today, 1));
        Assert.NotEmpty(result);
        Assert.All(result, o => Assert.Equal("São Paulo/SP", o.OriginCity));
        Assert.Equal(result.OrderBy(o => o.Departure).Select(o => o.TripId), result.Select(o => o.TripId));
    }

    [Fact]
    public async Task Rota_sem_grade_retorna_vazio_sem_erro()
    {
        var result = await Catalog().SearchTripsAsync(
            new TripSearchQuery("cidade-curitiba", "cidade-campinas", Today, 1));
        Assert.Empty(result);
    }

    [Fact]
    public async Task Grade_e_idempotente_ao_rodar_o_seed_de_novo()
    {
        var antes = await _db.Trips.CountAsync();
        await DemoSchedule.EnsureSeededAsync(_db, Today);
        Assert.Equal(antes, await _db.Trips.CountAsync());
    }

    [Fact]
    public async Task Detalhes_trazem_assentos_e_condicoes()
    {
        var option = (await Catalog().SearchTripsAsync(
            new TripSearchQuery("cidade-sao-paulo", "cidade-curitiba", Today, 1))).First();

        var details = await Catalog().GetTripDetailsAsync(option.TripId);
        Assert.NotNull(details);
        Assert.Equal(DemoSchedule.SeatsFor(option.ServiceClass), details!.Seats.Count);
        Assert.Contains(details.Seats, s => !s.IsAvailable);
        Assert.NotEmpty(details.Conditions);
    }

    [Fact]
    public async Task Assentos_indisponiveis_seguem_a_regra_deterministica()
    {
        var option = (await Catalog().SearchTripsAsync(
            new TripSearchQuery("cidade-sao-paulo", "cidade-curitiba", Today, 1))).First();
        var details = await Catalog().GetTripDetailsAsync(option.TripId);

        var esperado = Enumerable.Range(1, DemoSchedule.SeatsFor(option.ServiceClass))
            .Count(n => DemoSchedule.IsSeatAvailable(option.TripId, n));
        Assert.Equal(esperado, details!.Seats.Count(s => s.IsAvailable));
        Assert.Equal(esperado, option.AvailableSeats);
    }

    [Fact]
    public async Task Viagem_inexistente_retorna_nulo()
    {
        Assert.Null(await Catalog().GetTripDetailsAsync("viagem-que-nao-existe"));
        Assert.Null(await Catalog().GetBoardingInfoAsync("viagem-que-nao-existe"));
    }

    [Fact]
    public async Task Consulta_invalida_e_recusada_pelo_adaptador()
    {
        await Assert.ThrowsAsync<DomainValidationException>(() => Catalog().SearchTripsAsync(
            new TripSearchQuery("", "cidade-curitiba", Today, 1)));
    }

    [Fact]
    public async Task Limite_maximo_de_passageiros_ainda_retorna_opcao_quando_ha_assentos()
    {
        var result = await Catalog().SearchTripsAsync(
            new TripSearchQuery("cidade-sao-paulo", "cidade-curitiba", Today, TripSearchQuery.MaxPassengers));
        Assert.NotEmpty(result);
        Assert.All(result, o => Assert.Equal(
            Enumerable.Range(1, DemoSchedule.SeatsFor(o.ServiceClass)).Count(n => DemoSchedule.IsSeatAvailable(o.TripId, n)),
            o.AvailableSeats));
    }

    [Fact]
    public async Task Passageiros_acima_do_limite_do_dominio_e_recusado()
    {
        await Assert.ThrowsAsync<DomainValidationException>(() => Catalog().SearchTripsAsync(
            new TripSearchQuery("cidade-sao-paulo", "cidade-curitiba", Today, TripSearchQuery.MaxPassengers + 1)));
    }

    [Fact]
    public async Task Informacao_de_embarque_traz_plataforma_portao_e_horario()
    {
        var option = (await Catalog().SearchTripsAsync(
            new TripSearchQuery("cidade-sao-paulo", "cidade-curitiba", Today, 1))).First();
        var boarding = await Catalog().GetBoardingInfoAsync(option.TripId);

        Assert.NotNull(boarding);
        Assert.False(string.IsNullOrWhiteSpace(boarding!.Status));
        Assert.Contains("Plataforma", boarding.Platform);
        Assert.Contains("Portao", boarding.Gate);
        Assert.True(boarding.BoardingStartsAt < option.Departure);
    }
}
