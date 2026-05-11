package com.medivault.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * JacksonConfig
 *
 * Configures a shared ObjectMapper used by:
 *   - Spring MVC (HTTP serialization / deserialization)
 *   - ReportAnalysisService (parsing Claude's JSON response)
 *
 * Key settings:
 *   - JavaTimeModule: enables LocalDate / LocalDateTime serialization
 *   - FAIL_ON_UNKNOWN_PROPERTIES = false: tolerates extra fields in AI JSON
 *   - WRITE_DATES_AS_TIMESTAMPS = false: ISO-8601 date strings in responses
 */
@Configuration
public class JacksonConfig {

    @Bean
    @Primary
    public ObjectMapper objectMapper() {
        ObjectMapper mapper = new ObjectMapper();

        // Java 8+ date/time support
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        // Don't crash if Claude adds extra fields we didn't model
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

        return mapper;
    }
}
