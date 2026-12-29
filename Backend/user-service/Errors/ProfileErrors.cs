using Microsoft.AspNetCore.Diagnostics;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;
using Npgsql;

namespace SkyTrack.Users.Errors;

public sealed class ProfileException(int status, string message) : Exception(message)
{
    public int Status { get; } = status;
}

public sealed class ProfileErrors(IProblemDetailsService details) : IExceptionHandler
{
    public async ValueTask<bool> TryHandleAsync(HttpContext context, Exception exception,
        CancellationToken cancellationToken)
    {
        var problem = exception switch
        {
            ProfileException error => new ProblemDetails { Status = error.Status, Detail = error.Message },
            DbUpdateConcurrencyException => Conflict("The profile changed. Reload it and try again."),
            DbUpdateException { InnerException: PostgresException { SqlState: PostgresErrorCodes.UniqueViolation } }
                => Conflict("The username, email or Keycloak identity is already associated with a profile."),
            _ => null
        };
        if (problem is null)
            return false;

        context.Response.StatusCode = problem.Status!.Value;
        await details.WriteAsync(new ProblemDetailsContext { HttpContext = context, ProblemDetails = problem });
        return true;
    }

    private static ProblemDetails Conflict(string detail) => new() { Status = 409, Detail = detail };
}
