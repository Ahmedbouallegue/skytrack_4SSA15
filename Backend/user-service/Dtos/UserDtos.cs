using System.ComponentModel.DataAnnotations;
using SkyTrack.Users.Entities;

namespace SkyTrack.Users.Dtos;

public sealed record SaveUserRequest(
    [Required, StringLength(100)] string Username,
    [Required, StringLength(254), EmailAddress] string Email,
    [Required, StringLength(100)] string FirstName,
    [Required, StringLength(100)] string LastName,
    [Required] bool? Active);

public sealed record SaveProfileRequest(
    [Required, StringLength(100)] string FirstName,
    [Required, StringLength(100)] string LastName);

public sealed record UserResponse(long Id, string Username, string Email, string FirstName,
    string LastName, bool Active, bool Linked, DateTimeOffset CreatedAt, DateTimeOffset UpdatedAt)
{
    public static UserResponse From(UserProfile user) => new(user.Id, user.Username, user.Email,
        user.FirstName, user.LastName, user.Active, user.KeycloakSubject is not null,
        user.CreatedAt, user.UpdatedAt);
}
