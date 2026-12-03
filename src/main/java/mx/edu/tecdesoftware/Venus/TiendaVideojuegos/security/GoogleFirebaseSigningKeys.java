package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security;

import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Public Google keys only; no Firebase service-account secret is required. */
@Component
public class GoogleFirebaseSigningKeys {
    private static final String CERTIFICATES_URL =
            "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com";
    private static final Pattern MAX_AGE = Pattern.compile("(?:^|[,\\s])max-age=(\\d+)");
    private final RestClient client;
    private Map<String, RSAPublicKey> keys = Map.of();
    private Instant expiresAt = Instant.EPOCH;
    private Instant lastRefresh = Instant.EPOCH;

    public GoogleFirebaseSigningKeys() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        client = RestClient.builder().requestFactory(factory).build();
    }

    public synchronized RSAPublicKey key(String kid) {
        if (kid == null || kid.isBlank() || kid.length() > 256) {
            throw new IllegalArgumentException("Invalid Firebase signing key ID");
        }
        Instant now = Instant.now();
        boolean expired = !now.isBefore(expiresAt);
        // Allow key rotation, but don't let random kids cause unbounded requests.
        if ((expired || !keys.containsKey(kid)) &&
                !now.isBefore(lastRefresh.plusSeconds(30))) {
            lastRefresh = now;
            refresh(now);
        }
        RSAPublicKey key = keys.get(kid);
        if (key == null || !now.isBefore(expiresAt)) {
            throw new IllegalArgumentException("Unknown or expired Firebase signing key");
        }
        return key;
    }

    private void refresh(Instant now) {
        ResponseEntity<Map> response = client.get().uri(CERTIFICATES_URL)
                .retrieve().toEntity(Map.class);
        Map<?, ?> body = response.getBody();
        if (body == null || body.isEmpty()) {
            throw new IllegalArgumentException("Google signing keys are unavailable");
        }
        var parsed = new HashMap<String, RSAPublicKey>();
        try {
            var factory = CertificateFactory.getInstance("X.509");
            for (var entry : body.entrySet()) {
                if (!(entry.getKey() instanceof String id) ||
                        !(entry.getValue() instanceof String pem)) {
                    throw new IllegalArgumentException("Invalid Google certificate response");
                }
                var certificate = (X509Certificate) factory.generateCertificate(
                        new ByteArrayInputStream(pem.getBytes(StandardCharsets.US_ASCII)));
                certificate.checkValidity();
                parsed.put(id, (RSAPublicKey) certificate.getPublicKey());
            }
        } catch (java.security.GeneralSecurityException | ClassCastException error) {
            throw new IllegalArgumentException("Invalid Google certificate", error);
        }
        String cacheControl = response.getHeaders().getCacheControl();
        var matcher = MAX_AGE.matcher(cacheControl == null ? "" : cacheControl);
        long maxAge = matcher.find() ? Math.min(Long.parseLong(matcher.group(1)), 86400) : 300;
        keys = Map.copyOf(parsed);
        expiresAt = now.plusSeconds(maxAge);
    }
}
