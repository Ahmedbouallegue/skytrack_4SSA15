using System.Security.Claims;
using System.Text.Json;
using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.IdentityModel.Protocols;
using Microsoft.IdentityModel.Protocols.OpenIdConnect;
using Microsoft.IdentityModel.Tokens;

namespace SkyTrack.Users.Security;

public static class KeycloakAuthentication
{
    public static void AddKeycloak(this IServiceCollection services, IConfiguration configuration)
    {
        var issuer = configuration["Keycloak:Issuer"]!;
        var jwksUri = configuration["Keycloak:JwksUri"]!;
        var audience = configuration["Keycloak:Audience"]!;

        services.AddAuthentication(JwtBearerDefaults.AuthenticationScheme).AddJwtBearer(options =>
        {
            options.MapInboundClaims = false;
            options.IncludeErrorDetails = false;
            options.ConfigurationManager = new ConfigurationManager<OpenIdConnectConfiguration>(
                jwksUri, new KeycloakKeys(issuer),
                new HttpDocumentRetriever(new HttpClient { Timeout = TimeSpan.FromSeconds(5) })
                { RequireHttps = new Uri(jwksUri).Scheme == "https" });
            options.TokenValidationParameters = new TokenValidationParameters
            {
                ValidateIssuer = true,
                ValidIssuer = issuer,
                ValidateAudience = true,
                ValidAudience = audience,
                ValidateIssuerSigningKey = true,
                RequireSignedTokens = true,
                ValidAlgorithms = [SecurityAlgorithms.RsaSha256],
                RequireExpirationTime = true,
                ValidateLifetime = true,
                ClockSkew = TimeSpan.FromSeconds(30),
                RoleClaimType = ClaimTypes.Role
            };
            options.Events = new JwtBearerEvents { OnTokenValidated = MapRoles };
        });

        services.AddAuthorizationBuilder()
            .AddPolicy("Admin", policy => policy.RequireAuthenticatedUser().RequireRole("admin"))
            .AddPolicy("Human", policy => policy.RequireAuthenticatedUser().RequireRole("admin", "user"));
    }

    private static Task MapRoles(TokenValidatedContext context)
    {
        var identity = (ClaimsIdentity)context.Principal!.Identity!;
        foreach (var existing in identity.FindAll(ClaimTypes.Role).ToList())
            identity.RemoveClaim(existing);
        if (identity.FindFirst("azp")?.Value is not ("skytrack-web" or "analytics-preferences-service") ||
            identity.FindFirst("email_verified") is not { ValueType: ClaimValueTypes.Boolean } verified ||
            !bool.TryParse(verified.Value, out var emailVerified) || !emailVerified ||
            identity.FindFirst("resource_access")?.Value is not { } access)
            return Task.CompletedTask;

        using var document = JsonDocument.Parse(access);
        if (document.RootElement.ValueKind == JsonValueKind.Object &&
            document.RootElement.TryGetProperty("analytics-preferences-service", out var client) &&
            client.ValueKind == JsonValueKind.Object &&
            client.TryGetProperty("roles", out var roles) && roles.ValueKind == JsonValueKind.Array)
        {
            foreach (var role in roles.EnumerateArray())
                if (role.ValueKind == JsonValueKind.String && role.GetString() is "admin" or "user")
                    identity.AddClaim(new Claim(ClaimTypes.Role, role.GetString()!));
        }
        return Task.CompletedTask;
    }

    private sealed class KeycloakKeys(string issuer) : IConfigurationRetriever<OpenIdConnectConfiguration>
    {
        public async Task<OpenIdConnectConfiguration> GetConfigurationAsync(string address,
            IDocumentRetriever retriever, CancellationToken cancellationToken)
        {
            var json = await retriever.GetDocumentAsync(address, cancellationToken);
            var result = new OpenIdConnectConfiguration { Issuer = issuer };
            foreach (var key in new JsonWebKeySet(json).GetSigningKeys())
                result.SigningKeys.Add(key);
            return result;
        }
    }
}
