package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security;

import io.jsonwebtoken.JwtException;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.Videogame;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service.ClientService;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service.VideogameService;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.web.controller.VideogameController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.Client;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({VideogameController.class, mx.edu.tecdesoftware.Venus.TiendaVideojuegos.web.controller.SessionController.class,
        mx.edu.tecdesoftware.Venus.TiendaVideojuegos.web.controller.CheckoutController.class,
        mx.edu.tecdesoftware.Venus.TiendaVideojuegos.web.controller.AssistantController.class})
@Import({SecurityConfig.class, JwtFilter.class})
class CatalogSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired JwtFilter filter;
    @MockitoBean JwtUtil jwtUtil;
    @MockitoBean ClientService clients;
    @MockitoBean FirebaseTokenVerifier firebase;
    @MockitoBean SupabaseTokenVerifier supabase;
    @MockitoBean VideogameService games;
    @MockitoBean mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service.CheckoutService checkout;
    @MockitoBean mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service.AssistantService assistant;

    @BeforeEach void setup() {
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "catalogAdminUid", "admin-uid");
        when(jwtUtil.extractEmail(anyString())).thenThrow(new JwtException("Not legacy JWT"));
        when(firebase.verifyIdentity(anyString())).thenThrow(new JwtException("Invalid Firebase token"));
        doReturn(new FirebaseTokenVerifier.Identity("firebase-uid", false)).when(firebase).verifyIdentity("valid-firebase");
        doReturn(new FirebaseTokenVerifier.Identity("admin-uid", true)).when(firebase).verifyIdentity("admin-token");
        when(supabase.verify(anyString())).thenThrow(new IllegalArgumentException("Invalid Twitch token"));
        doReturn("twitch:67eff522-5650-4690-abab-1e85b38475b2").when(supabase).verify("valid-twitch");
        var game = new Videogame();
        game.setGameId(1); game.setTitle("Contract fixture"); game.setPrice(129.99);
        game.setStock(3); game.setCategory("Puzles");
        when(games.getAll()).thenReturn(List.of(game));
        when(games.update(org.mockito.ArgumentMatchers.eq(1), org.mockito.ArgumentMatchers.any())).thenReturn(Optional.of(game));
        when(games.delete(1)).thenReturn(true);
    }

    @Test void catalogRequiresAuthentication() throws Exception {
        mvc.perform(get("/videogames")).andExpect(status().isUnauthorized());
    }
    @Test void invalidFirebaseTokenRejected() throws Exception {
        mvc.perform(get("/videogames").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }
    @Test void validFirebaseReadsActualContract() throws Exception {
        mvc.perform(get("/videogames").header("Authorization", "Bearer valid-firebase"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Contract fixture"))
                .andExpect(jsonPath("$[0].stock").value(3)).andExpect(jsonPath("$[0].category").value("Puzles"));
    }
    @Test void legacyClientCannotManageCatalog() throws Exception {
        var client = new Client();
        client.setEmail("legacy@contract.test");
        doReturn("legacy@contract.test").when(jwtUtil).extractEmail("legacy-token");
        when(jwtUtil.validateToken("legacy-token", "legacy@contract.test")).thenReturn(true);
        when(clients.getByEmail("legacy@contract.test")).thenReturn(Optional.of(client));
        mvc.perform(post("/videogames").header("Authorization", "Bearer legacy-token")
                .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }
    @Test void firebaseCannotWriteCatalog() throws Exception {
        mvc.perform(post("/videogames").header("Authorization", "Bearer valid-firebase")
                .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }
    @Test void firebaseDoesNotGainClientAdministration() throws Exception {
        mvc.perform(get("/clients").header("Authorization", "Bearer valid-firebase"))
                .andExpect(status().isForbidden());
    }
    @Test void webPort3000PreflightWorksWithoutJwt() throws Exception {
        mvc.perform(options("/videogames").header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    }
    @Test void unknownOriginRejected() throws Exception {
        mvc.perform(options("/videogames").header("Origin", "http://attacker.invalid")
                .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }
    @Test void adminClaimAllowsCrudButNotOtherAdministration() throws Exception {
        mvc.perform(post("/videogames").header("Authorization", "Bearer admin-token").contentType("application/json").content("{}"))
                .andExpect(status().isCreated());
        mvc.perform(put("/videogames/1").header("Authorization", "Bearer admin-token").contentType("application/json").content("{}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/videogames/1").header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk());
        mvc.perform(get("/clients").header("Authorization", "Bearer admin-token"))
                .andExpect(status().isForbidden());
    }
    @Test void regularUserCannotPutOrDelete() throws Exception {
        mvc.perform(put("/videogames/1").header("Authorization", "Bearer valid-firebase").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/videogames/1").header("Authorization", "Bearer valid-firebase"))
                .andExpect(status().isForbidden());
    }
    @Test void sessionPermissionsAreComputedByServer() throws Exception {
        mvc.perform(get("/auth/me").header("Authorization", "Bearer valid-firebase"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.uid").value("firebase-uid"))
                .andExpect(jsonPath("$.canManageCatalog").value(false));
        mvc.perform(get("/auth/me").header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canManageCatalog").value(true));
        mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());
    }
    @Test void crudPreflightIncludesAuthorization() throws Exception {
        for (String method : List.of("POST", "PUT", "DELETE")) {
            mvc.perform(options("/videogames/1").header("Origin", "http://localhost:3000")
                    .header("Access-Control-Request-Method", method)
                    .header("Access-Control-Request-Headers", "authorization,content-type"))
                    .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
        }
    }

    @Test void configuredAdminUidAllowsOnlyCatalogAdministration() throws Exception {
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "catalogAdminUid", "firebase-uid");
        try {
            mvc.perform(get("/auth/me").header("Authorization", "Bearer valid-firebase"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.canManageCatalog").value(true));
            mvc.perform(post("/videogames").header("Authorization", "Bearer valid-firebase")
                    .contentType("application/json").content("{}"))
                    .andExpect(status().isCreated());
            mvc.perform(get("/clients").header("Authorization", "Bearer valid-firebase"))
                    .andExpect(status().isForbidden());
        } finally {
            org.springframework.test.util.ReflectionTestUtils.setField(filter, "catalogAdminUid", "admin-uid");
        }
    }
    @Test void adminClaimAloneNeverGrantsCatalogManagement() throws Exception {
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "catalogAdminUid", "another-uid");
        mvc.perform(get("/auth/me").header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canManageCatalog").value(false));
        mvc.perform(post("/videogames").header("Authorization", "Bearer admin-token").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }
    @Test void missingAdminConfigurationFailsClosed() throws Exception {
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "catalogAdminUid", "");
        mvc.perform(delete("/videogames/1").header("Authorization", "Bearer admin-token"))
                .andExpect(status().isForbidden());
    }

    @Test void twitchAlwaysClientAndNeverAdministratorEvenWithMatchingConfiguredUid() throws Exception {
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "catalogAdminUid", "twitch:67eff522-5650-4690-abab-1e85b38475b2");
        mvc.perform(get("/auth/me").header("Authorization", "Bearer valid-twitch"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("CLIENTE"))
                .andExpect(jsonPath("$.canManageCatalog").value(false));
        mvc.perform(get("/videogames").header("Authorization", "Bearer valid-twitch"))
                .andExpect(status().isOk());
        for (String path : List.of("/videogames", "/clients")) {
            mvc.perform(post(path).header("Authorization", "Bearer valid-twitch")
                    .contentType("application/json").content("{}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(put("/videogames/1").header("Authorization", "Bearer valid-twitch")
                .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/videogames/1").header("Authorization", "Bearer valid-twitch"))
                .andExpect(status().isForbidden());
    }

    @Test void twitchUsesSameCheckoutAndChatWithOwnIdentity() throws Exception {
        String uid = "twitch:67eff522-5650-4690-abab-1e85b38475b2";
        mvc.perform(post("/purchases/simulated").header("Authorization", "Bearer valid-twitch")
                .contentType("application/json").content("{\"requestId\":\"67eff522-5650-4690-abab-1e85b38475b2\",\"items\":[]}"))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(checkout).purchase(org.mockito.ArgumentMatchers.eq(uid), org.mockito.ArgumentMatchers.any());
        mvc.perform(post("/assistant/messages").header("Authorization", "Bearer valid-twitch")
                .contentType("application/json").content("{\"message\":\"Juegos de PC\",\"history\":[]}"))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(assistant).chat(org.mockito.ArgumentMatchers.eq(uid), org.mockito.ArgumentMatchers.any());
        mvc.perform(get("/clients").header("Authorization", "Bearer valid-twitch"))
                .andExpect(status().isForbidden());
    }

}
