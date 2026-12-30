using System.Net;
using System.Net.Sockets;

namespace SkyTrack.Users.Discovery;

public sealed class EurekaRegistration(HttpClient client, IConfiguration configuration,
    IHostApplicationLifetime lifetime, ILogger<EurekaRegistration> logger) : BackgroundService
{
    private const string AppName = "USER-SERVICE";
    private const string RegistrationPath = "apps/" + AppName;
    private string? instancePath;

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        var started = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
        using var registration = lifetime.ApplicationStarted.Register(() => started.TrySetResult());
        await started.Task.WaitAsync(stoppingToken);

        var port = configuration.GetValue("Eureka:Port", 8080);
        var host = Dns.GetHostName();
        var addresses = await Dns.GetHostAddressesAsync(host, AddressFamily.InterNetwork, stoppingToken);
        var address = configuration["Eureka:AdvertiseAddress"] ??
            addresses.FirstOrDefault(ip => !IPAddress.IsLoopback(ip))?.ToString() ?? "127.0.0.1";
        var instanceId = $"{host}:user-service:{port}";
        var advertisedHost = configuration["Eureka:AdvertiseHost"] ?? address;
        var instanceUrl = $"http://{advertisedHost}:{port}";
        instancePath = $"{RegistrationPath}/{Uri.EscapeDataString(instanceId)}";
        var payload = new
        {
            instance = new
            {
                instanceId, app = AppName, hostName = advertisedHost, ipAddr = address, status = "UP",
                port = new Dictionary<string, object> { ["$"] = port, ["@enabled"] = "true" },
                securePort = new Dictionary<string, object> { ["$"] = 443, ["@enabled"] = "false" },
                homePageUrl = instanceUrl + "/",
                statusPageUrl = instanceUrl + "/actuator/health",
                healthCheckUrl = instanceUrl + "/actuator/health",
                vipAddress = "user-service", secureVipAddress = "user-service",
                dataCenterInfo = new Dictionary<string, object>
                {
                    ["@class"] = "com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo",
                    ["name"] = "MyOwn"
                },
                leaseInfo = new { renewalIntervalInSecs = 30, durationInSecs = 90 }
            }
        };

        var registered = false;
        while (!stoppingToken.IsCancellationRequested)
        {
            try
            {
                if (registered)
                {
                    using var renewal = await client.PutAsync(instancePath, null, stoppingToken);
                    registered = renewal.StatusCode != HttpStatusCode.NotFound;
                    if (registered)
                        renewal.EnsureSuccessStatusCode();
                }
                if (!registered)
                {
                    using var response = await client.PostAsJsonAsync(RegistrationPath, payload, stoppingToken);
                    response.EnsureSuccessStatusCode();
                    registered = true;
                    logger.LogInformation("Registered {Service} in Eureka as {Instance}", AppName, instanceId);
                }
                await Task.Delay(TimeSpan.FromSeconds(30), stoppingToken);
            }
            catch (Exception error) when (!stoppingToken.IsCancellationRequested &&
                error is HttpRequestException or OperationCanceledException)
            {
                logger.LogWarning(error, "Eureka request failed. Retrying in five seconds.");
                await Task.Delay(TimeSpan.FromSeconds(5), stoppingToken);
            }
        }
    }

    public override async Task StopAsync(CancellationToken cancellationToken)
    {
        await base.StopAsync(cancellationToken);
        if (instancePath is null)
            return;

        try
        {
            using var response = await client.DeleteAsync(instancePath, cancellationToken);
            if (response.StatusCode != HttpStatusCode.NotFound)
                response.EnsureSuccessStatusCode();
        }
        catch (Exception error) when (error is HttpRequestException or OperationCanceledException)
        {
            logger.LogWarning(error, "Eureka deregistration failed. The lease will expire.");
        }
    }
}
