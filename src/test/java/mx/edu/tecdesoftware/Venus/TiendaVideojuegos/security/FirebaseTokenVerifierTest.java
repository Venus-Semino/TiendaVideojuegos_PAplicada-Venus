package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security;

import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

class FirebaseTokenVerifierTest {
    private static final String PROJECT = "flutter-spring-venus";
    private static final Instant NOW = Instant.parse("2026-11-24T12:00:00Z");
    private KeyPair pair;
    private FirebaseTokenVerifier verifier;

    @BeforeEach
    void setup() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        pair = generator.generateKeyPair();
        verifier = new FirebaseTokenVerifier(PROJECT, kid -> {
            if (!kid.equals("test-key")) throw new IllegalArgumentException("Unknown key");
            return (RSAPublicKey) pair.getPublic();
        }, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private JwtBuilder token() {
        return Jwts.builder().header().keyId("test-key").and()
                .issuer("https://securetoken.google.com/" + PROJECT)
                .audience().add(PROJECT).and()
                .subject("firebase-user")
                .issuedAt(Date.from(NOW.minusSeconds(10)))
                .expiration(Date.from(NOW.plusSeconds(3600)))
                .claim("auth_time", NOW.minusSeconds(10).getEpochSecond());
    }

    private String sign(JwtBuilder builder) {
        return builder.signWith(pair.getPrivate(), Jwts.SIG.RS256).compact();
    }

    @Test void validSignedFirebaseToken() {
        assertEquals("firebase-user", verifier.verify(sign(token())));
    }
    @Test void wrongIssuer() {
        assertThrows(RuntimeException.class, () -> verifier.verify(sign(token().issuer("https://attacker.invalid"))));
    }
    @Test void wrongProjectAudience() {
        assertThrows(RuntimeException.class, () -> verifier.verify(sign(token().audience().clear().add("other-project").and())));
    }
    @Test void expired() {
        assertThrows(RuntimeException.class, () -> verifier.verify(sign(token().expiration(Date.from(NOW.minusSeconds(1))))));
    }
    @Test void missingExpiration() {
        assertThrows(RuntimeException.class, () -> verifier.verify(sign(token().expiration(null))));
    }
    @Test void futureIssuedAt() {
        assertThrows(RuntimeException.class, () -> verifier.verify(sign(token().issuedAt(Date.from(NOW.plusSeconds(100))))));
    }
    @Test void missingIssuedAt() {
        assertThrows(RuntimeException.class, () -> verifier.verify(sign(token().issuedAt(null))));
    }
    @Test void futureAuthenticationTime() {
        assertThrows(RuntimeException.class, () -> verifier.verify(sign(token().claim("auth_time", NOW.plusSeconds(100).getEpochSecond()))));
    }
    @Test void missingAuthenticationTime() {
        assertThrows(RuntimeException.class, () -> verifier.verify(sign(token().claim("auth_time", null))));
    }
    @Test void longUid() {
        assertThrows(RuntimeException.class, () -> verifier.verify(sign(token().subject("x".repeat(129)))));
    }
    @Test void unknownSigningKey() {
        assertThrows(RuntimeException.class, () -> verifier.verify(sign(token().header().keyId("unknown").and())));
    }
    @Test void forgedSignature() throws Exception {
        var other = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        assertThrows(RuntimeException.class, () -> verifier.verify(token().signWith(other.getPrivate(), Jwts.SIG.RS256).compact()));
    }
    @Test void wrongAlgorithm() {
        var key = Jwts.SIG.HS256.key().build();
        assertThrows(RuntimeException.class, () -> verifier.verify(token().signWith(key).compact()));
    }
    @Test void unsignedOrMalformedToken() {
        assertThrows(RuntimeException.class, () -> verifier.verify("not-a-jwt"));
        assertThrows(RuntimeException.class, () -> verifier.verify(token().compact()));
    }
    @Test void onlySignedBooleanAdminClaimGrantsAdministration() {
        assertTrue(verifier.verifyIdentity(sign(token().claim("admin", true))).admin());
        assertFalse(verifier.verifyIdentity(sign(token().claim("admin", "true"))).admin());
        assertFalse(verifier.verifyIdentity(sign(token())).admin());
    }
}
