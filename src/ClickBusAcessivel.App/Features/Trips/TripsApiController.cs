using System.Globalization;
using ClickBusAcessivel.App.Data;
using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Ports;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;

namespace ClickBusAcessivel.App.Features.Trips;

/// <summary>API REST do dominio de viagens (Fase 5-03). O front consome os mesmos casos de uso da conversa.</summary>
[ApiController]
[Route("api/trips")]
public class TripsApiController : ControllerBase
{
    private readonly TripSearchService _trips;
    private readonly AppDbContext _db;
    private readonly ITripCatalog _catalog;

    public TripsApiController(TripSearchService trips, AppDbContext db, ITripCatalog catalog)
    {
        _trips = trips;
        _db = db;
        _catalog = catalog;
    }

    [HttpGet("search")]
    public async Task<ActionResult<TripSearchResponse>> Search(
        [FromQuery] string? origin, [FromQuery] string? destination,
        [FromQuery] string? date, [FromQuery] int passengers = 1, CancellationToken ct = default)
    {
        if (!DateOnly.TryParseExact(date ?? "", "yyyy-MM-dd", CultureInfo.InvariantCulture, DateTimeStyles.None, out var parsed))
            throw new DomainValidationException("Data invalida. Use o formato AAAA-MM-DD.");

        return Ok(await _trips.SearchAsync(origin ?? "", destination ?? "", parsed, passengers, ct));
    }

    [HttpGet("{tripId}")]
    public async Task<ActionResult<TripDetailsDto>> Details(string tripId, CancellationToken ct = default)
        => Ok(await _trips.GetDetailsAsync(tripId, ct));

    /// <summary>Informacao de embarque (experiencia phygital) — simulada e rotulada como tal.</summary>
    [HttpGet("{tripId}/boarding")]
    public async Task<ActionResult<BoardingInfoDto>> Boarding(string tripId, CancellationToken ct = default)
        => Ok(await _trips.GetBoardingAsync(tripId, ct));

    [HttpGet("cities")]
    public async Task<ActionResult<IReadOnlyList<CityDto>>> Cities(CancellationToken ct = default)
        => Ok(await _db.Cities.OrderBy(c => c.Name)
            .Select(c => new CityDto(c.Id, c.Name, c.State, c.Name + "/" + c.State))
            .ToListAsync(ct));
}
