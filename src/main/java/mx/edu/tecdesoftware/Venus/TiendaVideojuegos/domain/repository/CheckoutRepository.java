package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository;

import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.SimulatedPurchase.*;

public interface CheckoutRepository {
    Receipt purchase(String uid, Request request);
}
