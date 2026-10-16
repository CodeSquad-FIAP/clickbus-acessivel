namespace ClickBusAcessivel.App.Infrastructure;

/// <summary>
/// Le o arquivo .env (se existir) e injeta os valores em variaveis de ambiente. Serve para a chave
/// gratuita do Gemini (GEMINI_API_KEY) e a da OpenAI (OPENAI_API_KEY) ficarem FORA do repositorio:
/// o arquivo .env nao e versionado, e uma variavel de ambiente ja definida tem prioridade sobre ele.
/// </summary>
public static class EnvFile
{
    public static void Carregar(string? inicio = null)
    {
        var pasta = new DirectoryInfo(inicio ?? Directory.GetCurrentDirectory());
        for (var nivel = 0; nivel < 5 && pasta is not null; nivel++, pasta = pasta.Parent)
        {
            var caminho = Path.Combine(pasta.FullName, ".env");
            if (!File.Exists(caminho)) continue;
            Aplicar(caminho);
            return;
        }
    }

    private static void Aplicar(string caminho)
    {
        foreach (var linha in File.ReadAllLines(caminho))
        {
            var texto = linha.Trim();
            if (texto.Length == 0 || texto.StartsWith('#')) continue;
            var igual = texto.IndexOf('=');
            if (igual <= 0) continue;
            var chave = texto[..igual].Trim();
            var valor = texto[(igual + 1)..].Trim().Trim('"').Trim('\'');
            if (chave.Length == 0 || valor.Length == 0) continue;
            if (string.IsNullOrEmpty(Environment.GetEnvironmentVariable(chave)))
                Environment.SetEnvironmentVariable(chave, valor);
        }
    }
}
