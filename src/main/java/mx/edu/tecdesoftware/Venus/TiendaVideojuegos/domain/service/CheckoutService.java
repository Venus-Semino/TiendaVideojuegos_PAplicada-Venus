package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service;

import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.SimulatedPurchase.*;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository.CheckoutRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.HashSet;

@Service
public class CheckoutService {
    private final CheckoutRepository purchases;
    public CheckoutService(CheckoutRepository purchases) { this.purchases = purchases; }

    @Transactional
    public Receipt purchase(String uid, Request request) {
        if (uid == null || uid.isBlank() || uid.length() > 128) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (request == null || request.requestId() == null || request.items() == null ||
                request.items().isEmpty() || request.items().size() > 100) throw invalid();
        var ids = new HashSet<Integer>();
        for (var item : request.items()) {
            if (item == null || item.gameId() == null || item.gameId() < 1 || !ids.add(item.gameId()) ||
                    item.quantity() == null || item.quantity() < 1 || item.quantity() > 1000000 ||
                    item.expectedPrice() == null || item.expectedPrice().signum() < 0 ||
                    item.expectedPrice().scale() > 2 || item.expectedPrice().compareTo(new java.math.BigDecimal("99999999.99")) > 0) throw invalid();
        }
        return purchases.purchase(uid, request);
    }
    private ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Revisa los productos y cantidades del carrito.");
    }
}
