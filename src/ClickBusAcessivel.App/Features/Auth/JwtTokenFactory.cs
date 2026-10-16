using System.IdentityModel.Tokens.Jwt;
using System.Security.Claims;
using ClickBusAcessivel.Domain.Entities;
using Microsoft.IdentityModel.Tokens;

namespace ClickBusAcessivel.App.Features.Auth;

/// <summary>Emissao do token de sessao (Fase 5-03: autenticacao Bearer/JWT).</summary>
public class JwtTokenFactory
{
    private readonly byte[] _key;
    private readonly int _minutes;

    public JwtTokenFactory(byte[] key, bool usingGeneratedDevKey, int minutes)
    {
        _key = key;
        UsingGeneratedDevKey = usingGeneratedDevKey;
        _minutes = minutes > 0 ? minutes : 480;
    }

    public bool UsingGeneratedDevKey { get; }

    public (string Token, DateTime ExpiresAt) Create(AppUser user)
    {
        var expires = DateTime.UtcNow.AddMinutes(_minutes);
        var claims = new[]
        {
            new Claim(JwtRegisteredClaimNames.Sub, user.Id),
            new Claim(JwtRegisteredClaimNames.Email, user.Email),
            new Claim("name", user.DisplayName),
            new Claim(JwtRegisteredClaimNames.Jti, Guid.NewGuid().ToString("N"))
        };
        var token = new JwtSecurityToken(JwtSetup.Issuer, JwtSetup.Issuer, claims, expires: expires,
            signingCredentials: new SigningCredentials(new SymmetricSecurityKey(_key), SecurityAlgorithms.HmacSha256));
        return (new JwtSecurityTokenHandler().WriteToken(token), expires);
    }
}
