namespace ClickBusAcessivel.App.Features.Trips;

public sealed record TripOptionDto(
    string TripId, string Company, string Origin, string Destination,
    string DepartureDate, string DepartureTime, string ArrivalTime,
    string DurationLabel, decimal PriceBrl, string PriceLabel, int AvailableSeats, string ServiceClass);

public sealed record TripSearchResponse(
    string Source, bool Simulated, int Count, IReadOnlyList<TripOptionDto> Options, string Disclaimer);

public sealed record SeatOptionDto(int Number, bool IsAvailable, string Label);

public sealed record TripDetailsDto(
    string TripId, string Company, string Origin, string Destination,
    string DepartureLabel, string ArrivalLabel, decimal PriceBrl, string PriceLabel,
    string ServiceClass, IReadOnlyList<SeatOptionDto> Seats,
    IReadOnlyList<string> Conditions, string Disclaimer);

public sealed record CityDto(string Id, string Name, string State, string Label);

public sealed record BoardingInfoDto(
    string TripId, string Status, string Platform, string Gate, string BoardingStartsAt,
    string Instructions, string UpdatedAtLabel, string Source, bool Simulated, string Disclaimer);
