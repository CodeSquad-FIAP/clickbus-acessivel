using System.IdentityModel.Tokens.Jwt;
using System.Security.Claims;
using ClickBusAcessivel.Domain.Exceptions;
using ClickBusAcessivel.Domain.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace ClickBusAcessivel.App.Features.Bookings;

[ApiController]
[Route("api/bookings")]
[Authorize]
public class BookingsApiController : ControllerBase
{
    private readonly BookingService _bookings;

    public BookingsApiController(BookingService bookings) => _bookings = bookings;

    [HttpPost("draft")]
    public async Task<ActionResult<BookingSummaryDto>> Draft([FromBody] DraftRequest request, CancellationToken ct)
        => Ok(await _bookings.CreateDraftAsync(CurrentUserId(), request.TripId, request.Seats, request.PassengerName, request.IdempotencyKey, request.Passengers, ct));

    [HttpPost("{bookingId}/confirm")]
    public async Task<ActionResult<BookingSummaryDto>> Confirm(string bookingId, [FromBody] ConfirmRequest request, CancellationToken ct)
        => Ok(await _bookings.ConfirmAsync(CurrentUserId(), bookingId, request.Confirmation, ct));

    [HttpGet("mine")]
    public async Task<ActionResult<IReadOnlyList<BookingSummaryDto>>> Mine(CancellationToken ct)
        => Ok(await _bookings.ListMineAsync(CurrentUserId(), ct));

    [HttpGet("{bookingId}")]
    public async Task<ActionResult<BookingSummaryDto>> Get(string bookingId, CancellationToken ct)
        => Ok(await _bookings.GetAsync(CurrentUserId(), bookingId, ct));

    [HttpGet("{bookingId}/ticket")]
    public async Task<ActionResult<TicketDto>> Ticket(string bookingId, CancellationToken ct)
        => Ok(await _bookings.GetTicketAsync(CurrentUserId(), bookingId, ct));

    /// <summary>Mostra as condicoes do cancelamento sem executar nada.</summary>
    [HttpGet("{bookingId}/cancel-quote")]
    public async Task<ActionResult<RefundQuote>> CancelQuote(string bookingId, CancellationToken ct)
        => Ok(await _bookings.QuoteCancelAsync(CurrentUserId(), bookingId, ct));

    [HttpPost("{bookingId}/cancel")]
    public async Task<ActionResult<BookingSummaryDto>> Cancel(string bookingId, [FromBody] CancelRequest request, CancellationToken ct)
        => Ok(await _bookings.CancelAsync(CurrentUserId(), bookingId, request.Confirmation, ct));

    [HttpPost("{bookingId}/change")]
    public async Task<ActionResult<BookingSummaryDto>> Change(string bookingId, [FromBody] ChangeRequest request, CancellationToken ct)
        => Ok(await _bookings.ChangeAsync(CurrentUserId(), bookingId, request.NewTripId, request.Seats, request.Confirmation, ct));

    private string CurrentUserId()
    {
        var id = User.FindFirstValue(ClaimTypes.NameIdentifier)
                 ?? User.FindFirstValue(JwtRegisteredClaimNames.Sub)
                 ?? User.FindFirstValue("sub");
        if (string.IsNullOrWhiteSpace(id)) throw new EntityNotFoundException("Sessao nao encontrada. Entre novamente.");
        return id;
    }
}
