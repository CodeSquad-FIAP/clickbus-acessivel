using System.IdentityModel.Tokens.Jwt;
using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.App.Features.Auth;
using ClickBusAcessivel.App.Features.Bookings;
using ClickBusAcessivel.App.Features.Shared;
using ClickBusAcessivel.App.Features.Trips;
using ClickBusAcessivel.App.Features.Voice;
using ClickBusAcessivel.App.Infrastructure;
using ClickBusAcessivel.App.Integrations;
using ClickBusAcessivel.Domain.Ports;
using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.EntityFrameworkCore;

// Mantem "sub" como veio no token (sem remapear para ClaimTypes.NameIdentifier).
JwtSecurityTokenHandler.DefaultMapInboundClaims = false;

// .env primeiro: chaves ficam fora do repositorio e nenhuma versao e publicada.
EnvFile.Carregar();

var builder = WebApplication.CreateBuilder(args);

// MVC para a interface (Fase 3-10: Controllers + Views + Layout + Bootstrap).
builder.Services.AddControllersWithViews();

// Sessao por token JWT (Fase 5-03). A chave vem de configuracao/variavel de ambiente (Jwt:Key ou JWT__KEY);
// sem chave configurada, uma chave efemera de desenvolvimento e gerada em memoria — nunca versionada.
var (jwtKey, jwtGenerated) = JwtSetup.ResolveKey(builder.Configuration);
builder.Services.AddSingleton(new JwtTokenFactory(jwtKey, jwtGenerated, JwtSetup.Minutes(builder.Configuration)));
builder.Services.AddAuthentication(JwtBearerDefaults.AuthenticationScheme)
    .AddJwtBearer(o => o.TokenValidationParameters = JwtSetup.ValidationParameters(jwtKey));
builder.Services.AddAuthorization();

// Persistencia (Fases 4-03/4-04: EF Core + Injeccao de Dependencia). SQLite por padrao: demo reproduzivel
// sem servidor de banco; trocar de provider e uma linha neste registro.
var dbFile = Path.Combine(builder.Environment.ContentRootPath, "App_Data", "clickbus-demo.db");
Directory.CreateDirectory(Path.GetDirectoryName(dbFile)!);
builder.Services.AddDbContext<AppDbContext>(o =>
    o.UseSqlite(builder.Configuration.GetConnectionString("Default") is { Length: > 0 } cs ? cs : $"Data Source={dbFile}"));

// Portas -> adaptadores (o modo demonstracao implementa as portas com dados sinteticos).
builder.Services.AddScoped<ITripCatalog, DemoTripCatalog>();
builder.Services.AddScoped<TripSearchService>();
builder.Services.AddScoped<AuthService>();
builder.Services.AddScoped<BookingService>();

// Voz: com GEMINI_API_KEY (gratuito, Google AI Studio) o servidor emite um token efemero do
// Gemini Live e o aparelho conecta por WebSocket; com OPENAI_API_KEY, usa a Realtime API (paga).
// Sem nenhuma chave, roda no modo SIMULADO (demonstracao e testes sem chave).
// A chave padrao nunca vai para o frontend.
builder.Services.AddHttpClient();
builder.Services.AddSingleton<IVoiceSessionProvider>(sp =>
{
    var config = sp.GetRequiredService<IConfiguration>();
    // Preferencia: Gemini Live (gratuito) > OpenAI Realtime (pago) > modo simulado (sem chave nenhuma).
    var gemini = config["GoogleAi:ApiKey"] ?? Environment.GetEnvironmentVariable("GEMINI_API_KEY");
    if (!string.IsNullOrWhiteSpace(gemini))
        return new GeminiLiveVoiceProvider(
            sp.GetRequiredService<IHttpClientFactory>(), gemini!, sp.GetRequiredService<ILogger<GeminiLiveVoiceProvider>>());

    var key = config["OpenAI:ApiKey"] ?? Environment.GetEnvironmentVariable("OPENAI_API_KEY");
    return string.IsNullOrWhiteSpace(key)
        ? new MockVoiceSessionProvider()
        : new OpenAiRealtimeVoiceProvider(
            sp.GetRequiredService<IHttpClientFactory>(), key!, sp.GetRequiredService<ILogger<OpenAiRealtimeVoiceProvider>>());
});
builder.Services.AddScoped<VoiceService>();
// Interpretador local (sem chave): faz a conversa funcionar em qualquer aparelho.
builder.Services.AddScoped<InterpretadorDeVoz>();

var app = builder.Build();

if (jwtGenerated)
    app.Logger.LogWarning("Jwt:Key nao configurada: usando chave efemera de desenvolvimento (sessoes caem ao reiniciar).");

// O handler de excecao fica por FORA e o middleware de dominio por DENTRO: assim os erros esperados
// (validacao, confirmacao obrigatoria, nao encontrado) viram 400/428/404 em pt-BR e o resto cai na pagina de erro.
if (!app.Environment.IsDevelopment())
{
    app.UseExceptionHandler("/Home/Error");
    app.UseHsts();
}
app.UseMiddleware<DomainExceptionMiddleware>();

app.UseStaticFiles();
app.UseRouting();
app.UseAuthentication();
app.UseAuthorization();

app.MapControllerRoute(name: "default", pattern: "{controller=Home}/{action=Index}/{id?}");
app.MapControllers();

using (var scope = app.Services.CreateScope())
{
    var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
    db.Database.EnsureCreated();
    await DemoSchedule.EnsureSeededAsync(db, DateTime.UtcNow);
}

app.Run();

/// <summary>Exposto para testes de integracao com WebApplicationFactory.</summary>
public partial class Program { }
