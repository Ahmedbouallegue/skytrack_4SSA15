package com.skytrack.forecast.client;

import com.skytrack.forecast.exception.InvalidRemoteResponseException;

import feign.codec.DecodeException;

/** Le circuit breaker envoie toutes les erreurs au fallback : on y distingue le JSON illisible (502) du reste (503). */
final class RemoteFailures {

    private RemoteFailures() {
    }

    static void rethrowIfUnreadable(Throwable failure, String service) {
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (t instanceof DecodeException) {
                throw new InvalidRemoteResponseException(service);
            }
        }
    }
}
