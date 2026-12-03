package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto;

import java.math.BigDecimal;
import java.util.List;

public final class Assistant {
    private Assistant() {}
    public record Turn(String role, String text) {}
    public record Request(String message, List<Turn> history) {}
    public record Product(int id, String name, BigDecimal price, String category, String platform, int stock, String imageUrl, int consoleId) {}
    public record Plan(String intent, List<Integer> productIds, BigDecimal maxPrice, String platform, String category, String name, boolean onlyAvailable) {}
    public record Reply(String message, List<Product> products, String source) {}
    public static class Failure extends RuntimeException {
        public final int status;
        public final String code;
        public Failure(int status, String code, String message) { super(message); this.status=status; this.code=code; }
    }
}
