using ClickBusAcessivel.Domain.Entities;
using ClickBusAcessivel.Domain.Exceptions;

namespace ClickBusAcessivel.Domain.Services;

public sealed record RefundQuote(decimal FeeRate, decimal FeeBrl, decimal RefundBrl, string Explanation);

/// <summary>
/// Regras simuladas de remarcacao e cancelamento. Nada aqui representa a politica comercial real da ClickBus:
/// os percentuais existem para demonstrar o fluxo "apresentar condicoes ANTES de confirmar".
/// </summary>
public static class BookingPolicy
{
    public const decimal FeeAbove24h = 0.05m;
    public const decimal FeeWithin24h = 0.50m;
    public const decimal FeeUnder2h = 1.00m;
    public const int MaxChangesPerBooking = 1;
    public const int ChangeCutoffMinutes = 30;

    public static RefundQuote QuoteCancellation(DateTime departure, DateTime now, decimal paidBrl)
    {
        var hours = (departure - now).TotalHours;
        decimal rate;
        string why;
        if (hours >= 24) { rate = FeeAbove24h; why = "Faltam mais de 24 horas para o embarque: taxa simulada de 5%."; }
        else if (hours >= 2) { rate = FeeWithin24h; why = "Faltam menos de 24 horas para o embarque: taxa simulada de 50%."; }
        else { rate = FeeUnder2h; why = "Faltam menos de 2 horas para o embarque: sem reembolso nesta demonstracao."; }

        var fee = Math.Round(paidBrl * rate, 2);
        return new RefundQuote(rate, fee, paidBrl - fee, why);
    }

    public static void EnsureCanChange(Booking booking, DateTime departure, DateTime now)
    {
        if (booking.Status != BookingStatus.Confirmed)
            throw new DomainValidationException("So uma viagem confirmada pode ser remarcada.");
        if (departure <= now)
            throw new DomainValidationException("Essa viagem ja partiu e nao pode ser remarcada.");
        if (now > departure.AddMinutes(-ChangeCutoffMinutes))
            throw new DomainValidationException($"Faltam menos de {ChangeCutoffMinutes} minutos para o embarque: remarcacao indisponivel.");
        if (booking.ChangeCount >= MaxChangesPerBooking)
            throw new DomainValidationException("Esta reserva ja foi remarcada uma vez neste prototipo.");
    }

    public static void EnsureCanCancel(Booking booking, DateTime departure, DateTime now)
    {
        if (booking.Status != BookingStatus.Confirmed)
            throw new DomainValidationException("So uma viagem confirmada pode ser cancelada.");
        if (departure <= now)
            throw new DomainValidationException("Essa viagem ja partiu: o cancelamento nao esta disponivel.");
    }
}
