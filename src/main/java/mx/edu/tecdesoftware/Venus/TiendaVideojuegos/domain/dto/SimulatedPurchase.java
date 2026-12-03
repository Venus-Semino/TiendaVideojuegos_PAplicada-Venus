package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class SimulatedPurchase {
    private SimulatedPurchase() {}
    public record Item(Integer gameId, Integer quantity, BigDecimal expectedPrice) {}
    public record Request(UUID requestId, List<Item> items) {}
    public record Receipt(int purchaseId, BigDecimal subtotal, BigDecimal total, int units, String currency, boolean simulated) {}
}
