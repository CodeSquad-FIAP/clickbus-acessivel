namespace ClickBusAcessivel.App.Features.Bookings;

public sealed record DraftRequest(string? TripId, int[]? Seats, string? PassengerName, string? IdempotencyKey, int? Passengers);

public sealed record ConfirmRequest(string? Confirmation);
public sealed record ChangeRequest(string? NewTripId, int[]? Seats, string? Confirmation);
public sealed record CancelRequest(string? Confirmation);

public sealed record BookingSummaryDto(
    string BookingId, string Status, string StatusLabel,
    string TripId, string Company, string Origin, string Destination,
    string DepartureLabel, string DurationLabel,
    IReadOnlyList<int> Seats, decimal TotalPriceBrl, string PriceLabel,
    string? ConfirmationCode, bool PaymentIsSimulated, bool ChangeAvailable,
    string? RefundLabel, string CreatedAtLabel, string NextStep, string Disclaimer);

public sealed record TicketDto(
    string BookingId, string Code, string QrImageDataUri, string TripLabel, string Passenger,
    string DepartureLabel, IReadOnlyList<int> Seats, string BoardingHint, string Disclaimer);
