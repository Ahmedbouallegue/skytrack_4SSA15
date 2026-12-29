package com.skytrack.alertnotification.service;

import com.skytrack.alertnotification.client.CityDto;
import com.skytrack.alertnotification.client.LocationClient;
import com.skytrack.alertnotification.client.UserClient;
import com.skytrack.alertnotification.exception.RemoteServiceUnavailableException;
import com.skytrack.alertnotification.exception.ResourceNotFoundException;
import feign.FeignException;
import feign.codec.DecodeException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Checks the logical references ({@code cityId}, {@code userId}) against the services that own them.
 * There is no foreign key across microservices, so this REST call (OpenFeign) is how integrity is kept.
 */
@Service
public class RemoteReferenceService {

    private final LocationClient locationClient;
    private final UserClient userClient;

    public RemoteReferenceService(LocationClient locationClient,
                                  UserClient userClient) {
        this.locationClient = locationClient;
        this.userClient = userClient;
    }

    /**
     * Fails with 404 if the city does not exist, 503 if the Location Service cannot be reached.
     * Returns the validated city.
     */
    public Optional<CityDto> requireCity(Long cityId) {
        try {
            CityDto city = locationClient.getCityById(cityId);
            if (city == null || !cityId.equals(city.id()) || city.name() == null || city.name().isBlank()) {
                throw badLocationResponse();
            }
            return Optional.of(city);
        } catch (FeignException.NotFound e) {
            throw new ResourceNotFoundException("City", cityId);
        } catch (FeignException.Unauthorized e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Location a rejet? l?authentification");
        } catch (FeignException.Forbidden e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Location a refus? l?acc?s");
        } catch (DecodeException e) {
            throw badLocationResponse();
        } catch (FeignException e) {
            if (e.status() >= 400 && e.status() < 500) throw badLocationResponse();
            throw new RemoteServiceUnavailableException("Location Service", e);
        }
    }

    /** Validates the recipient before any alert or notification is written. */
    public void requireUser(Long userId) {
        try {
            var user = userClient.getUserById(userId);
            if (user == null || !userId.equals(user.id()) || user.username() == null || user.username().isBlank()
                    || user.email() == null || user.email().isBlank() || user.active() == null) {
                throw badUserResponse();
            }
            if (!user.active()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Le destinataire est désactivé");
            }
        } catch (FeignException.NotFound e) {
            throw new ResourceNotFoundException("User", userId);
        } catch (FeignException.Unauthorized e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User Service a rejeté l’authentification");
        } catch (FeignException.Forbidden e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "User Service a refusé l’accès");
        } catch (DecodeException e) {
            throw badUserResponse();
        } catch (FeignException e) {
            if (e.status() >= 400 && e.status() < 500) throw badUserResponse();
            throw new RemoteServiceUnavailableException("User Service", e);
        }
    }

    private static ResponseStatusException badUserResponse() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Réponse invalide de User Service");
    }

    /** A deleted city can leave an existing alert without current city details. */
    public Optional<CityDto> findCity(Long cityId) {
        try {
            return requireCity(cityId);
        } catch (ResourceNotFoundException missing) {
            return Optional.empty();
        }
    }

    private static ResponseStatusException badLocationResponse() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "R?ponse invalide de Location");
    }
}
