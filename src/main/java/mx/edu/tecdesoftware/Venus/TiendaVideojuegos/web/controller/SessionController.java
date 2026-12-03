package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.web.controller;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SessionController {
    public record CatalogSession(String uid, boolean canManageCatalog, String role) {}

    @GetMapping("/auth/me")
    public CatalogSession me(Authentication authentication) {
        boolean canManage = authentication.getAuthorities().stream().anyMatch(authority ->
                authority.getAuthority().equals("ROLE_CATALOG_ADMIN"));
        return new CatalogSession(authentication.getName(), canManage, canManage ? "ADMIN" : "CLIENTE");
    }
}
