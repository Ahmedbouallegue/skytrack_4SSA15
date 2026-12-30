using Microsoft.AspNetCore.Authentication;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using SkyTrack.Users.Dtos;
using SkyTrack.Users.Services;

namespace SkyTrack.Users.Controllers;

[ApiController]
[Route("api/users")]
public sealed class UsersController(ProfileService profiles) : ControllerBase
{
    [HttpGet, Authorize(Policy = "Admin")]
    public Task<IReadOnlyList<UserResponse>> List(CancellationToken cancellationToken) =>
        profiles.ListAsync(cancellationToken);

    [HttpGet("{id:long}"), Authorize(Policy = "Admin")]
    public Task<UserResponse> Get(long id, CancellationToken cancellationToken) =>
        profiles.GetAsync(id, cancellationToken);

    [HttpPost, Authorize(Policy = "Admin")]
    public async Task<ActionResult<UserResponse>> Create(SaveUserRequest request, CancellationToken cancellationToken)
    {
        var result = await profiles.CreateAsync(request, cancellationToken);
        return CreatedAtAction(nameof(Get), new { id = result.Id }, result);
    }

    [HttpPut("{id:long}"), Authorize(Policy = "Admin")]
    public Task<UserResponse> Update(long id, SaveUserRequest request, CancellationToken cancellationToken) =>
        profiles.UpdateAsync(id, request, cancellationToken);

    [HttpDelete("{id:long}"), Authorize(Policy = "Admin")]
    public async Task<IActionResult> Deactivate(long id, CancellationToken cancellationToken)
    {
        await profiles.DeactivateAsync(id, cancellationToken);
        return NoContent();
    }

    /// <summary>Permanently deletes the profile and its Keycloak account.</summary>
    [HttpDelete("{id:long}/permanent"), Authorize(Policy = "Admin")]
    public async Task<IActionResult> Delete(long id, CancellationToken cancellationToken)
    {
        var accessToken = await HttpContext.GetTokenAsync("access_token");
        await profiles.DeleteAsync(User, id, accessToken, cancellationToken);
        return NoContent();
    }

    [HttpGet("me"), Authorize(Policy = "Human")]
    [ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
    public Task<UserResponse> GetOwn(CancellationToken cancellationToken) =>
        profiles.GetOwnAsync(User, cancellationToken);

    [HttpPut("me"), Authorize(Policy = "Human")]
    public Task<UserResponse> SaveOwn(SaveProfileRequest request, CancellationToken cancellationToken) =>
        profiles.SaveOwnAsync(User, request, cancellationToken);
}
