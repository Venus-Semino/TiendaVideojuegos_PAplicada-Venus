package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.checkout;

import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.SimulatedPurchase.*;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service.CheckoutService;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security.FirebaseTokenVerifier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.jpa.hibernate.ddl-auto=validate", "firebase.catalog-admin-uid=test-approved-admin"})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="CHECKOUT_TEST_DB_URL", matches=".+")
class CheckoutPostgresTest {
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("CHECKOUT_TEST_DB_URL"));
        properties.add("spring.datasource.username", () -> System.getenv().getOrDefault("CHECKOUT_TEST_DB_USER", "venus"));
        properties.add("spring.datasource.password", () -> "");
    }
    @Autowired CheckoutService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @MockitoBean FirebaseTokenVerifier firebase;
    @MockitoBean mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security.SupabaseTokenVerifier supabase;
    @MockitoBean mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository.AssistantProvider assistant;
    int game;
    boolean isolatedDatabaseVerified = false;
    List<Map<String,Object>> baseline;
    @BeforeEach void setup() {
        String guard=System.getenv("CHECKOUT_TEST_GUARD");
        assertNotNull(guard,"Ejecuta database/tests/check_checkout.py; no apuntes estas pruebas a una base existente.");
        assertEquals(guard,jdbc.queryForObject("SELECT token FROM venus_checkout_test_guard",String.class));
        isolatedDatabaseVerified=true;
        when(firebase.verifyIdentity("test-admin")).thenReturn(new FirebaseTokenVerifier.Identity("test-approved-admin", false));
        when(firebase.verifyIdentity("test-client")).thenReturn(new FirebaseTokenVerifier.Identity("test-client-uid", true));
        when(firebase.verifyIdentity("test-twitch")).thenThrow(new IllegalArgumentException("Not Firebase"));
        when(supabase.verify("test-twitch")).thenReturn("twitch:67eff522-5650-4690-abab-1e85b38475b2");
        baseline = jdbc.queryForList("SELECT * FROM videojuegos WHERE id<=11 ORDER BY id");
        game = jdbc.queryForObject("INSERT INTO videojuegos(titulo,precio,consola_id,stock,categoria) VALUES(?,10.25,1,3,'Prueba') RETURNING id", Integer.class, "Temporal " + UUID.randomUUID());
    }
    @AfterEach void clean() {
        if (!isolatedDatabaseVerified) return;
        jdbc.update("DELETE FROM compras_videojuegos WHERE id_compra IN (SELECT id_compra FROM compras WHERE (firebase_uid LIKE 'test-%' OR firebase_uid='twitch:67eff522-5650-4690-abab-1e85b38475b2'))");
        jdbc.update("DELETE FROM compras WHERE (firebase_uid LIKE 'test-%' OR firebase_uid='twitch:67eff522-5650-4690-abab-1e85b38475b2')");
        jdbc.update("DELETE FROM videojuegos WHERE id>11");
        assertEquals(baseline, jdbc.queryForList("SELECT * FROM videojuegos WHERE id<=11 ORDER BY id"), "Los once juegos conservados no cambian");
    }
    Request request(int quantity) { return new Request(UUID.randomUUID(), List.of(new Item(game, quantity, new BigDecimal("10.25")))); }
    int stock() { return jdbc.queryForObject("SELECT stock FROM videojuegos WHERE id=?", Integer.class, game); }
    int purchases() { return jdbc.queryForObject("SELECT count(*) FROM compras WHERE (firebase_uid LIKE 'test-%' OR firebase_uid='twitch:67eff522-5650-4690-abab-1e85b38475b2')", Integer.class); }

    @Test void purchasePersistsHeaderLinesPricesAndStock() {
        var receipt = service.purchase("test-client-uid", request(2));
        assertEquals(1, stock()); assertEquals(1, purchases()); assertEquals(new BigDecimal("20.50"), receipt.total());
        assertEquals(2, receipt.units()); assertTrue(receipt.simulated()); assertEquals("MXN", receipt.currency());
        assertEquals(new BigDecimal("10.25"), jdbc.queryForObject("SELECT precio_unitario FROM compras_videojuegos WHERE id_compra=?", BigDecimal.class, receipt.purchaseId()));
        assertEquals("SIMULADA", jdbc.queryForObject("SELECT medio_pago FROM compras WHERE id_compra=?", String.class, receipt.purchaseId()));
    }
    @Test void insufficientStockRollsBack() {
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.purchase("test-client-uid", request(4))).getStatusCode().value());
        assertEquals(3, stock()); assertEquals(0, purchases());
    }
    @Test void changedPriceRequiresReviewBeforeBuying() {
        var request = request(1); jdbc.update("UPDATE videojuegos SET precio=20 WHERE id=?", game);
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.purchase("test-client-uid", request)).getStatusCode().value());
        assertEquals(3, stock()); assertEquals(0, purchases());
    }
    @Test void repeatedRequestReturnsTheOriginalPurchase() {
        var request = request(2); var first = service.purchase("test-client-uid", request);
        var second = service.purchase("test-client-uid", request);
        assertEquals(first, second); assertEquals(1, stock()); assertEquals(1, purchases());
    }
    @Test void sameKeyCannotBeUsedForAnotherCart() {
        var request = request(1); service.purchase("test-client-uid", request);
        var changed = new Request(request.requestId(), List.of(new Item(game,2,new BigDecimal("10.25"))));
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.purchase("test-client-uid", changed)).getStatusCode().value());
        assertEquals(2, stock()); assertEquals(1, purchases());
    }
    @Test void concurrentDuplicatesOnlyDecrementOnce() throws Exception {
        var request = request(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> service.purchase("test-client-uid", request));
            var b = pool.submit(() -> service.purchase("test-client-uid", request));
            assertEquals(a.get(15,TimeUnit.SECONDS), b.get(15,TimeUnit.SECONDS));
        }
        assertEquals(1, stock()); assertEquals(1, purchases());
    }
    @Test void concurrentBuyersCannotOversellLastUnit() throws Exception {
        jdbc.update("UPDATE videojuegos SET stock=1 WHERE id=?", game);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> buyer = () -> { try { service.purchase("test-"+UUID.randomUUID(), request(1)); return true; }
                catch (ResponseStatusException conflict) { assertEquals(409, conflict.getStatusCode().value()); return false; } };
            var a = pool.submit(buyer); var b = pool.submit(buyer);
            assertNotEquals(a.get(15,TimeUnit.SECONDS), b.get(15,TimeUnit.SECONDS));
        }
        assertEquals(0, stock()); assertEquals(1, purchases());
    }
    @Test void invalidSecondItemNeverPartiallyChargesFirst() {
        var request = new Request(UUID.randomUUID(), List.of(new Item(game,1,new BigDecimal("10.25")), new Item(2147483647,1,BigDecimal.ONE)));
        assertThrows(ResponseStatusException.class, () -> service.purchase("test-client-uid", request));
        assertEquals(3, stock()); assertEquals(0, purchases());
    }
    @Test void emptyDuplicateAndZeroQuantityRejected() {
        assertThrows(ResponseStatusException.class, () -> service.purchase("test-client-uid", new Request(UUID.randomUUID(),List.of())));
        assertThrows(ResponseStatusException.class, () -> service.purchase("test-client-uid", request(0)));
        var item = request(1).items().getFirst();
        assertThrows(ResponseStatusException.class, () -> service.purchase("test-client-uid", new Request(UUID.randomUUID(),List.of(item,item))));
        assertEquals(0, purchases());
    }

    @Test void failureAfterFirstStockUpdateRollsBackEverything() {
        int second = jdbc.queryForObject("INSERT INTO videojuegos(titulo,precio,consola_id,stock,categoria) VALUES(?,1,1,20,'Prueba') RETURNING id", Integer.class, "Temporal fallo " + UUID.randomUUID());
        var request = new Request(UUID.randomUUID(),List.of(new Item(game,1,new BigDecimal("10.25")),new Item(second,1,new BigDecimal("1.00"))));
        assertThrows(org.springframework.dao.DataAccessException.class, () -> service.purchase("test-client-uid",request));
        assertEquals(3,stock()); assertEquals(0,purchases());
        assertEquals(20,jdbc.queryForObject("SELECT stock FROM videojuegos WHERE id=?",Integer.class,second));
    }
    @Test void authorizedCrudReallyPersistsInPostgres() throws Exception {
        String title = "CRUD temporal " + UUID.randomUUID();
        String body = "{\"title\":\""+title+"\",\"price\":15.25,\"stock\":5,\"category\":\"Prueba\",\"consoleId\":1}";
        mvc.perform(post("/videogames").header("Authorization","Bearer test-admin").contentType("application/json").content(body)).andExpect(status().isCreated());
        int id=jdbc.queryForObject("SELECT id FROM videojuegos WHERE titulo=?",Integer.class,title);
        mvc.perform(get("/videogames/"+id).header("Authorization","Bearer test-client")).andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(5));
        mvc.perform(put("/videogames/"+id).header("Authorization","Bearer test-admin").contentType("application/json").content(body.replace("15.25","18.50").replace("\"stock\":5","\"stock\":7"))).andExpect(status().isOk());
        assertEquals(new BigDecimal("18.50"),jdbc.queryForObject("SELECT precio FROM videojuegos WHERE id=?",BigDecimal.class,id));
        assertEquals(7,jdbc.queryForObject("SELECT stock FROM videojuegos WHERE id=?",Integer.class,id));
        mvc.perform(delete("/videogames/"+id).header("Authorization","Bearer test-admin")).andExpect(status().isOk());
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM videojuegos WHERE id=?",Integer.class,id));
    }
    @Test void clientWithAdminClaimCannotCreateUpdateOrDelete() throws Exception {
        for (var action: List.of(post("/videogames"),put("/videogames/"+game),delete("/videogames/"+game))) {
            mvc.perform(action.header("Authorization","Bearer test-client").contentType("application/json").content("{}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/auth/me").header("Authorization","Bearer test-client")).andExpect(status().isOk()).andExpect(jsonPath("$.canManageCatalog").value(false));
        mvc.perform(get("/auth/me").header("Authorization","Bearer test-admin")).andExpect(status().isOk()).andExpect(jsonPath("$.canManageCatalog").value(true));
    }
    @Test void purchasedGameCannotBeDeletedAndHistoryRemains() throws Exception {
        service.purchase("test-client-uid",request(1));
        mvc.perform(delete("/videogames/"+game).header("Authorization","Bearer test-admin"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("compras existentes")));
        assertEquals(1,purchases()); assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM compras_videojuegos WHERE id_videojuego=?",Integer.class,game));
        assertEquals(2,stock());
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> jdbc.update("DELETE FROM videojuegos WHERE id=?",game));
        assertEquals(1,purchases());
    }
    @Test void checkoutEndpointUsesVerifiedIdentityAndIsAuthenticated() throws Exception {
        String body="{\"requestId\":\""+UUID.randomUUID()+"\",\"items\":[{\"gameId\":"+game+",\"quantity\":1,\"expectedPrice\":\"10.25\"}]}";
        mvc.perform(post("/purchases/simulated").contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post("/purchases/simulated").header("Authorization","Bearer test-admin").contentType("application/json").content(body)).andExpect(status().isForbidden());
        assertEquals(3, stock()); assertEquals(0, purchases());
        mvc.perform(post("/purchases/simulated").header("Authorization","Bearer test-client").contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.simulated").value(true)).andExpect(jsonPath("$.units").value(1));
        assertEquals("test-client-uid",jdbc.queryForObject("SELECT firebase_uid FROM compras WHERE firebase_uid=?",String.class,"test-client-uid"));
    }
    @Test void assistantReadsPostgresAndOnlyClientsCanUseIt() throws Exception {
        when(assistant.plan(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any())).thenAnswer(invocation -> {
            java.util.List<mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.Assistant.Product> catalog=invocation.getArgument(1);
            assertEquals(12,catalog.size());assertTrue(catalog.stream().anyMatch(p -> p.id()==game && p.price().compareTo(new BigDecimal("10.25"))==0));
            return new mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.Assistant.Plan("recommend",List.of(game),new BigDecimal("500"),null,"Prueba",null,true);
        });
        String body="{\"message\":\"Juegos por menos de $500\",\"history\":[]}";
        mvc.perform(post("/assistant/messages").contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post("/assistant/messages").header("Authorization","Bearer test-admin").contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/assistant/messages").header("Authorization","Bearer test-client").contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.products[0].id").value(game)).andExpect(jsonPath("$.products[0].stock").value(3));
        assertEquals(3,stock());assertEquals(0,purchases());
    }

    @Test void twitchCheckoutPersistsSeparateIdentityAndKeepsFirebasePurchase() throws Exception {
        var firebaseReceipt = service.purchase("test-client-uid", request(1));
        UUID requestId = UUID.randomUUID();
        String body="{\"requestId\":\""+requestId+"\",\"items\":[{\"gameId\":"+game+",\"quantity\":1,\"expectedPrice\":\"10.25\"}]}";
        for (int attempt=0; attempt<2; attempt++) {
            mvc.perform(post("/purchases/simulated").header("Authorization","Bearer test-twitch")
                    .contentType("application/json").content(body))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.units").value(1));
        }
        assertEquals(1,stock()); assertEquals(2,purchases());
        assertEquals("twitch:67eff522-5650-4690-abab-1e85b38475b2", jdbc.queryForObject(
                "SELECT firebase_uid FROM compras WHERE request_key=?", String.class, requestId));
        assertEquals("test-client-uid", jdbc.queryForObject("SELECT firebase_uid FROM compras WHERE id_compra=?",String.class,firebaseReceipt.purchaseId()));
        mvc.perform(get("/auth/me").header("Authorization","Bearer test-twitch"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("CLIENTE"));
    }

}
