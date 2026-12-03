package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class SupabaseTokenVerifierTest {
    private final String id = "67eff522-5650-4690-abab-1e85b38475b2";
    @Test void twitchIdentityHasSeparateNamespaceAndIgnoresUserRoles() {
        assertEquals("twitch:" + id, SupabaseTokenVerifier.identity(Map.of(
                "id", id, "role", "authenticated", "app_metadata", Map.of("provider", "twitch"),
                "user_metadata", Map.of("role", "ADMIN", "canManageCatalog", true))));
    }
    @Test void forgedOrDifferentProviderIdentitiesAreRejected() {
        for (var user : java.util.List.of(
                Map.of(),
                Map.of("id", id, "role", "authenticated", "user_metadata", Map.of("provider", "twitch")),
                Map.of("id", id, "role", "authenticated", "app_metadata", Map.of("provider", "google")),
                Map.of("id", id, "role", "service_role", "app_metadata", Map.of("provider", "twitch")),
                Map.of("id", "invalid", "role", "authenticated", "app_metadata", Map.of("provider", "twitch")))) {
            assertThrows(IllegalArgumentException.class, () -> SupabaseTokenVerifier.identity(user));
        }
        assertThrows(IllegalArgumentException.class, () -> SupabaseTokenVerifier.identity(null));
    }
    @Test void checksTokenWithSupabaseAndUsesOnlyPublicKey() {
        var builder = org.springframework.web.client.RestClient.builder();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(builder).build();
        var verifier = new SupabaseTokenVerifier("sb_publishable_test_public_key", builder);
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                "https://ahyvwepvaergvxopyfjt.supabase.co/auth/v1/user"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.header("apikey", "sb_publishable_test_public_key"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.header("Authorization", "Bearer access-token"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(
                        "{\"id\":\""+id+"\",\"role\":\"authenticated\",\"app_metadata\":{\"provider\":\"twitch\"}}",
                        org.springframework.http.MediaType.APPLICATION_JSON));
        assertEquals("twitch:" + id, verifier.verify("access-token"));
        server.verify();
    }
    @Test void rejectedTokenAndUnavailableSupabaseFailClosed() {
        for (var status : java.util.List.of(org.springframework.http.HttpStatus.UNAUTHORIZED, org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE)) {
            var builder = org.springframework.web.client.RestClient.builder();
            var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(builder).build();
            var verifier = new SupabaseTokenVerifier("sb_publishable_test_public_key", builder);
            server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.anything())
                    .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withStatus(status));
            assertThrows(RuntimeException.class, () -> verifier.verify("invalid-token"));
            server.verify();
        }
    }
    @Test void secretAndServiceRoleKeysCannotBeConfigured() {
        String role = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("{\"role\":\"service_role\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        for (var key : java.util.List.of("", "sb_secret_forbidden", "header." + role + ".signature")) {
            assertThrows(IllegalArgumentException.class, () -> new SupabaseTokenVerifier(key));
        }
    }

}
