package com.skytrack.apigateway.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "eureka.client.enabled=false")
@Import(GatewayJwtTest.Probe.class)
class GatewayJwtTest {

    private static final String ISSUER = "http://localhost:8089/realms/skytrack";
    private static final RSAKey SIGNING_KEY = rsaKey();
    private static final HttpServer KEYS = keyServer();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void signingKeys(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> "http://127.0.0.1:" + KEYS.getAddress().getPort() + "/keys");
    }

    @AfterAll
    static void stopKeys() { KEYS.stop(0); }

    @Test
    void rejectsMissingMalformedExpiredWrongIssuerWrongAudienceAndBadSignature() throws Exception {
        assertThat(status(null)).isEqualTo(401);
        assertThat(status("invalid")).isEqualTo(401);
        assertThat(status(token(ISSUER, "skytrack-api", Instant.now().minusSeconds(600), "admin", SIGNING_KEY))).isEqualTo(401);
        assertThat(status(token("https://other.invalid", "skytrack-api", validUntil(), "admin", SIGNING_KEY))).isEqualTo(401);
        assertThat(status(token(ISSUER, "other-api", validUntil(), "admin", SIGNING_KEY))).isEqualTo(401);
        assertThat(status(token(ISSUER, "skytrack-api", validUntil(), "admin", rsaKey()))).isEqualTo(401);
    }

    @Test
    void distinguishesAuthenticatedUserFromAdmin() throws Exception {
        assertThat(status(token(ISSUER, "skytrack-api", validUntil(), "user", SIGNING_KEY))).isEqualTo(403);
        assertThat(status(token(ISSUER, "skytrack-api", validUntil(), "admin", SIGNING_KEY))).isEqualTo(200);
    }

    @Test
    void deniesHumanRolesWithoutABooleanVerifiedEmailClaim() throws Exception {
        assertThat(status(token(ISSUER, "skytrack-api", validUntil(), "admin", SIGNING_KEY, null))).isEqualTo(403);
        assertThat(status(token(ISSUER, "skytrack-api", validUntil(), "admin", SIGNING_KEY, false))).isEqualTo(403);
        assertThat(status(token(ISSUER, "skytrack-api", validUntil(), "admin", SIGNING_KEY, "true"))).isEqualTo(403);
    }

    private int status(String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/security-probe"));
        if (token != null) request.header("Authorization", "Bearer " + token);
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private static Instant validUntil() { return Instant.now().plusSeconds(300); }

    private static String token(String issuer, String audience, Instant expires, String role, RSAKey key) throws Exception {
        return token(issuer, audience, expires, role, key, true);
    }

    private static String token(String issuer, String audience, Instant expires, String role, RSAKey key,
                                Object emailVerified) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(issuer).subject("security-test")
                .audience(audience).expirationTime(Date.from(expires)).claim("azp", "skytrack-web")
                .claim("email_verified", emailVerified)
                .claim("resource_access", Map.of("analytics-preferences-service", Map.of("roles", List.of(role))))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(), claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static RSAKey rsaKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static HttpServer keyServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            byte[] body = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/keys", exchange -> {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (var output = exchange.getResponseBody()) { output.write(body); }
            });
            server.start();
            return server;
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    @RestController
    static class Probe {
        @GetMapping("/api/security-probe")
        String probe() { return "ok"; }
    }
}
