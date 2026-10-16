using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Models;
using Xunit;

namespace ClickBusAcessivel.Tests.Domain;

/// <summary>Validacao de entrada (Fase 4-06) com casos de limite e negativos (Fase 4-11).</summary>
public class TripSearchQueryTests
{
    private static TripSearchQuery Valid() =>
        new("cidade-sao-paulo", "cidade-rio-de-janeiro", DateTime.Today.AddDays(1), 1);

    [Fact]
    public void Consulta_valida_nao_lanca()
    {
        Valid().Validate();
    }

    [Theory]
    [InlineData("", "cidade-rio-de-janeiro", "origem")]
    [InlineData("cidade-sao-paulo", "", "destino")]
    public void Origem_ou_destino_vazio_e_recusado(string origem, string destino, string _)
    {
        var q = new TripSearchQuery(origem, destino, DateTime.Today.AddDays(1), 1);
        var ex = Assert.Throws<DomainValidationException>(() => q.Validate());
        Assert.False(string.IsNullOrWhiteSpace(ex.Message));
    }

    [Fact]
    public void Origem_igual_ao_destino_e_recusada()
    {
        var q = new TripSearchQuery("cidade-sao-paulo", "cidade-sao-paulo", DateTime.Today.AddDays(1), 1);
        Assert.Throws<DomainValidationException>(() => q.Validate());
    }

    [Fact]
    public void Data_no_passado_e_recusada()
    {
        var q = new TripSearchQuery("cidade-sao-paulo", "cidade-rio-de-janeiro", DateTime.Today.AddDays(-1), 1);
        Assert.Throws<DomainValidationException>(() => q.Validate());
    }

    [Fact]
    public void Data_muito_distante_e_recusada()
    {
        var q = new TripSearchQuery("cidade-sao-paulo", "cidade-rio-de-janeiro",
            DateTime.Today.AddDays(TripSearchQuery.MaxAdvanceDays + 1), 1);
        Assert.Throws<DomainValidationException>(() => q.Validate());
    }

    [Theory]
    [InlineData(0)]
    [InlineData(-3)]
    public void Passageiros_abaixo_do_minimo_e_recusado(int passageiros)
    {
        var q = new TripSearchQuery("cidade-sao-paulo", "cidade-rio-de-janeiro", DateTime.Today.AddDays(1), passageiros);
        Assert.Throws<DomainValidationException>(() => q.Validate());
    }

    [Fact]
    public void Limite_superior_de_passageiros_e_recusado()
    {
        var q = new TripSearchQuery("cidade-sao-paulo", "cidade-rio-de-janeiro",
            DateTime.Today.AddDays(1), TripSearchQuery.MaxPassengers + 1);
        Assert.Throws<DomainValidationException>(() => q.Validate());
    }

    [Fact]
    public void Limite_exato_de_passageiros_e_aceito()
    {
        var q = new TripSearchQuery("cidade-sao-paulo", "cidade-rio-de-janeiro",
            DateTime.Today.AddDays(1), TripSearchQuery.MaxPassengers);
        q.Validate();
    }
}
