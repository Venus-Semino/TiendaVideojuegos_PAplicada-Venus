package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service.ClientService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.ArrayList;
import org.springframework.beans.factory.annotation.Value;

@Component
public class JwtFilter extends OncePerRequestFilter {
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ClientService clientService;
    @Autowired private FirebaseTokenVerifier firebaseTokenVerifier;
    @Autowired private SupabaseTokenVerifier supabaseTokenVerifier;
    @Value("${firebase.catalog-admin-uid:${CATALOG_ADMIN_UID:}}")
    private String catalogAdminUid = "";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ") &&
                SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring(7).trim();
            UsernamePasswordAuthenticationToken authentication = authenticateLegacy(token);
            if (authentication == null) {
                try {
                    var identity = firebaseTokenVerifier.verifyIdentity(token);
                    var authorities = new ArrayList<SimpleGrantedAuthority>();
                    authorities.add(new SimpleGrantedAuthority("ROLE_FIREBASE_USER"));
                    // Only the configured Firebase identity manages the catalog.
                    // A client claim or an unrelated legacy role never grants this permission.
                    if (!catalogAdminUid.isBlank() && catalogAdminUid.trim().equals(identity.uid())) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_CATALOG_ADMIN"));
                    }
                    authentication = new UsernamePasswordAuthenticationToken(identity.uid(), null, authorities);
                } catch (RuntimeException invalidToken) {
                    // Fail closed. Never log credentials, JWTs or decoded claims.
                }
            }
            if (authentication == null) {
                try {
                    String uid = supabaseTokenVerifier.verify(token);
                    authentication = new UsernamePasswordAuthenticationToken(uid, null,
                            List.of(new SimpleGrantedAuthority("ROLE_TWITCH_USER"),
                                    new SimpleGrantedAuthority("ROLE_CLIENTE")));
                } catch (RuntimeException invalidToken) {
                    // Fail closed, including unavailable Supabase Auth.
                }
            }
            if (authentication != null) {
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }
        filterChain.doFilter(request, response);
    }

    private UsernamePasswordAuthenticationToken authenticateLegacy(String token) {
        final String email;
        try {
            email = jwtUtil.extractEmail(token);
            if (email == null || !jwtUtil.validateToken(token, email)) return null;
        } catch (RuntimeException invalidToken) {
            return null;
        }
        return clientService.getByEmail(email).map(client -> {
            var user = new CustomUserDetails(client);
            return new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        }).orElse(null);
    }
}
