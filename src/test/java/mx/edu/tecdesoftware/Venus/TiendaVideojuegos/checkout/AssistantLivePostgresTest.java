package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.checkout;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security.FirebaseTokenVerifier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
/** Real PostgreSQL and Gemini; only Firebase identity is doubled in this test context. */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="GEMINI_API_KEY",matches=".+")
class AssistantLivePostgresTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean FirebaseTokenVerifier firebase;
    @Test void httpCatalogGeminiAndValidatedCardsUseNoWrites() throws Exception {
        String guard=System.getenv("CHECKOUT_TEST_GUARD");
        org.junit.jupiter.api.Assumptions.assumeTrue(guard!=null,"Usar check_checkout.py para PostgreSQL aislado.");
        assertEquals(guard,jdbc.queryForObject("SELECT token FROM venus_checkout_test_guard",String.class));
        when(firebase.verifyIdentity("live-test-client")).thenReturn(new FirebaseTokenVerifier.Identity("live-test-client",false));
        var before=jdbc.queryForList("SELECT * FROM videojuegos ORDER BY id");
        mvc.perform(post("/assistant/messages").header("Authorization","Bearer live-test-client").contentType("application/json")
            .content("{\"message\":\"Selecciona un videojuego disponible de este catálogo por menos de $500\",\"history\":[]}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.source").value("gemini")).andExpect(jsonPath("$.products").isNotEmpty());
        assertEquals(before,jdbc.queryForList("SELECT * FROM videojuegos ORDER BY id"));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM compras",Integer.class));
    }
}
