using Microsoft.EntityFrameworkCore;
using SkyTrack.Users.Entities;

namespace SkyTrack.Users.Data;

public sealed class UsersDbContext(DbContextOptions<UsersDbContext> options) : DbContext(options)
{
    public DbSet<UserProfile> Users => Set<UserProfile>();

    protected override void OnModelCreating(ModelBuilder modelBuilder)
    {
        var users = modelBuilder.Entity<UserProfile>();
        users.ToTable("user_profiles");
        users.Property(user => user.KeycloakSubject).HasMaxLength(255);
        users.Property(user => user.Username).HasMaxLength(100);
        users.Property(user => user.NormalizedUsername).HasMaxLength(100);
        users.Property(user => user.Email).HasMaxLength(254);
        users.Property(user => user.NormalizedEmail).HasMaxLength(254);
        users.Property(user => user.FirstName).HasMaxLength(100);
        users.Property(user => user.LastName).HasMaxLength(100);
        users.Property(user => user.Version).IsRowVersion();
        users.HasIndex(user => user.KeycloakSubject).IsUnique();
        users.HasIndex(user => user.NormalizedUsername).IsUnique();
        users.HasIndex(user => user.NormalizedEmail).IsUnique();
    }
}
