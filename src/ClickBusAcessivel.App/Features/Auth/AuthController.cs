using System.IdentityModel.Tokens.Jwt;
using System.Security.Claims;
using ClickBusAcessivel.Domain.Exceptions;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace ClickBusAcessivel.App.Features.Auth;

public sealed record RegisterRequest(string? Email, string? DisplayName, string? Password);
public sealed record LoginRequest(string? Email, string? Password);
public sealed record PreferencesRequest(bool? PreferShortAnswers, bool? SpeakResponsesAloud, string? PreferredChannel);

[ApiController]
[Route("api/auth")]
public class AuthController : ControllerBase
{
    private readonly AuthService _auth;

    public AuthController(AuthService auth) => _auth = auth;

    [HttpPost("register")]
    public async Task<ActionResult<AuthResult>> Register([FromBody] RegisterRequest request, CancellationToken ct)
        => Ok(await _auth.RegisterAsync(request.Email, request.DisplayName, request.Password, ct));

    [HttpPost("login")]
    public async Task<ActionResult<AuthResult>> Login([FromBody] LoginRequest request, CancellationToken ct)
        => Ok(await _auth.LoginAsync(request.Email, request.Password, ct));

    [Authorize]
    [HttpGet("me")]
    public async Task<ActionResult<UserDto>> Me(CancellationToken ct) => Ok(await _auth.GetAsync(CurrentUserId(), ct));

    [Authorize]
    [HttpPut("preferences")]
    public async Task<ActionResult<UserDto>> Preferences([FromBody] PreferencesRequest request, CancellationToken ct)
        => Ok(await _auth.UpdatePreferencesAsync(CurrentUserId(), request.PreferShortAnswers, request.SpeakResponsesAloud, request.PreferredChannel, ct));

    /// <summary>Sessao JWT e sem estado: o cliente descarta o token. Endpoint existe para o fluxo ser explicito.</summary>
    [Authorize]
    [HttpPost("logout")]
    public ActionResult Logout() => Ok(new { message = "Sessao encerrada neste dispositivo." });

    private string CurrentUserId()
    {
        var id = User.FindFirstValue(ClaimTypes.NameIdentifier)
                 ?? User.FindFirstValue(JwtRegisteredClaimNames.Sub)
                 ?? User.FindFirstValue("sub");
        if (string.IsNullOrWhiteSpace(id))
            throw new EntityNotFoundException("Sessao nao encontrada. Entre novamente.");
        return id;
    }
}
