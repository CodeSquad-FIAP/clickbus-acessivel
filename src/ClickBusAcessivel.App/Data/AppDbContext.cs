using ClickBusAcessivel.Domain;
using ClickBusAcessivel.Domain.Entities;
using Microsoft.EntityFrameworkCore;

namespace ClickBusAcessivel.App.Data;

/// <summary>
/// Persistencia (Fase 4-03/4-04: EF Core + Injeccao de Dependencia). O provider padrao e SQLite para a
/// demonstracao ser reproduzivel; trocar por Oracle/MySQL/SQL Server e uma linha em Program.cs.
/// </summary>
public class AppDbContext : DbContext
{
    public AppDbContext(DbContextOptions<AppDbContext> options) : base(options) { }

    public DbSet<City> Cities => Set<City>();
    public DbSet<TransportCompany> Companies => Set<TransportCompany>();
    public DbSet<Trip> Trips => Set<Trip>();
    public DbSet<Seat> Seats => Set<Seat>();
    public DbSet<AppUser> Users => Set<AppUser>();
    public DbSet<Booking> Bookings => Set<Booking>();
    public DbSet<BookingSeat> BookingSeats => Set<BookingSeat>();
    public DbSet<Ticket> Tickets => Set<Ticket>();

    protected override void OnModelCreating(ModelBuilder b)
    {
        // Dinheiro em centavos (long): evita o decimal-como-TEXT do SQLite e mantem ordenacao/aritmetica corretas.
        var money = new Microsoft.EntityFrameworkCore.Storage.ValueConversion.ValueConverter<decimal, long>(
            v => (long)Math.Round(v * 100m), v => v / 100m);

        b.Entity<City>().HasKey(x => x.Id);
        b.Entity<City>().Property(x => x.Name).HasMaxLength(80).IsRequired();
        b.Entity<City>().Property(x => x.State).HasMaxLength(2).IsRequired();

        b.Entity<TransportCompany>().HasKey(x => x.Id);

        b.Entity<Trip>().HasKey(x => x.Id);
        b.Entity<Trip>().Property(x => x.PriceBrl).HasConversion(money);
        b.Entity<Trip>().HasOne(x => x.Company).WithMany().HasForeignKey(x => x.CompanyId);
        b.Entity<Trip>().HasOne(x => x.Origin).WithMany().HasForeignKey(x => x.OriginCityId);
        b.Entity<Trip>().HasOne(x => x.Destination).WithMany().HasForeignKey(x => x.DestinationCityId);
        b.Entity<Trip>().HasIndex(x => new { x.OriginCityId, x.DestinationCityId, x.Departure });

        b.Entity<Seat>().HasKey(x => x.Id);
        b.Entity<Seat>().HasIndex(x => new { x.TripId, x.Number }).IsUnique();
        b.Entity<Seat>().HasOne<Trip>().WithMany(x => x.Seats).HasForeignKey(x => x.TripId);

        b.Entity<AppUser>().HasKey(x => x.Id);
        b.Entity<AppUser>().HasIndex(x => x.Email).IsUnique();

        b.Entity<Booking>().HasKey(x => x.Id);
        b.Entity<Booking>().Property(x => x.TotalPriceBrl).HasConversion(money);
        var moneyNullable = new Microsoft.EntityFrameworkCore.Storage.ValueConversion.ValueConverter<decimal?, long?>(
            v => v == null ? null : (long)Math.Round(v.Value * 100m),
            v => v == null ? null : (decimal?)v.Value / 100m);
        b.Entity<Booking>().Property(x => x.RefundBrl).HasConversion(moneyNullable);
        b.Entity<Booking>().HasIndex(x => new { x.UserId, x.IdempotencyKey }).IsUnique();
        b.Entity<Booking>().HasMany(x => x.Seats).WithOne().HasForeignKey(x => x.BookingId);

        b.Entity<BookingSeat>().HasKey(x => x.Id);

        b.Entity<Ticket>().HasKey(x => x.Id);
        b.Entity<Ticket>().HasIndex(x => x.Code).IsUnique();
        b.Entity<Ticket>().HasOne<Booking>().WithMany().HasForeignKey(x => x.BookingId);
    }
}
