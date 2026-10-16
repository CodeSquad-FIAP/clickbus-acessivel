using System.IdentityModel.Tokens.Jwt;
using System.Security.Cryptography;
using System.Text;
using Microsoft.IdentityModel.Tokens;

namespace ClickBusAcessivel.App.Features.Auth;

/// <summary>Configuracao do token de sessao. Nunca imprime nem registra a chave.</summary>
public static class JwtSetup
{
    public const string Issuer = "clickbus-acessivel-demo";

    public static (byte[] Key, bool Generated) ResolveKey(IConfiguration config)
    {
        var configured = config["Jwt:Key"] ?? Environment.GetEnvironmentVariable("JWT__KEY");
        if (!string.IsNullOrWhiteSpace(configured) && configured.Length >= 32)
            return (Encoding.UTF8.GetBytes(configured), false);
        return (RandomNumberGenerator.GetBytes(48), true);
    }

    public static int Minutes(IConfiguration config)
        => int.TryParse(config["Jwt:ExpiresMinutes"], out var m) && m > 0 ? m : 480;

    public static TokenValidationParameters ValidationParameters(byte[] key) => new()
    {
        ValidateIssuer = true, ValidIssuer = Issuer,
        ValidateAudience = true, ValidAudience = Issuer,
        ValidateIssuerSigningKey = true,
        IssuerSigningKey = new SymmetricSecurityKey(key),
        ValidateLifetime = true,
        ClockSkew = TimeSpan.FromSeconds(30),
        NameClaimType = "name",
        RoleClaimType = "role"
    };
}
