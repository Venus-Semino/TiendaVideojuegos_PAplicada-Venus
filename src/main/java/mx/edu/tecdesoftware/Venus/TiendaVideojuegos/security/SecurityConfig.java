package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    @Autowired private JwtFilter jwtFilter;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors.authenticationEntryPoint(
                        (request, response, exception) -> response.sendError(401)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/auth/login").permitAll()
                        .requestMatchers("/swagger-ui/**", "/v3/**", "/swagger-ui.html").permitAll()
                        .requestMatchers(HttpMethod.GET, "/videogames", "/videogames/**", "/consoles", "/consoles/**", "/auth/me").authenticated()
                        .requestMatchers("/assistant/**", "/purchases/simulated", "/purchases/simulated/**").access((authentication, context) -> {
                            var roles=authentication.get().getAuthorities().stream().map(a -> a.getAuthority()).toList();
                            return new org.springframework.security.authorization.AuthorizationDecision((roles.contains("ROLE_FIREBASE_USER") || roles.contains("ROLE_TWITCH_USER")) && !roles.contains("ROLE_CATALOG_ADMIN"));
                        })
                        .requestMatchers(HttpMethod.POST, "/videogames", "/videogames/**").hasRole("CATALOG_ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/videogames/**").hasRole("CATALOG_ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/videogames/**").hasRole("CATALOG_ADMIN")
                        // Preserve existing client access. Firebase catalog users do
                        // not acquire permission to modify store data or clients.
                        .anyRequest().hasRole("USER"))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public FilterRegistrationBean<JwtFilter> jwtServletRegistration(JwtFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        var config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:3000", "http://127.0.0.1:3000"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
