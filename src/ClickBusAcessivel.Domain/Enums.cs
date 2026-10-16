namespace ClickBusAcessivel.Domain;

/// <summary>Situacao de uma reserva. Draft = carrinho sem cobranca (nao gera transacao).</summary>
public enum BookingStatus { Draft = 0, Confirmed = 1, Cancelled = 2 }
