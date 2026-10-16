namespace ClickBusAcessivel.App.Features.Voice;

/// <summary>
/// Quem entende a fala e decide o que fazer. Duas implementacoes, mesmo contrato e mesmas ferramentas:
///  - InterpretadorDeVoz: por regras, sem chave, sempre disponivel (padrao);
///  - CerebroDeModelo: um modelo gratuito compativel com a API da OpenAI (Groq/OpenRouter/Ollama),
///    que entende qualquer jeito de falar. Entra em cena so quando existe chave configurada.
/// </summary>
public interface ICerebroDeVoz
{
    /// <summary>Nome curto do cerebro em uso (aparece no status da voz).</summary>
    string Nome { get; }

    Task<RespostaDeVoz> InterpretarAsync(string userId, string texto, ContextoDeVoz contexto, CancellationToken ct = default);
}
