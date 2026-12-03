package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.persistence;

import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.SimulatedPurchase.*;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository.CheckoutRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;

@Repository
public class SimulatedPurchaseRepository implements CheckoutRepository {
    private final JdbcTemplate jdbc;
    public SimulatedPurchaseRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    private record Stock(int id, String title, BigDecimal price, int available) {}
    private record Saved(int id, BigDecimal total, int units, String fingerprint) {}

    @Override
    public Receipt purchase(String uid, Request request) {
        var items = request.items().stream().sorted(Comparator.comparing(Item::gameId)).toList();
        String fingerprint = fingerprint(items.stream().map(item -> item.gameId() + ":" + item.quantity() + ":" +
                item.expectedPrice().setScale(2).toPlainString()).collect(java.util.stream.Collectors.joining(";")));
        // Serialize retries across threads/processes, including before the first INSERT.
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", rs -> {}, uid + ":" + request.requestId());
        var saved = jdbc.query("""
                SELECT c.id_compra, c.total, c.request_fingerprint, coalesce(sum(cv.cantidad),0) AS units
                FROM compras c LEFT JOIN compras_videojuegos cv ON cv.id_compra=c.id_compra
                WHERE c.firebase_uid=? AND c.request_key=?
                GROUP BY c.id_compra, c.total, c.request_fingerprint
                """, (rs, row) -> new Saved(rs.getInt("id_compra"), rs.getBigDecimal("total"),
                rs.getInt("units"), rs.getString("request_fingerprint")), uid, request.requestId());
        if (!saved.isEmpty()) {
            var previous = saved.getFirst();
            if (!previous.fingerprint().equals(fingerprint)) throw conflict("La solicitud ya corresponde a otra selección.");
            return receipt(previous.id(), previous.total(), previous.units());
        }
        var stocks = new java.util.ArrayList<Stock>();
        BigDecimal total = BigDecimal.ZERO;
        int units = 0;
        // Stable ordering prevents deadlocks between carts containing the same games.
        for (var item : items) {
            var rows = jdbc.query("SELECT id,titulo,precio,stock FROM videojuegos WHERE id=? FOR UPDATE",
                    (rs, row) -> new Stock(rs.getInt("id"), rs.getString("titulo"),
                            rs.getBigDecimal("precio"), rs.getInt("stock")), item.gameId());
            if (rows.isEmpty()) throw conflict("Un videojuego ya no está disponible. Revisa el carrito.");
            var game = rows.getFirst();
            if (game.price().compareTo(item.expectedPrice()) != 0) throw conflict("El precio de " + game.title() + " cambió. Revisa el carrito antes de pagar.");
            if (game.available() < item.quantity()) throw conflict("No hay suficientes existencias de " + game.title() + ".");
            stocks.add(game);
            total = total.add(game.price().multiply(BigDecimal.valueOf(item.quantity())));
            units = Math.addExact(units, item.quantity());
        }
        if (total.compareTo(new BigDecimal("99999999999999.99")) > 0) throw conflict("El importe supera el límite por compra.");
        Integer purchaseId = jdbc.queryForObject("""
                INSERT INTO compras(id_cliente,fecha,medio_pago,firebase_uid,request_key,request_fingerprint,total)
                VALUES(NULL,CURRENT_TIMESTAMP,'SIMULADA',?,?,?,?) RETURNING id_compra
                """, Integer.class, uid, request.requestId(), fingerprint, total);
        for (int index = 0; index < items.size(); index++) {
            var item = items.get(index);
            jdbc.update("INSERT INTO compras_videojuegos(id_compra,id_videojuego,cantidad,precio_unitario) VALUES(?,?,?,?)",
                    purchaseId, item.gameId(), item.quantity(), stocks.get(index).price());
            int changed = jdbc.update("UPDATE videojuegos SET stock=stock-? WHERE id=? AND stock>=?",
                    item.quantity(), item.gameId(), item.quantity());
            if (changed != 1) throw conflict("Las existencias cambiaron. Revisa el carrito.");
        }
        return receipt(purchaseId, total, units);
    }
    private Receipt receipt(int id, BigDecimal total, int units) {
        return new Receipt(id, total, total, units, "MXN", true);
    }
    private ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
    private String fingerprint(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
