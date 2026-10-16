using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Services;
using Xunit;

namespace ClickBusAcessivel.Tests.Domain;

/// <summary>Acoes com efeito exigem "sim, confirmo" explicito (regra do briefing).</summary>
public class ConfirmationPolicyTests
{
    [Theory]
    [InlineData("sim, confirmo")]
    [InlineData("Sim Confirmo!")]
    [InlineData("confirmo")]
    [InlineData("pode confirmar")]
    [InlineData("CONFIRMO")]
    public void Confirmacao_explicita_e_aceita(string fala)
    {
        Assert.True(ConfirmationPolicy.IsExplicitConfirmation(fala));
        ConfirmationPolicy.RequireExplicitConfirmation(fala, "comprar a passagem");
    }

    [Theory]
    [InlineData("ta")]
    [InlineData("tá")]
    [InlineData("ok")]
    [InlineData("okay")]
    [InlineData("beleza")]
    [InlineData("sim")]
    [InlineData("uhum")]
    public void Resposta_generica_NAO_autoriza(string fala)
    {
        Assert.False(ConfirmationPolicy.IsExplicitConfirmation(fala));
        Assert.True(ConfirmationPolicy.IsAmbiguous(fala));
        var ex = Assert.Throws<ConfirmationRequiredException>(
            () => ConfirmationPolicy.RequireExplicitConfirmation(fala, "comprar a passagem"));
        Assert.Contains("sim, confirmo", ex.Message, StringComparison.OrdinalIgnoreCase);
    }

    [Theory]
    [InlineData("")]
    [InlineData("   ")]
    [InlineData(null)]
    public void Silencio_nao_autoriza(string? fala)
    {
        Assert.Throws<ConfirmationRequiredException>(
            () => ConfirmationPolicy.RequireExplicitConfirmation(fala, "cancelar a reserva"));
    }

    [Fact]
    public void Fala_desconexa_nao_autoriza()
    {
        Assert.Throws<ConfirmationRequiredException>(
            () => ConfirmationPolicy.RequireExplicitConfirmation("me fala das outras viagens", "comprar a passagem"));
    }

    [Fact]
    public void Normalizacao_remove_acento_e_pontuacao()
    {
        Assert.Equal("sim confirmo", ConfirmationPolicy.Normalize("  SIM, confirmo!! "));
    }
}
