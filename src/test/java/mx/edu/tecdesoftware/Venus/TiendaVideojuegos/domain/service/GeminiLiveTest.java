package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.Assistant.*;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository.VideogameRepository;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.Videogame;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.infrastructure.GeminiAssistantProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.json.JsonMapper;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
@EnabledIfEnvironmentVariable(named="GEMINI_API_KEY",matches=".+")
class GeminiLiveTest {
    @Test void actualGeminiUsesOnlyExportedCommercialCatalog() throws Exception {
        String path=System.getenv("PLAY_LIVE_CATALOG");
        org.junit.jupiter.api.Assumptions.assumeTrue(path!=null,"Se requiere exportación comercial de solo lectura.");
        var mapper=JsonMapper.builder().build();var rows=mapper.readTree(Files.readString(Path.of(path)));
        var games=new ArrayList<Videogame>();
        for(var row:rows){var game=new Videogame();game.setGameId(row.path("id").asInt());game.setTitle(row.path("name").asText());
            game.setPrice(row.path("price").asDouble());game.setStock(row.path("stock").asInt());game.setCategory(row.path("category").asText());
            game.setConsoleName(row.path("platform").asText());game.setConsoleId(row.path("consoleId").asInt());
            game.setImageUrl(row.path("imageUrl").isNull()?null:row.path("imageUrl").asText());games.add(game);}
        assertFalse(games.isEmpty());
        var repository=mock(VideogameRepository.class);when(repository.getAll()).thenReturn(games);
        var service=new AssistantService(repository,new GeminiAssistantProvider(System.getenv().getOrDefault("GEMINI_MODEL","gemini-3.5-flash-lite")));
        var reply=service.chat("live-test-not-sent-to-provider",new Request("Recomiéndame videojuegos disponibles de este catálogo",List.of()));
        assertEquals("gemini",reply.source());assertFalse(reply.message().isBlank());
        assertTrue(reply.products().stream().allMatch(p -> games.stream().anyMatch(g -> g.getGameId()==p.id() && g.getStock()==p.stock())));
        var cheap=service.chat("live-test-not-sent-to-provider",new Request("Recomiéndame tres videojuegos disponibles que cuesten menos de $500",List.of()));
        assertEquals(3,cheap.products().size());assertTrue(cheap.products().stream().allMatch(p -> p.price().compareTo(new java.math.BigDecimal("500"))<0 && p.stock()>0));
        var xbox=service.chat("live-test-not-sent-to-provider",new Request("¿Qué videojuegos disponibles tienen para Xbox?",List.of()));
        assertFalse(xbox.products().isEmpty());assertTrue(xbox.products().stream().allMatch(p -> p.platform().contains("Xbox") && p.stock()>0));
        var sandbox=games.stream().filter(g -> "Sandbox".equals(g.getCategory()) && g.getStock()>0).min(java.util.Comparator.comparingDouble(Videogame::getPrice)).orElseThrow();
        var cheapest=service.chat("live-test-not-sent-to-provider",new Request("¿Cuál es el videojuego más barato de la categoría Sandbox?",List.of()));
        assertEquals(1,cheapest.products().size());assertEquals(sandbox.getGameId(),cheapest.products().getFirst().id());
        var bundle=service.chat("live-test-not-sent-to-provider",new Request("Combina Portal 2, Stardew Valley y Terraria con un presupuesto máximo de $500",List.of()));
        assertEquals(Set.of(15,16,17),bundle.products().stream().map(Product::id).collect(java.util.stream.Collectors.toSet()));
        assertTrue(bundle.products().stream().map(Product::price).reduce(java.math.BigDecimal.ZERO,java.math.BigDecimal::add).compareTo(new java.math.BigDecimal("500"))<=0);
    }
}
