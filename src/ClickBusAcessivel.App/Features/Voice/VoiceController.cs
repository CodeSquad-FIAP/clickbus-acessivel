using System.IdentityModel.Tokens.Jwt;
using System.Security.Claims;
using ClickBusAcessivel.App.Features.Auth;
using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Ports;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace ClickBusAcessivel.App.Features.Voice;

public sealed record ToolCallBody(string? Name, string? Arguments);

public sealed record InterpretarBody(string? Texto, string? Contexto);

[ApiController]
[Route("api/voice")]
[Authorize]
public class VoiceController : ControllerBase
{
    private readonly VoiceService _voice;
    private readonly AuthService _auth;
    private readonly ICerebroDeVoz _interpretador;
    private readonly ITranscritorDeVoz _transcritor;

    public VoiceController(VoiceService voice, AuthService auth, ICerebroDeVoz interpretador, ITranscritorDeVoz transcritor)
    {
        _voice = voice;
        _auth = auth;
        _interpretador = interpretador;
        _transcritor = transcritor;
    }

    /// <summary>
    /// Recebe o audio gravado no aparelho e devolve o texto (Whisper gratuito da Groq). Sem chave
    /// configurada, responde `disponivel: false` e o app segue usando o reconhecedor do proprio aparelho.
    /// </summary>
    [HttpPost("ouvir")]
    public async Task<ActionResult<object>> Ouvir(CancellationToken ct)
    {
        if (!_transcritor.Disponivel) return Ok(new { disponivel = false, texto = (string?)null });

        using var memoria = new MemoryStream();
        await Request.Body.CopyToAsync(memoria, ct);
        var audio = memoria.ToArray();
        if (audio.Length < 3200) return Ok(new { disponivel = true, texto = (string?)null });

        var texto = await _transcritor.TranscreverAsync(audio, Request.ContentType ?? "audio/wav", ct);
        return Ok(new { disponivel = true, texto });
    }

    /// <summary>
    /// Um turno da conversa SEM chave nenhuma: entende o pedido por regras, executa as ferramentas
    /// (busca, assentos, reserva, compra, bilhete, embarque) e devolve o que falar + o que a tela faz.
    /// O contexto volta no campo `contexto` e deve ser reenviado no proximo turno.
    /// </summary>
    [HttpPost("interpretar")]
    public async Task<ActionResult<object>> Interpretar([FromBody] InterpretarBody body, CancellationToken ct)
    {
        var user = await _auth.GetAsync(CurrentUserId(), ct);
        var contexto = ContextoDeVoz.Ler(body.Contexto);
        var resposta = await _interpretador.InterpretarAsync(user.Id, body.Texto ?? string.Empty, contexto, ct);
        return Ok(new
        {
            resposta.Fala,
            resposta.Acao,
            resposta.Ok,
            contexto = resposta.Contexto.Serializar(),
            origemId = resposta.Contexto.OrigemId,
            destinoId = resposta.Contexto.DestinoId,
            data = resposta.Contexto.Data,
            passageiros = resposta.Contexto.Passageiros,
            resposta.ViagemId,
            resposta.ReservaId,
            assentos = resposta.Assentos ?? resposta.Contexto.Assentos
        });
    }

    /// <summary>
    /// Devolve a credencial da sessao de voz. Em modo simulado nao ha chave nem chamada externa.
    /// </summary>
    [HttpPost("session")]
    public async Task<ActionResult<object>> Session(CancellationToken ct)
    {
        var user = await _auth.GetAsync(CurrentUserId(), ct);
        var credential = await _voice.CreateSessionAsync(user.Id, user.DisplayName, user.PreferShortAnswers, ct);
        return Ok(new
        {
            credential.Mode,
            simulated = credential.Mode == "simulado",
            credential.EphemeralKey,
            credential.ExpiresAt,
            credential.Model,
            credential.Voice,
            credential.Instructions,
            credential.CallsUrl,
            credential.Tools,
            credential.Disclaimer
        });
    }

    [HttpGet("status")]
    public ActionResult<object> Status() => Ok(new { mode = _voice.Mode, simulated = _voice.IsSimulated, cerebro = _interpretador.Nome, transcricao = _transcritor.Disponivel });

    /// <summary>
    /// Executa uma ferramenta pedida pela conversa. Toda validacao e autorizacao acontece aqui.
    /// </summary>
    [HttpPost("tool-calls")]
    public async Task<ActionResult<ToolCallResult>> ToolCall([FromBody] ToolCallBody body, CancellationToken ct)
    {
        var result = await _voice.ExecuteAsync(CurrentUserId(), new ToolCallRequest(body.Name ?? "", body.Arguments ?? "{}"), ct);
        if (result.Ok) return Ok(result);
        var status = result.ErrorCode switch
        {
            "confirmacao_obrigatoria" => StatusCodes.Status428PreconditionRequired,
            "nao_encontrado" => StatusCodes.Status404NotFound,
            "ferramenta_desconhecida" => StatusCodes.Status400BadRequest,
            _ => StatusCodes.Status400BadRequest
        };
        return StatusCode(status, result);
    }

    private string CurrentUserId()
    {
        var id = User.FindFirstValue(ClaimTypes.NameIdentifier) ?? User.FindFirstValue("sub");
        if (string.IsNullOrWhiteSpace(id)) throw new EntityNotFoundException("Sessao nao encontrada. Entre novamente.");
        return id;
    }
}
