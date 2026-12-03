package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.function.Function;

/** Firebase ID-token verification with the existing JJWT dependency. */
@Component
public class FirebaseTokenVerifier {
    private final String projectId;
    private final Function<String, RSAPublicKey> signingKeys;
    private final Clock clock;

    @Autowired
    public FirebaseTokenVerifier(
            @Value("${firebase.project-id:flutter-spring-venus}") String projectId,
            GoogleFirebaseSigningKeys signingKeys) {
        this(projectId, signingKeys::key, Clock.systemUTC());
    }

    FirebaseTokenVerifier(String projectId, Function<String, RSAPublicKey> signingKeys, Clock clock) {
        this.projectId = projectId;
        this.signingKeys = signingKeys;
        this.clock = clock;
    }

    public String verify(String token) {
        return verifyIdentity(token).uid();
    }

    public record Identity(String uid, boolean admin) {}

    public Identity verifyIdentity(String token) {
        if (token == null || token.length() > 16384) {
            throw new IllegalArgumentException("Invalid Firebase token");
        }
        Claims claims = Jwts.parser()
                .keyLocator(header -> {
                    if (!"RS256".equals(header.get("alg")) ||
                            !(header.get("kid") instanceof String kid)) {
                        throw new IllegalArgumentException("Invalid Firebase token header");
                    }
                    return signingKeys.apply(kid);
                })
                .requireIssuer("https://securetoken.google.com/" + projectId)
                .requireAudience(projectId)
                .clock(() -> Date.from(clock.instant()))
                .build().parseSignedClaims(token).getPayload();
        Instant now = clock.instant();
        String uid = claims.getSubject();
        Object authTime = claims.get("auth_time");
        if (uid == null || uid.isBlank() || uid.length() > 128 ||
                claims.getExpiration() == null || !claims.getExpiration().toInstant().isAfter(now) ||
                claims.getIssuedAt() == null || claims.getIssuedAt().toInstant().isAfter(now) ||
                !(authTime instanceof Number number) || number.longValue() < 0 ||
                Instant.ofEpochSecond(number.longValue()).isAfter(now)) {
            throw new IllegalArgumentException("Invalid Firebase token claims");
        }
        return new Identity(uid, Boolean.TRUE.equals(claims.get("admin")));
    }
}
