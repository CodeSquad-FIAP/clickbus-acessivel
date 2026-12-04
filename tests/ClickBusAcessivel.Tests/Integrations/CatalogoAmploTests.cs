using ClickBusAcessivel.App.Data;
using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Xunit;

namespace ClickBusAcessivel.Tests.Integrations;

/// <summary>
/// Garante que a grade tem volume e variedade suficientes para a pessoa pesquisar por voz:
/// varias cidades, varias rotas, varias partidas por dia e classes de poltrona diferentes.
/// </summary>
public class CatalogoAmploTests : IDisposable
{
    private readonly SqliteConnection _conn;
    private readonly AppDbContext _db;
    // Relativo a hoje: o dominio recusa data passada (TripModels valida contra DateTime.Today),
    // entao uma data fixa apodrece. O seed gera a grade a partir deste dia, como antes.
    private static readonly DateTime Today = DateTime.Today;

    public CatalogoAmploTests()
    {
        _conn = new SqliteConnection("Filename=:memory:");
        _conn.Open();
        _db = new AppDbContext(new DbContextOptionsBuilder<AppDbContext>().UseSqlite(_conn).Options);
        _db.Database.EnsureCreated();
        DemoSchedule.EnsureSeededAsync(_db, Today).GetAwaiter().GetResult();
    }

    public void Dispose() { _db.Dispose(); _conn.Dispose(); }

    [Fact]
    public async Task Tem_muitas_cidades_empresas_e_rotas()
    {
        Assert.True(await _db.Cities.CountAsync() >= 50, "esperado pelo menos 50 cidades");
        Assert.True(await _db.Companies.CountAsync() >= 15, "esperado pelo menos 15 empresas");
        var rotas = await _db.Trips.Select(t => new { t.OriginCityId, t.DestinationCityId }).Distinct().CountAsync();
        Assert.True(rotas >= 100, $"esperado pelo menos 100 rotas, veio {rotas}");
    }

    [Fact]
    public async Task Cada_rota_tem_varias_partidas_por_dia_em_classes_diferentes()
    {
        var doDia = await _db.Trips.Where(t => t.Departure >= Today && t.Departure < Today.AddDays(1)).ToListAsync();
        var porRota = doDia.GroupBy(t => (t.OriginCityId, t.DestinationCityId)).ToList();
        Assert.All(porRota, g => Assert.True(g.Count() >= 5, $"rota {g.Key} com apenas {g.Count()} partidas"));
        Assert.Contains(doDia, t => t.ServiceClass == "Leito");
        Assert.Contains(doDia, t => t.ServiceClass == "Cama");
        Assert.Contains(doDia, t => t.ServiceClass == "Convencional");
    }

    [Fact]
    public async Task Preco_cresce_com_o_conforto_da_classe()
    {
        var rota = await _db.Trips.Where(t => t.OriginCityId == "cidade-sao-paulo" && t.DestinationCityId == "cidade-rio-de-janeiro"
                                           && t.Departure >= Today && t.Departure < Today.AddDays(1))
                                  .ToListAsync();
        decimal Preco(string classe) => rota.First(t => t.ServiceClass == classe).PriceBrl;
        Assert.True(Preco("Cama") > Preco("Leito"), "cama deveria custar mais que leito");
        Assert.True(Preco("Leito") > Preco("Semi-leito"), "leito deveria custar mais que semi-leito");
        Assert.True(Preco("Semi-leito") > Preco("Executivo") || Preco("Semi-leito") > Preco("Convencional"));
    }

    [Fact]
    public async Task Viagem_do_dia_seguinte_aparece_na_busca()
    {
        var amanha = Today.AddDays(1);
        var existe = await _db.Trips.AnyAsync(t => t.OriginCityId == "cidade-sao-paulo"
                                                && t.DestinationCityId == "cidade-belo-horizonte"
                                                && t.Departure >= amanha && t.Departure < amanha.AddDays(1));
        Assert.True(existe, "deveria existir viagem Sao Paulo -> Belo Horizonte no dia seguinte");
    }
}
