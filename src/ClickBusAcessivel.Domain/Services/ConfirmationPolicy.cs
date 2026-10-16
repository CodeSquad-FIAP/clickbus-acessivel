using System.Globalization;
using System.Text;
using ClickBusAcessivel.Domain.Exceptions;

namespace ClickBusAcessivel.Domain.Services;

/// <summary>
/// Regra de confirmacao para acoes com efeito (compra, alteracao, cancelamento).
/// Uma resposta generica ("ta", "ok", silencio) NUNCA autoriza a operacao.
/// </summary>
public static class ConfirmationPolicy
{
    private static readonly string[] ExplicitYes =
    {
        "sim confirmo", "confirmo", "pode confirmar", "sim pode confirmar", "quero confirmar",
        "isso confirmo", "confirmado", "sim quero confirmar"
    };

    private static readonly string[] Ambiguous =
    {
        "sim", "ta", "ok", "okay", "beleza", "certo", "pode", "pode ser", "uhum", "aham", "blz",
        "entendi", "ja", "valeu", "obrigado", "obrigada"
    };

    public static string Normalize(string? utterance)
    {
        if (string.IsNullOrWhiteSpace(utterance)) return "";
        var decomposed = utterance.Trim().ToLowerInvariant().Normalize(NormalizationForm.FormD);
        var sb = new StringBuilder(decomposed.Length);
        foreach (var ch in decomposed)
        {
            if (CharUnicodeInfo.GetUnicodeCategory(ch) != UnicodeCategory.NonSpacingMark)
                sb.Append(char.IsLetterOrDigit(ch) || ch == ' ' ? ch : ' ');
        }
        return string.Join(' ', sb.ToString().Split(' ', StringSplitOptions.RemoveEmptyEntries));
    }

    public static bool IsExplicitConfirmation(string? utterance)
        => ExplicitYes.Contains(Normalize(utterance));

    public static bool IsAmbiguous(string? utterance)
        => Ambiguous.Contains(Normalize(utterance));

    /// <summary>Lanca quando nao ha confirmacao explicita. A mensagem orienta a pessoa sem executar a acao.</summary>
    public static void RequireExplicitConfirmation(string? utterance, string operationLabel)
    {
        var normalized = Normalize(utterance);
        if (string.IsNullOrEmpty(normalized))
            throw new ConfirmationRequiredException($"Para {operationLabel} eu preciso da sua confirmacao. Diga: sim, confirmo.");
        if (IsAmbiguous(normalized))
            throw new ConfirmationRequiredException($"Entendi um \"sim\" generico. Para {operationLabel} eu preciso de um \"sim, confirmo\". Pode confirmar?");
        if (!IsExplicitConfirmation(normalized))
            throw new ConfirmationRequiredException($"Nao entendi a confirmacao para {operationLabel}. Diga: sim, confirmo.");
    }
}
