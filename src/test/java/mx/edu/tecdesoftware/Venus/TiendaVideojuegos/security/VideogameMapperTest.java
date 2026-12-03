package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security;

import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.Videogame;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.persistence.entity.Consola;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.persistence.entity.Videojuego;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.persistence.mapper.VideogameMapper;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import static org.junit.jupiter.api.Assertions.*;

class VideogameMapperTest {
    private final VideogameMapper mapper = Mappers.getMapper(VideogameMapper.class);

    @Test void stockAndCategoryReachJsonDomain() {
        var entity = new Videojuego();
        entity.setId(7); entity.setTitulo("Contract fixture"); entity.setPrecio(129.99);
        entity.setImageUrl("https://fixture.supabase.co/storage/v1/object/public/productos/a.jpg"); entity.setStock(8); entity.setCategoria("Puzles");
        var console = new Consola(); console.setNombre("PC"); console.setId(2); entity.setConsola(console);
        var dto = mapper.toVideogame(entity);
        assertEquals(entity.getImageUrl(), dto.getImageUrl()); assertEquals("PC", dto.getConsoleName());
        assertEquals(8, dto.getStock()); assertEquals("Puzles", dto.getCategory());
        assertEquals("Contract fixture", dto.getTitle()); assertEquals(2, dto.getConsoleId());
    }
    @Test void writesPreserveStockAndCategory() {
        var dto = new Videogame();
        dto.setImageUrl("https://fixture.supabase.co/storage/v1/object/public/productos/a.jpg"); dto.setConsoleName("Do not rename console"); dto.setGameId(7); dto.setTitle("Contract fixture"); dto.setPrice(129.99);
        dto.setConsoleId(2); dto.setStock(8); dto.setCategory("Puzles");
        var entity = mapper.toEntity(dto);
        assertEquals(dto.getImageUrl(), entity.getImageUrl()); assertNull(entity.getConsola().getNombre());
        assertEquals(8, entity.getStock()); assertEquals("Puzles", entity.getCategoria());
        assertEquals(2, entity.getConsola().getId());
    }
}
