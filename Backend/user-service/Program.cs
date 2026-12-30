using Microsoft.EntityFrameworkCore;
using Microsoft.OpenApi.Models;
using Npgsql;
using SkyTrack.Users.Data;
using SkyTrack.Users.Discovery;
using SkyTrack.Users.Errors;
using SkyTrack.Users.Security;
using SkyTrack.Users.Services;

var builder = WebApplication.CreateBuilder(args);
var connection = builder.Configuration.GetConnectionString("Users") ??
    new NpgsqlConnectionStringBuilder
    {
        Host = builder.Configuration["UserDatabase:Host"] ?? "localhost",
        Database = "skytrack_users",
        Username = "skytrack_users",
        Password = builder.Configuration["UserDatabase:Password"] ??
            throw new InvalidOperationException("Configure UserDatabase:Password or ConnectionStrings:Users."),
        Timeout = 5,
        CommandTimeout = 10
    }.ConnectionString;
builder.Services.AddDbContext<UsersDbContext>(options =>
    options.UseNpgsql(connection));
builder.Services.AddSingleton(TimeProvider.System);
builder.Services.AddScoped<ProfileService>();
builder.Services.AddSingleton<DeletedSubjects>();
builder.Services.AddHttpClient<KeycloakAccounts>(client =>
{
    client.BaseAddress = new Uri(builder.Configuration["Keycloak:Url"]!.TrimEnd('/') + "/");
    client.Timeout = TimeSpan.FromSeconds(5);
}).ConfigurePrimaryHttpMessageHandler(() => new HttpClientHandler { AllowAutoRedirect = false });
builder.Services.AddHttpClient<ProfileRelatedData>(client => client.Timeout = TimeSpan.FromSeconds(5))
    .ConfigurePrimaryHttpMessageHandler(() => new HttpClientHandler { AllowAutoRedirect = false });
builder.Services.AddControllers();
builder.Services.AddProblemDetails();
builder.Services.AddExceptionHandler<ProfileErrors>();
builder.Services.AddKeycloak(builder.Configuration);
builder.Services.AddHttpClient<EurekaRegistration>(client =>
{
    client.BaseAddress = new Uri(builder.Configuration["Eureka:Url"]!.TrimEnd('/') + "/");
    client.Timeout = TimeSpan.FromSeconds(5);
});
if (builder.Configuration.GetValue("Eureka:Enabled", true))
    builder.Services.AddHostedService(provider => provider.GetRequiredService<EurekaRegistration>());

builder.Services.AddSwaggerGen(options =>
{
    options.SwaggerDoc("v1", new OpenApiInfo { Title = "SkyTrack User Service", Version = "v1" });
    options.AddServer(new OpenApiServer { Url = "/" });
    options.AddSecurityDefinition("bearer", new OpenApiSecurityScheme
    {
        Type = SecuritySchemeType.Http, Scheme = "bearer", BearerFormat = "JWT"
    });
    options.AddSecurityRequirement(new OpenApiSecurityRequirement
    {
        [new OpenApiSecurityScheme
        {
            Reference = new OpenApiReference { Type = ReferenceType.SecurityScheme, Id = "bearer" }
        }] = []
    });
});

var app = builder.Build();
app.UseExceptionHandler();
app.UseStatusCodePages();
app.UseSwagger(options => options.RouteTemplate = "v3/api-docs/{documentName}");
app.MapGet("/v3/api-docs", (Swashbuckle.AspNetCore.Swagger.ISwaggerProvider swagger) =>
{
    using var output = new StringWriter();
    var writer = new Microsoft.OpenApi.Writers.OpenApiJsonWriter(output);
    swagger.GetSwagger("v1").SerializeAsV3(writer);
    writer.Flush();
    return Results.Text(output.ToString(), "application/json");
});
app.UseAuthentication();
app.UseAuthorization();
app.MapControllers();
app.MapGet("/actuator/health", async (UsersDbContext db, CancellationToken cancellationToken) =>
    await db.Database.CanConnectAsync(cancellationToken)
        ? Results.Ok(new { status = "UP" })
        : Results.Json(new { status = "DOWN" }, statusCode: 503));

await using (var scope = app.Services.CreateAsyncScope())
    await scope.ServiceProvider.GetRequiredService<UsersDbContext>().Database.MigrateAsync();
await app.RunAsync();
