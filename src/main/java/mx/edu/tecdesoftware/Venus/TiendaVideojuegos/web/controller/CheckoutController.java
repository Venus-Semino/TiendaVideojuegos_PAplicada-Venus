package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.web.controller;

import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.SimulatedPurchase.*;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service.CheckoutService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@RestController
@RequestMapping("/purchases/simulated")
public class CheckoutController {
    private final CheckoutService service;
    public CheckoutController(CheckoutService service) { this.service = service; }
    @PostMapping
    public Receipt purchase(Authentication authentication, @RequestBody Request request) {
        return service.purchase(authentication.getName(), request);
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String,String>> invalid(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason() == null ? "No se pudo completar la compra." : error.getReason()));
    }
    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    public ResponseEntity<Map<String,String>> databaseError() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("message", "No se pudo confirmar la compra. Reintenta para comprobar su estado."));
    }
}
