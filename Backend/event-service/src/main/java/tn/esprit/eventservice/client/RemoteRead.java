package tn.esprit.eventservice.client;

import feign.FeignException;
import feign.codec.DecodeException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.function.Supplier;

/** Traduit les echecs Feign en codes HTTP, avec les memes regles que forecast-service. */
public final class RemoteRead {

    private RemoteRead() {
    }

    public static <T> T required(Supplier<T> request, String service, String missing) {
        try {
            T result = request.get();
            if (result == null) {
                throw invalid(service);
            }
            return result;
        } catch (FeignException.NotFound failure) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, missing);
        } catch (FeignException.Unauthorized failure) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, service + " a rejeté l'authentification");
        } catch (FeignException.Forbidden failure) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, service + " a refusé l'accès");
        } catch (DecodeException failure) {
            throw invalid(service);
        } catch (FeignException failure) {
            if (failure.status() >= 400 && failure.status() < 500) {
                throw invalid(service);
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, service + " indisponible");
        }
    }

    public static ResponseStatusException invalid(String service) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Réponse invalide de " + service);
    }
}
