namespace ClickBusAcessivel.Domain.Entities;

/// <summary>Cidade atendida no modo de demonstracao.</summary>
public class City
{
    public string Id { get; set; } = "";
    public string Name { get; set; } = "";
    public string State { get; set; } = "";
    public string DisplayName => $"{Name}/{State}";
}
