using System.Collections.Concurrent;
using System.Net;
using System.Net.Http.Headers;
using System.Text.Json;
using SkyTrack.Users.Errors;

namespace SkyTrack.Users.Services;

/// <summary>Deletes Keycloak accounts with this service's own identity, which only holds manage-users.</summary>
public sealed class KeycloakAccounts(HttpClient http, IConfiguration configuration)
{
    /// <summary>Deletes a regular user. Refuses administrators, whatever the caller's role.</summary>
    public async Task DeleteAsync(string subject, CancellationToken cancellationToken)
    {
        var secret = configuration["Keycloak:ClientSecret"];
        if (string.IsNullOrWhiteSpace(secret))
            throw new ProfileException(503, "Account deletion is not configured. Run docker/keycloak/update_realm.py --apply.");

        try
        {
            using var credentials = new FormUrlEncodedContent(new Dictionary<string, string>
            {
                ["grant_type"] = "client_credentials",
                ["client_id"] = "user-service",
                ["client_secret"] = secret
            });
            using var login = await http.PostAsync("realms/skytrack/protocol/openid-connect/token",
                credentials, cancellationToken);
            if (!login.IsSuccessStatusCode)
                throw new ProfileException(503, "Keycloak rejected the User Service credentials. Run docker/keycloak/update_realm.py --apply.");
            using var token = JsonDocument.Parse(await login.Content.ReadAsStringAsync(cancellationToken));

            var bearer = new AuthenticationHeaderValue("Bearer", token.RootElement.GetProperty("access_token").GetString());
            var account = $"admin/realms/skytrack/users/{Uri.EscapeDataString(subject)}";

            using var accountRequest = new HttpRequestMessage(HttpMethod.Get, account);
            accountRequest.Headers.Authorization = bearer;
            using var accountResponse = await http.SendAsync(accountRequest, cancellationToken);
            if (accountResponse.StatusCode == HttpStatusCode.NotFound)
                return;
            if (accountResponse.StatusCode != HttpStatusCode.OK)
                throw new ProfileException(502, "Keycloak refused to verify the account. The user was not deleted.");

            if (await IsAdministratorAsync(account, bearer, cancellationToken))
                throw new ProfileException(409, "Un administrateur ne peut pas être supprimé.");

            using var request = new HttpRequestMessage(HttpMethod.Delete, account);
            request.Headers.Authorization = bearer;
            using var response = await http.SendAsync(request, cancellationToken);
            // 404: the account is already gone, for example after an interrupted deletion.
            if (!response.IsSuccessStatusCode && response.StatusCode != HttpStatusCode.NotFound)
                throw new ProfileException(502, "Keycloak refused to delete the account.");
        }
        catch (Exception error) when (error is HttpRequestException or JsonException or KeyNotFoundException or InvalidOperationException ||
            error is OperationCanceledException && !cancellationToken.IsCancellationRequested)
        {
            throw new ProfileException(503, "Keycloak is unavailable. The user was not deleted.");
        }
    }

    /// <summary>The admin role can be assigned to the user directly or through a group.</summary>
    private async Task<bool> IsAdministratorAsync(string account, AuthenticationHeaderValue bearer,
        CancellationToken cancellationToken)
    {
        using var direct = await ReadAsync($"{account}/role-mappings", bearer, cancellationToken);
        if (GrantsAdmin(direct.RootElement))
            return true;

        using var groups = await ReadAsync($"{account}/groups", bearer, cancellationToken);
        foreach (var group in groups.RootElement.EnumerateArray())
        {
            using var mappings = await ReadAsync(
                $"admin/realms/skytrack/groups/{group.GetProperty("id").GetString()}/role-mappings", bearer, cancellationToken);
            if (GrantsAdmin(mappings.RootElement))
                return true;
        }
        return false;
    }

    private static bool GrantsAdmin(JsonElement mappings) =>
        mappings.TryGetProperty("clientMappings", out var clients) &&
        clients.TryGetProperty("analytics-preferences-service", out var client) &&
        client.GetProperty("mappings").EnumerateArray().Any(role => role.GetProperty("name").GetString() == "admin");

    private async Task<JsonDocument> ReadAsync(string path, AuthenticationHeaderValue bearer,
        CancellationToken cancellationToken)
    {
        using var request = new HttpRequestMessage(HttpMethod.Get, path);
        request.Headers.Authorization = bearer;
        using var response = await http.SendAsync(request, cancellationToken);
        if (!response.IsSuccessStatusCode)
            throw new ProfileException(502, "Keycloak refused to show the user's roles. The user was not deleted.");
        return JsonDocument.Parse(await response.Content.ReadAsStringAsync(cancellationToken));
    }
}

/// <summary>
/// An access token outlives its deleted account by a few minutes. Remembering the subject
/// stops that token from provisioning a new profile.
/// </summary>
public sealed class DeletedSubjects
{
    private readonly ConcurrentDictionary<string, byte> subjects = new();

    public void Add(string subject) => subjects.TryAdd(subject, 0);
    public bool Contains(string subject) => subjects.ContainsKey(subject);
}
