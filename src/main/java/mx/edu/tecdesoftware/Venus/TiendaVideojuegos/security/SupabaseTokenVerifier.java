package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/** Validates the access token with Supabase Auth, including legacy signing keys.
 * Uses only the public API key. Never trusts user_metadata for authorization. */
@Component
public class SupabaseTokenVerifier {
    private final RestClient client;
    private final String publicKey;

    @org.springframework.beans.factory.annotation.Autowired
    public SupabaseTokenVerifier(
            @Value("${supabase.public-key:${SUPABASE_PUBLISHABLE_KEY:${SUPABASE_PUBLIC_KEY:sb_publishable_PmQ7tCw1V4SBl3eXW4dnZA_cyRPF7KP}}}") String publicKey) {
        this(publicKey, defaultClient());
    }

    SupabaseTokenVerifier(String publicKey, RestClient.Builder builder) {
        if (!isPublicKey(publicKey)) {
            throw new IllegalArgumentException("Supabase requires a publishable or anon key");
        }
        this.publicKey = publicKey;
        this.client = builder.baseUrl("https://ahyvwepvaergvxopyfjt.supabase.co/auth/v1").build();
    }

    private static RestClient.Builder defaultClient() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().requestFactory(factory);
    }

    private static boolean isPublicKey(String key) {
        if (key == null || key.isBlank()) return false;
        if (key.startsWith("sb_publishable_")) return key.length() > 20;
        try {
            String[] parts = key.split("\\.");
            if (parts.length != 3) return false;
            var claims = tools.jackson.databind.json.JsonMapper.builder().build()
                    .readTree(java.util.Base64.getUrlDecoder().decode(parts[1]));
            return "anon".equals(claims.path("role").asText());
        } catch (RuntimeException invalidKey) {
            return false;
        }
    }

    public String verify(String token) {
        if (publicKey.isBlank() || token == null || token.isBlank() || token.length() > 16384) {
            throw new IllegalArgumentException("Invalid Twitch session");
        }
        Map<?, ?> user = client.get().uri("/user")
                .header("apikey", publicKey)
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve().body(Map.class);
        return identity(user);
    }

    static String identity(Map<?, ?> user) {
        if (user == null || !(user.get("id") instanceof String id) ||
                !(user.get("app_metadata") instanceof Map<?, ?> metadata) ||
                !"twitch".equals(metadata.get("provider")) ||
                !"authenticated".equals(user.get("role"))) {
            throw new IllegalArgumentException("Invalid Twitch identity");
        }
        // Separate namespace from Firebase UIDs; do not merge accounts by email.
        return "twitch:" + UUID.fromString(id);
    }
}
