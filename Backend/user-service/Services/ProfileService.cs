using System.ComponentModel.DataAnnotations;
using System.Security.Claims;
using Microsoft.EntityFrameworkCore;
using SkyTrack.Users.Data;
using SkyTrack.Users.Dtos;
using SkyTrack.Users.Entities;
using SkyTrack.Users.Errors;

namespace SkyTrack.Users.Services;

public sealed class ProfileService(UsersDbContext db, TimeProvider clock)
{
    public async Task<IReadOnlyList<UserResponse>> ListAsync(CancellationToken cancellationToken) =>
        (await db.Users.AsNoTracking().OrderBy(user => user.Id).ToListAsync(cancellationToken))
        .Select(UserResponse.From).ToList();

    public async Task<UserResponse> GetAsync(long id, CancellationToken cancellationToken) =>
        UserResponse.From(await FindAsync(id, cancellationToken));

    public async Task<UserResponse> CreateAsync(SaveUserRequest request, CancellationToken cancellationToken)
    {
        var user = NewProfile(request.Username.Trim(), request.Email.Trim(),
            request.FirstName, request.LastName, request.Active!.Value);
        db.Users.Add(user);
        await db.SaveChangesAsync(cancellationToken);
        return UserResponse.From(user);
    }

    public async Task<UserResponse> UpdateAsync(long id, SaveUserRequest request, CancellationToken cancellationToken)
    {
        var user = await FindAsync(id, cancellationToken);
        var username = request.Username.Trim();
        var email = request.Email.Trim();
        if (user.KeycloakSubject is not null && (user.Username != username || user.Email != email))
            throw new ProfileException(409, "A linked profile's username and email are managed by Keycloak.");

        user.Username = username;
        user.NormalizedUsername = Normalize(username);
        user.Email = email;
        user.NormalizedEmail = Normalize(email);
        user.Active = request.Active!.Value;
        UpdateNames(user, request.FirstName, request.LastName);
        await db.SaveChangesAsync(cancellationToken);
        return UserResponse.From(user);
    }

    public async Task DeactivateAsync(long id, CancellationToken cancellationToken)
    {
        var user = await FindAsync(id, cancellationToken);
        if (!user.Active)
            return;

        user.Active = false;
        user.UpdatedAt = DatabaseTime();
        await db.SaveChangesAsync(cancellationToken);
    }

    public async Task<UserResponse> GetOwnAsync(ClaimsPrincipal principal, CancellationToken cancellationToken)
    {
        var user = await FindBySubjectAsync(Subject(principal), cancellationToken)
            ?? throw new ProfileException(404, "This account does not have a profile yet.");
        RequireActive(user);
        return UserResponse.From(user);
    }

    public async Task<UserResponse> SaveOwnAsync(ClaimsPrincipal principal, SaveProfileRequest request,
        CancellationToken cancellationToken)
    {
        var subject = Subject(principal);
        var user = await FindBySubjectAsync(subject, cancellationToken);
        if (user is null)
        {
            var username = principal.FindFirstValue("preferred_username")?.Trim();
            var email = principal.FindFirstValue("email")?.Trim();
            var verified = bool.TryParse(principal.FindFirstValue("email_verified"), out var value) && value;
            if (!verified || username is null or { Length: 0 or > 100 } ||
                email is null or { Length: 0 or > 254 } || !new EmailAddressAttribute().IsValid(email))
                throw new ProfileException(403, "A verified email and a valid Keycloak username are required to link a profile.");

            var normalizedUsername = Normalize(username);
            var normalizedEmail = Normalize(email);
            var matches = await db.Users.Where(candidate => candidate.NormalizedUsername == normalizedUsername ||
                candidate.NormalizedEmail == normalizedEmail).ToListAsync(cancellationToken);
            if (matches.Count > 0)
            {
                user = matches.SingleOrDefault(candidate => candidate.NormalizedUsername == normalizedUsername &&
                    candidate.NormalizedEmail == normalizedEmail && candidate.KeycloakSubject is null)
                    ?? throw new ProfileException(409, "An existing profile could not be associated with this account.");
            }
            else
            {
                user = NewProfile(username, email, request.FirstName, request.LastName, true);
                db.Users.Add(user);
            }
            RequireActive(user);
            user.KeycloakSubject = subject;
        }

        RequireActive(user);
        UpdateNames(user, request.FirstName, request.LastName);
        await db.SaveChangesAsync(cancellationToken);
        return UserResponse.From(user);
    }

    private async Task<UserProfile> FindAsync(long id, CancellationToken cancellationToken) =>
        await db.Users.SingleOrDefaultAsync(user => user.Id == id, cancellationToken)
        ?? throw new ProfileException(404, "User profile not found.");

    private Task<UserProfile?> FindBySubjectAsync(string subject, CancellationToken cancellationToken) =>
        db.Users.SingleOrDefaultAsync(user => user.KeycloakSubject == subject, cancellationToken);

    private UserProfile NewProfile(string username, string email, string firstName, string lastName, bool active)
    {
        var now = DatabaseTime();
        return new UserProfile
        {
            Username = username, NormalizedUsername = Normalize(username),
            Email = email, NormalizedEmail = Normalize(email),
            FirstName = firstName.Trim(), LastName = lastName.Trim(),
            Active = active, CreatedAt = now, UpdatedAt = now
        };
    }

    private void UpdateNames(UserProfile user, string firstName, string lastName)
    {
        user.FirstName = firstName.Trim();
        user.LastName = lastName.Trim();
        user.UpdatedAt = DatabaseTime();
    }

    private DateTimeOffset DatabaseTime()
    {
        const int ticksPerMicrosecond = 10;
        var ticks = clock.GetUtcNow().UtcTicks;
        return new DateTimeOffset(ticks - ticks % ticksPerMicrosecond, TimeSpan.Zero);
    }

    private static string Subject(ClaimsPrincipal principal) =>
        principal.FindFirstValue("sub") is { Length: > 0 and <= 255 } subject
            ? subject : throw new ProfileException(403, "The Keycloak token has no usable subject.");

    private static void RequireActive(UserProfile user)
    {
        if (!user.Active)
            throw new ProfileException(403, "This profile has been deactivated.");
    }

    private static string Normalize(string value) => value.ToUpperInvariant();
}
