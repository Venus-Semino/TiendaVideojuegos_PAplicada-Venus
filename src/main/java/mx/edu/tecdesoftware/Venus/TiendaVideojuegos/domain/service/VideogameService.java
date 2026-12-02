package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service;

import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.Videogame;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository.VideogameRepository;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository.ConsoleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;
import java.util.Optional;

@Service
public class VideogameService {
    private final VideogameRepository games;
    private final ConsoleRepository consoles;

    public VideogameService(VideogameRepository games, ConsoleRepository consoles) {
        this.games = games;
        this.consoles = consoles;
    }

    public List<Videogame> getAll() { return games.getAll(); }
    public Optional<Videogame> getById(Integer id) { return games.getById(id); }
    public Optional<Videogame> getByTitle(String title) { return games.getByTitle(title); }

    public Videogame save(Videogame game) {
        validate(game);
        game.setGameId(null);
        rejectDuplicate(game, null);
        return games.save(game);
    }

    @Transactional
    public Optional<Videogame> update(Integer id, Videogame game) {
        if (games.getById(id).isEmpty()) return Optional.empty();
        validate(game);
        rejectDuplicate(game, id);
        game.setGameId(id);
        return Optional.of(games.save(game));
    }

    private void rejectDuplicate(Videogame game, Integer id) {
        if (games.getByTitle(game.getTitle()).filter(existing -> !existing.getGameId().equals(id)).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe un videojuego con ese nombre.");
        }
    }

    private void validate(Videogame game) {
        if (game == null || game.getTitle() == null || game.getTitle().isBlank() || game.getTitle().trim().length() > 255) {
            throw badRequest("El nombre es obligatorio y debe tener hasta 255 caracteres.");
        }
        game.setTitle(game.getTitle().trim());
        if (game.getPrice() == null || !Double.isFinite(game.getPrice()) || game.getPrice() < 0 || game.getPrice() > 99999999.99) {
            throw badRequest("El precio debe ser válido y no negativo.");
        }
        if (game.getStock() == null || game.getStock() < 0) throw badRequest("El stock no puede ser negativo.");
        if (game.getCategory() == null || game.getCategory().isBlank() || game.getCategory().trim().length() > 120) {
            throw badRequest("La categoría es obligatoria y debe tener hasta 120 caracteres.");
        }
        game.setCategory(game.getCategory().trim());
        if (game.getConsoleId() == null || consoles.getConsole(game.getConsoleId()).isEmpty()) {
            throw badRequest("Selecciona una plataforma existente.");
        }
        if (game.getImageUrl() != null && !game.getImageUrl().isBlank()) {
            String value = game.getImageUrl().trim();
            try {
                URI uri = URI.create(value);
                if (value.length() > 2048 || !"https".equals(uri.getScheme()) || uri.getHost() == null ||
                        !uri.getHost().endsWith(".supabase.co") || uri.getUserInfo() != null ||
                        uri.getQuery() != null || uri.getFragment() != null ||
                        !uri.normalize().getPath().startsWith("/storage/v1/object/public/productos/") ||
                        uri.getPath().equals("/storage/v1/object/public/productos/")) {
                    throw new IllegalArgumentException();
                }
            } catch (IllegalArgumentException error) {
                throw badRequest("Usa una URL pública HTTPS del bucket productos de Supabase.");
            }
            game.setImageUrl(value);
        } else {
            game.setImageUrl(null);
        }
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    @Transactional
    public boolean delete(Integer id) {
        if (games.getById(id).isEmpty()) return false;
        games.delete(id);
        return true;
    }
}
