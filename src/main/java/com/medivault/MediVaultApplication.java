package com.medivault;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * MediVault AI — Spring Boot Entry Point
 *
 * Bootstraps:
 *   - Spring Data JPA (MySQL via Hibernate)
 *   - Spring AI (Anthropic / Claude 3.5 Sonnet)
 *   - Spring MVC REST API
 */
@SpringBootApplication
public class MediVaultApplication {

    public static void main(String[] args) {
        SpringApplication.run(MediVaultApplication.class, args);
    }
}
