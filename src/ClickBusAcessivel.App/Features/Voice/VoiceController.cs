using System.IdentityModel.Tokens.Jwt;
using System.Security.Claims;
using ClickBusAcessivel.App.Features.Auth;
using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Ports;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace ClickBusAcessivel.App.Features.Voice;

public sealed record ToolCallBody(string? Name, string? Arguments);

[ApiController]
[Route("api/voice")]
[Authorize]
public class VoiceController : ControllerBase
{
    private readonly VoiceService _voice;
    private readonly AuthService _auth;

    public VoiceController(VoiceService voice, AuthService auth)
    {
        _voice = voice;
        _auth = auth;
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
    public ActionResult<object> Status() => Ok(new { mode = _voice.Mode, simulated = _voice.IsSimulated });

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
