package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.persistence;

import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.Videogame;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository.VideogameRepository;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.persistence.crud.VideojuegoCrudRepository;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.persistence.entity.Videojuego;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.persistence.mapper.VideogameMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Optional;

@Repository
public class VideojuegoRepository implements VideogameRepository {

    @Autowired
    private VideojuegoCrudRepository videojuegoCrudRepository;

    @Autowired
    private VideogameMapper mapper;

    @Autowired private EntityManager entityManager;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Override
    public List<Videogame> getAll() {
        List<Videojuego> videojuegos = (List<Videojuego>) videojuegoCrudRepository.findAll();
        // Asegúrate de tener toVideogames (en plural) en tu VideogameMapper
        return mapper.toVideogames(videojuegos);
    }

    @Override
    public Optional<Videogame> getById(Integer id) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return Optional.ofNullable(entityManager.find(Videojuego.class, id, LockModeType.PESSIMISTIC_WRITE))
                    .map(mapper::toVideogame);
        }
        return videojuegoCrudRepository.findById(id).map(mapper::toVideogame);
    }

    @Override
    public Optional<Videogame> getByTitle(String title) {
        return videojuegoCrudRepository.findByTitulo(title).map(videojuego -> mapper.toVideogame(videojuego));
    }

    @Override
    public Videogame save(Videogame videogame) {
        Videojuego videojuego = mapper.toEntity(videogame);
        return mapper.toVideogame(videojuegoCrudRepository.save(videojuego));
    }

    @Override
    public void delete(Integer id) {
        if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM compras_videojuegos WHERE id_videojuego=?)",Boolean.class,id))) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
                    "No se puede eliminar el videojuego porque está asociado a compras existentes.");
        }
        videojuegoCrudRepository.deleteById(id);
    }
}