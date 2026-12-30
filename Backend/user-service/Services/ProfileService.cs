using System.ComponentModel.DataAnnotations;
using System.Security.Claims;
using Microsoft.EntityFrameworkCore;
using Npgsql;
using SkyTrack.Users.Data;
using SkyTrack.Users.Dtos;
using SkyTrack.Users.Entities;
using SkyTrack.Users.Errors;

namespace SkyTrack.Users.Services;

public sealed class ProfileService(UsersDbContext db, TimeProvider clock,
    KeycloakAccounts accounts, DeletedSubjects deletedSubjects, ProfileRelatedData relatedData)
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

    /// <summary>Keeps the profile available for retry until related data cleanup succeeds.</summary>
    public async Task DeleteAsync(ClaimsPrincipal administrator, long id, string? accessToken,
        CancellationToken cancellationToken)
    {
        var user = await FindAsync(id, cancellationToken);
        if (string.IsNullOrWhiteSpace(accessToken))
            throw new ProfileException(403, "An administrator access token is required for profile cleanup.");

        if (user.KeycloakSubject is { } subject)
        {
            if (subject == Subject(administrator))
                throw new ProfileException(409, "Vous ne pouvez pas supprimer votre propre compte.");
            await accounts.DeleteAsync(subject, cancellationToken);
            deletedSubjects.Add(subject);
        }

        // Stop selecting this profile as an alert recipient while cleanup is in progress.
        if (user.Active)
        {
            user.Active = false;
            user.UpdatedAt = DatabaseTime();
            await db.SaveChangesAsync(cancellationToken);
        }
        await relatedData.DeleteAsync(user.Id, user.KeycloakSubject, accessToken, cancellationToken);
        db.Users.Remove(user);
        await db.SaveChangesAsync(cancellationToken);
    }

    public Task<UserResponse> GetOwnAsync(ClaimsPrincipal principal, CancellationToken cancellationToken) =>
        EnsureOwnAsync(principal, null, cancellationToken);

    public Task<UserResponse> SaveOwnAsync(ClaimsPrincipal principal, SaveProfileRequest request,
        CancellationToken cancellationToken) => EnsureOwnAsync(principal, request, cancellationToken);

    private async Task<UserResponse> EnsureOwnAsync(ClaimsPrincipal principal, SaveProfileRequest? request,
        CancellationToken cancellationToken)
    {
        var subject = Subject(principal);
        if (deletedSubjects.Contains(subject))
            throw new ProfileException(403, "This account has been deleted.");
        var user = await FindBySubjectAsync(subject, cancellationToken);
        var associating = user is null;
        if (user is null)
        {
            var username = principal.FindFirstValue("preferred_username")?.Trim();
            var email = principal.FindFirstValue("email")?.Trim();
            var verified = bool.TryParse(principal.FindFirstValue("email_verified"), out var value) && value;
            if (username is null or { Length: 0 or > 100 } ||
                email is null or { Length: 0 or > 254 } || !new EmailAddressAttribute().IsValid(email))
                throw new ProfileException(403, "A valid Keycloak username and email are required to initialize a profile.");

            var normalizedUsername = Normalize(username);
            var normalizedEmail = Normalize(email);
            var matches = await db.Users.Where(candidate => candidate.NormalizedUsername == normalizedUsername ||
                candidate.NormalizedEmail == normalizedEmail).ToListAsync(cancellationToken);
            if (matches.Count != 0)
            {
                // Another request may have linked this subject since the initial lookup.
                user = matches.SingleOrDefault(candidate => candidate.KeycloakSubject == subject)
                    ?? (verified && matches.Count == 1 && matches[0].KeycloakSubject is null &&
                        matches[0].NormalizedUsername == normalizedUsername &&
                        matches[0].NormalizedEmail == normalizedEmail ? matches[0] : throw IdentityConflict());
            }
            else
            {
                var firstName = principal.FindFirstValue("given_name")?.Trim();
                var lastName = principal.FindFirstValue("family_name")?.Trim();
                if (firstName is null or { Length: 0 or > 100 } || lastName is null or { Length: 0 or > 100 })
                {
                    if (!verified)
                        throw new ProfileException(403, "Valid Keycloak first and last names are required to initialize a profile.");
                    if (request is null)
                        throw new ProfileException(404, "Supply your first and last names to initialize your profile.");
                    firstName = request.FirstName;
                    lastName = request.LastName;
                }
                user = NewProfile(username, email, firstName, lastName, true);
                db.Users.Add(user);
            }
            RequireActive(user);
            associating = user.KeycloakSubject is null;
            if (associating)
                user.KeycloakSubject = subject;
        }

        RequireActive(user);
        if (request is not null)
            UpdateNames(user, request.FirstName, request.LastName);
        else if (associating)
            user.UpdatedAt = DatabaseTime();

        if (associating || request is not null)
        {
            try
            {
                await db.SaveChangesAsync(cancellationToken);
            }
            catch (DbUpdateException error) when (associating && request is null &&
                (error is DbUpdateConcurrencyException ||
                 error.InnerException is PostgresException { SqlState: PostgresErrorCodes.UniqueViolation }))
            {
                db.Entry(user).State = EntityState.Detached;
                user = await FindBySubjectAsync(subject, cancellationToken) ?? throw IdentityConflict();
                RequireActive(user);
            }
        }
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

    private static ProfileException IdentityConflict() =>
        new(409, "The Keycloak identity conflicts with an existing profile. Contact a SkyTrack administrator.");

    private static string Normalize(string value) => value.ToUpperInvariant();
}
