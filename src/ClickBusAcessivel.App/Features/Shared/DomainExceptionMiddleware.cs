using ClickBusAcessivel.Domain.Exceptions;
using Microsoft.AspNetCore.Mvc;

namespace ClickBusAcessivel.App.Features.Shared;

/// <summary>
/// Converte excecoes do dominio em respostas RFC 7807 com mensagem curta em pt-BR, pronta para ser lida em voz.
/// Estados de erro previstos: validacao (400), confirmacao obrigatoria (428), nao encontrado (404).
/// </summary>
public class DomainExceptionMiddleware
{
    private readonly RequestDelegate _next;
    private readonly ILogger<DomainExceptionMiddleware> _log;

    public DomainExceptionMiddleware(RequestDelegate next, ILogger<DomainExceptionMiddleware> log)
    {
        _next = next;
        _log = log;
    }

    public async Task InvokeAsync(HttpContext context)
    {
        try
        {
            await _next(context);
        }
        catch (DomainValidationException ex)
        {
            await WriteAsync(context, StatusCodes.Status400BadRequest, "validacao", "Nao foi possivel continuar", ex.Message);
        }
        catch (ConfirmationRequiredException ex)
        {
            await WriteAsync(context, StatusCodes.Status428PreconditionRequired, "confirmacao_obrigatoria", "Confirmacao necessaria", ex.Message);
        }
        catch (EntityNotFoundException ex)
        {
            await WriteAsync(context, StatusCodes.Status404NotFound, "nao_encontrado", "Nao encontrado", ex.Message);
        }
    }

    private async Task WriteAsync(HttpContext context, int status, string code, string title, string detail)
    {
        if (context.Response.HasStarted) return;
        context.Response.Clear();
        context.Response.StatusCode = status;
        context.Response.ContentType = "application/problem+json";
        var problem = new ProblemDetails { Status = status, Title = title, Detail = detail };
        problem.Extensions["code"] = code;
        await context.Response.WriteAsJsonAsync(problem);
    }
}
