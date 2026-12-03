package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security;

import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.Videogame;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.Console;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository.ConsoleRepository;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository.VideogameRepository;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service.VideogameService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VideogameServiceTest {
    private final VideogameRepository games = mock(VideogameRepository.class);
    private final ConsoleRepository consoles = mock(ConsoleRepository.class);
    private final VideogameService service = new VideogameService(games, consoles);
    private static final String IMAGE = "https://fixture.supabase.co/storage/v1/object/public/productos/cover.jpg";
    private Videogame game() {
        var game = new Videogame();
        game.setGameId(99); game.setTitle(" Contract fixture "); game.setPrice(99.99);
        game.setConsoleId(1); game.setStock(4); game.setCategory(" Puzles "); game.setImageUrl(IMAGE);
        return game;
    }
    @BeforeEach void setup() {
        when(consoles.getConsole(1)).thenReturn(Optional.of(new Console()));
        when(games.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }
    @Test void creationPreservesImageAndUsesNewId() {
        var result = service.save(game());
        assertNull(result.getGameId()); assertEquals(IMAGE, result.getImageUrl());
        assertEquals("Contract fixture", result.getTitle()); assertEquals("Puzles", result.getCategory());
    }
    @Test void updateUsesPathIdAndPersistsImage() {
        when(games.getById(1)).thenReturn(Optional.of(game()));
        var result = service.update(1, game()).orElseThrow();
        assertEquals(1, result.getGameId()); assertEquals(IMAGE, result.getImageUrl());
        verify(games).save(result);
    }
    @Test void missingUpdateDoesNotInsert() {
        assertTrue(service.update(404, game()).isEmpty()); verify(games, never()).save(any());
    }
    @Test void invalidFieldsCannotReachPersistence() {
        var game = game(); game.setStock(-1);
        assertThrows(ResponseStatusException.class, () -> service.save(game));
        game.setStock(1); game.setPrice(Double.NaN);
        assertThrows(ResponseStatusException.class, () -> service.save(game));
        game.setPrice(1.0); game.setConsoleId(999);
        assertThrows(ResponseStatusException.class, () -> service.save(game));
        verify(games, never()).save(any());
    }
    @Test void invalidAndPrivateImageUrlsRejected() {
        for (var url : new String[]{"http://fixture.supabase.co/storage/v1/object/public/productos/a.jpg", "https://evil.test/a.jpg", "https://fixture.supabase.co/storage/v1/object/sign/productos/a.jpg?token=secret", "https://fixture.supabase.co/storage/v1/object/public/productos/../private/a.jpg", "https://fixture.supabase.co/storage/v1/object/public/productos/"}) {
            var game = game(); game.setImageUrl(url);
            assertThrows(ResponseStatusException.class, () -> service.save(game));
        }
        verify(games, never()).save(any());
    }
    @Test void legacyRowsCanKeepMissingImage() {
        var game = game(); game.setImageUrl(null); assertNull(service.save(game).getImageUrl());
    }
    @Test void duplicateIsConflict() {
        when(games.getByTitle("Contract fixture")).thenReturn(Optional.of(game()));
        var error = assertThrows(ResponseStatusException.class, () -> service.save(game()));
        assertEquals(409, error.getStatusCode().value()); verify(games, never()).save(any());
    }
    @Test void deleteRequiresExistingId() {
        assertFalse(service.delete(404)); verify(games, never()).delete(any());
        when(games.getById(1)).thenReturn(Optional.of(game())); assertTrue(service.delete(1)); verify(games).delete(1);
    }
}
