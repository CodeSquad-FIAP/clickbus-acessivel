using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.Domain.Entities;
using ClickBusAcessivel.Domain.Exceptions;
using Microsoft.EntityFrameworkCore;

namespace ClickBusAcessivel.App.Features.Auth;

public sealed record UserDto(string Id, string Email, string DisplayName,
    bool PreferShortAnswers, bool SpeakResponsesAloud, string PreferredChannel);

public sealed record AuthResult(string Token, DateTime ExpiresAt, UserDto User);

public class AuthService
{
    private readonly AppDbContext _db;
    private readonly JwtTokenFactory _jwt;

    public AuthService(AppDbContext db, JwtTokenFactory jwt)
    {
        _db = db;
        _jwt = jwt;
    }

    public static string NormalizeEmail(string? email) => (email ?? "").Trim().ToLowerInvariant();

    public static bool LooksLikeEmail(string email)
    {
        var at = email.IndexOf('@');
        return at > 0 && at < email.Length - 3 && email.IndexOf('.', at) > at + 1 && !email.Contains(' ');
    }

    public async Task<AuthResult> RegisterAsync(string? email, string? displayName, string? password, CancellationToken ct = default)
    {
        var normalized = NormalizeEmail(email);
        if (!LooksLikeEmail(normalized)) throw new DomainValidationException("Informe um e-mail valido, por exemplo nome@exemplo.com.");
        if (string.IsNullOrWhiteSpace(displayName)) throw new DomainValidationException("Informe como voce quer ser chamado.");
        if ((password ?? "").Length < 8) throw new DomainValidationException("A senha precisa ter pelo menos 8 caracteres.");
        if (await _db.Users.AnyAsync(u => u.Email == normalized, ct))
            throw new DomainValidationException("Ja existe uma conta com esse e-mail.");

        var user = new AppUser
        {
            Id = Guid.NewGuid().ToString("N"),
            Email = normalized,
            DisplayName = displayName.Trim(),
            PasswordHash = PasswordHasher.Hash(password!)
        };
        _db.Users.Add(user);
        await _db.SaveChangesAsync(ct);
        return Build(user);
    }

    public async Task<AuthResult> LoginAsync(string? email, string? password, CancellationToken ct = default)
    {
        var normalized = NormalizeEmail(email);
        var user = await _db.Users.FirstOrDefaultAsync(u => u.Email == normalized, ct);
        // Mensagem unica para usuario inexistente e senha errada: nao revela quais e-mails existem.
        if (user is null || !PasswordHasher.Verify(password ?? "", user.PasswordHash))
            throw new DomainValidationException("E-mail ou senha incorretos.");

        return Build(user);
    }

    public async Task<UserDto> GetAsync(string userId, CancellationToken ct = default)
    {
        var user = await _db.Users.FirstOrDefaultAsync(u => u.Id == userId, ct)
            ?? throw new EntityNotFoundException("Sessao nao encontrada. Entre novamente.");
        return Map(user);
    }

    public async Task<UserDto> UpdatePreferencesAsync(string userId, bool? preferShortAnswers, bool? speakResponsesAloud, string? preferredChannel, CancellationToken ct = default)
    {
        var user = await _db.Users.FirstOrDefaultAsync(u => u.Id == userId, ct)
            ?? throw new EntityNotFoundException("Sessao nao encontrada. Entre novamente.");

        if (preferShortAnswers.HasValue) user.PreferShortAnswers = preferShortAnswers.Value;
        if (speakResponsesAloud.HasValue) user.SpeakResponsesAloud = speakResponsesAloud.Value;
        if (!string.IsNullOrWhiteSpace(preferredChannel))
        {
            var channel = preferredChannel.Trim().ToLowerInvariant();
            if (channel != "voz" && channel != "texto")
                throw new DomainValidationException("A preferencia de interacao deve ser \"voz\" ou \"texto\".");
            user.PreferredChannel = channel;
        }
        await _db.SaveChangesAsync(ct);
        return Map(user);
    }

    private AuthResult Build(AppUser user)
    {
        var (token, expires) = _jwt.Create(user);
        return new AuthResult(token, expires, Map(user));
    }

    private static UserDto Map(AppUser u) => new(u.Id, u.Email, u.DisplayName, u.PreferShortAnswers, u.SpeakResponsesAloud, u.PreferredChannel);
}
