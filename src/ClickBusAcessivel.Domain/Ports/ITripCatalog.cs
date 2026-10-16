using ClickBusAcessivel.Domain.Models;

namespace ClickBusAcessivel.Domain.Ports;

/// <summary>
/// Porta de integracao com os servicos de viagens. O modo de demonstracao implementa esta porta com
/// dados sinteticos; uma integracao autorizada substitui a implementacao sem reescrever a aplicacao.
/// </summary>
public interface ITripCatalog
{
    /// <summary>"demonstracao" quando os dados sao sinteticos; "integracao-autorizada" quando vem de API oficial.</summary>
    string SourceKind { get; }

    Task<IReadOnlyList<TripOption>> SearchTripsAsync(TripSearchQuery query, CancellationToken ct = default);
    Task<TripDetails?> GetTripDetailsAsync(string tripId, CancellationToken ct = default);
    Task<BoardingSnapshot?> GetBoardingInfoAsync(string tripId, CancellationToken ct = default);
}
