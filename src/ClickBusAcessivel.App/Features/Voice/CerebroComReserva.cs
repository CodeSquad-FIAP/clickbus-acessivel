namespace ClickBusAcessivel.App.Features.Voice;

/// <summary>
/// Usa o modelo (Groq/OpenRouter/Ollama) quando ha chave e ele responde; se a chave estiver errada,
/// sem internet ou o servico fora, a conversa NAO morre: cai nas regras locais, que funcionam sempre.
/// </summary>
public class CerebroComReserva : ICerebroDeVoz
{
    private readonly ICerebroDeVoz _principal;
    private readonly ICerebroDeVoz _reserva;
    private readonly ILogger<CerebroComReserva> _log;

    public CerebroComReserva(ICerebroDeVoz principal, ICerebroDeVoz reserva, ILogger<CerebroComReserva> log)
    {
        _principal = principal;
        _reserva = reserva;
        _log = log;
    }

    public string Nome => $"{_principal.Nome}+{_reserva.Nome}";

    public async Task<RespostaDeVoz> InterpretarAsync(string userId, string texto, ContextoDeVoz contexto, CancellationToken ct = default)
    {
        try
        {
            return await _principal.InterpretarAsync(userId, texto, contexto, ct);
        }
        catch (Exception erro)
        {
            _log.LogWarning(erro, "Cerebro de modelo indisponivel; seguindo com o interpretador por regras.");
            return await _reserva.InterpretarAsync(userId, texto, contexto, ct);
        }
    }
}
