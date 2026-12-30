package com.skytrack.alertnotification.service;

import com.skytrack.alertnotification.client.LocationClient;
import com.skytrack.alertnotification.client.UserClient;
import com.skytrack.alertnotification.client.UserDto;
import com.skytrack.alertnotification.exception.RemoteServiceUnavailableException;
import com.skytrack.alertnotification.exception.ResourceNotFoundException;
import feign.FeignException;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserReferenceTest {

    private final UserClient client = mock(UserClient.class);
    private final RemoteReferenceService references = new RemoteReferenceService(mock(LocationClient.class), client);

    @Test
    void acceptsActiveUser() {
        when(client.getUserById(1L)).thenReturn(new UserDto(1L, "active", "active@example.invalid", true));
        assertThatCode(() -> references.requireUser(1L)).doesNotThrowAnyException();
    }

    @Test
    void rejectsInactiveUser() {
        when(client.getUserById(1L)).thenReturn(new UserDto(1L, "inactive", "inactive@example.invalid", false));
        expectStatus(409);
    }

    @Test
    void rejectsMalformedPayload() {
        when(client.getUserById(1L)).thenReturn(new UserDto(1L, "recipient", "recipient@example.invalid", null));
        expectStatus(502);
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403})
    void propagatesAuthorizationFailures(int status) {
        when(client.getUserById(1L)).thenThrow(remoteError(status));
        expectStatus(status);
    }

    @Test
    void mapsMissingUserAndDependencyFailure() {
        when(client.getUserById(1L)).thenThrow(remoteError(404), remoteError(503));
        assertThatThrownBy(() -> references.requireUser(1L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> references.requireUser(1L)).isInstanceOf(RemoteServiceUnavailableException.class);
    }

    private void expectStatus(int status) {
        assertThatThrownBy(() -> references.requireUser(1L)).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> org.assertj.core.api.Assertions.assertThat(error.getStatusCode().value()).isEqualTo(status));
    }

    private static FeignException remoteError(int status) {
        Request request = Request.create(Request.HttpMethod.GET, "http://user-service/api/users/1",
                Map.of(), (Request.Body) null, null);
        return FeignException.errorStatus("UserClient#getUserById", Response.builder()
                .request(request).status(status).headers(Map.of()).build());
    }
}
