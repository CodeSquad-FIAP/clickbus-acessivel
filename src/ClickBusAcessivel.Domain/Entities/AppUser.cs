namespace ClickBusAcessivel.Domain.Entities;

/// <summary>Usuario do prototipo. Preferencias de acessibilidade ficam no proprio perfil.</summary>
public class AppUser
{
    public string Id { get; set; } = "";
    public string Email { get; set; } = "";
    public string DisplayName { get; set; } = "";
    public string PasswordHash { get; set; } = "";
    public bool PreferShortAnswers { get; set; }
    public bool SpeakResponsesAloud { get; set; } = true;
    public string PreferredChannel { get; set; } = "voz";
}
