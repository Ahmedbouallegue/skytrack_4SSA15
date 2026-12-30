using System.Globalization;
using System.Net;
using System.Net.Http.Headers;
using System.Text.Json;
using SkyTrack.Users.Errors;

namespace SkyTrack.Users.Services;

public sealed class ProfileRelatedData(HttpClient http, IConfiguration configuration)
{
    public async Task DeleteAsync(long userId, string? subject, string accessToken, CancellationToken cancellationToken)
    {
        var bearer = new AuthenticationHeaderValue("Bearer", accessToken);
        var notifications = new Uri(configuration["ProfileCleanup:AlertServiceUrl"]!, UriKind.Absolute);
        var preferences = new Uri(configuration["ProfileCleanup:PreferencesServiceUrl"]!, UriKind.Absolute);
        try
        {
            using var request = new HttpRequestMessage(HttpMethod.Get,
                new Uri(notifications, "/api/notifications?userId=" + userId.ToString(CultureInfo.InvariantCulture)));
            request.Headers.Authorization = bearer;
            using var response = await http.SendAsync(request, cancellationToken);
            if (response.StatusCode != HttpStatusCode.OK)
                throw CleanupFailed();

            var recipients = await response.Content.ReadFromJsonAsync<Recipient[]>(cancellationToken);
            if (recipients is null || recipients.Any(item => item is null || item.UserId != userId || !IsPathSegment(item.Id)))
                throw CleanupFailed();

            if (subject is not null && (!IsPathSegment(subject) || subject == "me"))
                throw CleanupFailed();

            foreach (var recipient in recipients)
                await DeleteRecordAsync(new Uri(notifications, "/api/notifications/" + Uri.EscapeDataString(recipient.Id)),
                    bearer, cancellationToken);
            if (subject is not null)
                await DeleteRecordAsync(new Uri(preferences, "/api/preferences/" + Uri.EscapeDataString(subject)),
                    bearer, cancellationToken);
        }
        catch (Exception error) when (error is HttpRequestException or JsonException ||
            error is OperationCanceledException && !cancellationToken.IsCancellationRequested)
        {
            throw new ProfileException(503, "Notification or preference cleanup is unavailable. Retry permanent deletion.");
        }
    }

    private async Task DeleteRecordAsync(Uri uri, AuthenticationHeaderValue bearer, CancellationToken cancellationToken)
    {
        using var request = new HttpRequestMessage(HttpMethod.Delete, uri);
        request.Headers.Authorization = bearer;
        using var response = await http.SendAsync(request, cancellationToken);
        if (response.StatusCode is not (HttpStatusCode.NoContent or HttpStatusCode.NotFound))
            throw CleanupFailed();
    }

    private static bool IsPathSegment(string value) =>
        !string.IsNullOrWhiteSpace(value) && value == value.Trim() &&
        value is not ("." or "..") && !value.Contains('/') && !value.Contains('\\');

    private static ProfileException CleanupFailed() =>
        new(502, "Notification or preference cleanup failed. Retry permanent deletion.");

    private sealed record Recipient(string Id, long? UserId);
}
