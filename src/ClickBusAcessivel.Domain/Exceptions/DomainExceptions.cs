namespace ClickBusAcessivel.Domain.Exceptions;

/// <summary>Entrada invalida do ponto de vista do dominio (mensagens curtas, em pt-BR, prontas para leitura em voz).</summary>
public class DomainValidationException : Exception
{
    public DomainValidationException(string message) : base(message) { }
}

/// <summary>Acao com efeito (compra, alteracao, cancelamento) sem confirmacao explicita e inequivoca.</summary>
public class ConfirmationRequiredException : Exception
{
    public ConfirmationRequiredException(string message) : base(message) { }
}

public class EntityNotFoundException : Exception
{
    public EntityNotFoundException(string message) : base(message) { }
}
