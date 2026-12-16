package ua.kpi.pastushenko.cosmocats.security;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/** An isolated fixture: publishes only a public key; never calls the developer's issuer. */
public final class TestJwtIssuer implements AutoCloseable {
    private final RSAKey key;
    private final HttpServer server;

    public TestJwtIssuer() {
        try {
            key = new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
            byte[] publicKeys = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/jwks", exchange -> {
                try (exchange) {
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, publicKeys.length);
                    exchange.getResponseBody().write(publicKeys);
                }
            });
            server.start();
        } catch (IOException | JOSEException ex) {
            throw new IllegalStateException("Cannot create local test issuer", ex);
        }
    }

    public String uri() { return "http://127.0.0.1:" + server.getAddress().getPort(); }

    public void configure(DynamicPropertyRegistry properties) {
        String prefix = "spring.security.oauth2.resourceserver.jwt.";
        properties.add(prefix + "issuer-uri", this::uri);
        properties.add(prefix + "jwk-set-uri", () -> uri() + "/jwks");
        properties.add(prefix + "audiences", () -> "cosmo-api");
    }

    public String token(String scopes) throws JOSEException {
        return token(scopes, uri(), "cosmo-api", Instant.now().plusSeconds(300));
    }

    public String token(String scopes, String issuer, String audience, Instant expiration) throws JOSEException {
        var builder = new JWTClaimsSet.Builder().issuer(issuer).subject("lab-client")
                .audience(audience).claim("scope", scopes);
        if (expiration != null) builder.expirationTime(Date.from(expiration));
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), builder.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    @Override public void close() { server.stop(0); }
}
