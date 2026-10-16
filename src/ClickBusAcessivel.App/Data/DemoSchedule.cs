using ClickBusAcessivel.Domain.Entities;
using Microsoft.EntityFrameworkCore;

namespace ClickBusAcessivel.App.Data;

/// <summary>
/// Gera a grade de demonstracao de forma DETERMINISTICA e IDEMPOTENTE (mesma rota + mesmo dia + mesmo
/// horario => mesmo Id). Dados 100% sinteticos: nao ha preco, horario ou assento real da ClickBus aqui.
/// </summary>
public static class DemoSchedule
{
    public const int DaysAhead = 14;
    public const int SeatsPerTrip = 44;

    private static readonly (string Origin, string Destination, int Minutes, decimal Price)[] Routes =
    {
        ("cidade-sao-paulo", "cidade-rio-de-janeiro", 360, 189.90m),
        ("cidade-sao-paulo", "cidade-curitiba",       330, 149.90m),
        ("cidade-sao-paulo", "cidade-campinas",        95,  39.90m),
        ("cidade-rio-de-janeiro", "cidade-sao-paulo", 370, 199.90m),
        ("cidade-campinas", "cidade-rio-de-janeiro",  420, 219.90m),
    };

    private static readonly (int Hour, int Minute, string Company, string Class)[] Departures =
    {
        (6, 30, "viacao-horizonte-demo", "Convencional"),
        (9, 0, "translitoral-demo", "Executivo"),
        (13, 15, "viacao-horizonte-demo", "Convencional"),
        (18, 45, "onibus-serrano-demo", "Semi-leito"),
        (22, 30, "translitoral-demo", "Leito"),
    };

    public static bool IsSeatAvailable(int seatNumber)
        => seatNumber % 11 != 0 && seatNumber % 7 != 0;

    public static IReadOnlyList<Trip> BuildTrips(DateTime todayUtc)
    {
        var trips = new List<Trip>();
        var day0 = todayUtc.Date;
        for (var d = 0; d < DaysAhead; d++)
        {
            var day = day0.AddDays(d);
            foreach (var (origin, destination, minutes, price) in Routes)
            {
                foreach (var (hour, minute, company, serviceClass) in Departures)
                {
                    var departure = day.AddHours(hour).AddMinutes(minute);
                    var id = $"viagem-{origin.Replace("cidade-", "")}-{destination.Replace("cidade-", "")}-{day:yyyyMMdd}-{hour:00}{minute:00}";
                    trips.Add(new Trip
                    {
                        Id = id,
                        CompanyId = company,
                        OriginCityId = origin,
                        DestinationCityId = destination,
                        Departure = departure,
                        Arrival = departure.AddMinutes(minutes),
                        PriceBrl = price + (hour >= 18 ? 15m : 0m) + (serviceClass == "Leito" ? 40m : serviceClass == "Semi-leito" ? 20m : 0m),
                        ServiceClass = serviceClass,
                    });
                }
            }
        }
        return trips;
    }

    /// <summary>Insere as cidades/viacoes fixas e a grade dos proximos dias, sem duplicar.</summary>
    public static async Task EnsureSeededAsync(AppDbContext db, DateTime todayUtc, CancellationToken ct = default)
    {
        if (!await db.Cities.AnyAsync(ct))
        {
            db.Cities.AddRange(
                new City { Id = "cidade-sao-paulo", Name = "São Paulo", State = "SP" },
                new City { Id = "cidade-rio-de-janeiro", Name = "Rio de Janeiro", State = "RJ" },
                new City { Id = "cidade-campinas", Name = "Campinas", State = "SP" },
                new City { Id = "cidade-curitiba", Name = "Curitiba", State = "PR" });
            db.Companies.AddRange(
                new TransportCompany { Id = "viacao-horizonte-demo", Name = "Viacao Horizonte (ficticia)" },
                new TransportCompany { Id = "translitoral-demo", Name = "TransLitoral (ficticia)" },
                new TransportCompany { Id = "onibus-serrano-demo", Name = "Onibus Serrano (ficticia)" });
            await db.SaveChangesAsync(ct);
        }

        if (!await db.Users.AnyAsync(ct))
        {
            db.Users.Add(new AppUser
            {
                Id = "usuario-demo",
                Email = "demo@exemplo.com",
                DisplayName = "Pessoa de demonstração",
                PasswordHash = ClickBusAcessivel.App.Features.Auth.PasswordHasher.Hash("demo12345"),
                PreferShortAnswers = true,
                SpeakResponsesAloud = true,
                PreferredChannel = "voz"
            });
            await db.SaveChangesAsync(ct);
        }

        var wanted = BuildTrips(todayUtc);
        var firstDay = todayUtc.Date;
        var lastDay = firstDay.AddDays(DaysAhead);
        var existentes = await db.Trips.Where(t => t.Departure >= firstDay && t.Departure < lastDay)
                                       .Select(t => t.Id).ToListAsync(ct);
        var set = existentes.ToHashSet();
        var novos = wanted.Where(t => !set.Contains(t.Id)).ToList();
        if (novos.Count == 0) return;

        db.Trips.AddRange(novos);
        foreach (var trip in novos)
        {
            for (var n = 1; n <= SeatsPerTrip; n++)
                db.Seats.Add(new Seat { Id = $"{trip.Id}-{n:00}", TripId = trip.Id, Number = n, IsAvailable = IsSeatAvailable(n) });
        }
        await db.SaveChangesAsync(ct);
    }
}
