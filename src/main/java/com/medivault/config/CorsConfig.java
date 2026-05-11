package com.medivault.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.List;

/**
 * CorsConfig — Allows Angular (localhost:4200) to communicate with
 * the Spring Boot API (localhost:8080) during development.
 *
 * IMPORTANT: Restrict `allowedOrigins` to your actual domain in production.
 */
@Configuration
public class CorsConfig {

    @Bean
    public CorsFilter corsFilter() {
        CorsConfiguration config = new CorsConfiguration();

        // ── Allowed Origins ──────────────────────────────────────
        // Add your production Angular URL here for deployment
        config.setAllowedOrigins(List.of(
                "http://localhost:4200",    // Angular dev server
                "http://localhost:3000"     // Optional: if using a different port
        ));

        // ── Allowed HTTP Methods ─────────────────────────────────
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));

        // ── Allowed Headers ──────────────────────────────────────
        config.setAllowedHeaders(List.of("*"));

        // ── Allow cookies / auth headers ─────────────────────────
        config.setAllowCredentials(true);

        // ── Cache preflight for 1 hour ───────────────────────────
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return new CorsFilter(source);
    }
}
