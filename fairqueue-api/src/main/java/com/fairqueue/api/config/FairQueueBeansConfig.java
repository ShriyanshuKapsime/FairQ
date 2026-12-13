package com.fairqueue.api.config;

import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Arrays;

/**
 * Spring configuration wiring {@link FairQueueApplicationService}, local JSON persistence,
 * and restricted CORS policy for the frontend dev/preview server.
 */
@Configuration
public class FairQueueBeansConfig {

    @Bean(destroyMethod = "shutdown")
    public FairQueueApplicationService fairQueueApplicationService(
            @Value("${fairqueue.data-root:}") String dataRootOverride) {
        FairQueueDataStore dataStore = (dataRootOverride == null || dataRootOverride.isBlank())
                ? new FairQueueDataStore()
                : new FairQueueDataStore(Path.of(dataRootOverride));

        DefaultQueueEngine engine = new DefaultQueueEngine(
                QueueProfile.builder(
                                "baseline-illustrative-v1",
                                "1.0.0-illustrative",
                                "Generic Queue (Illustrative Baseline)")
                        .resourceSelectionPolicy(new CapabilitySpecificityFirstPolicy())
                        .build(),
                new FairQueuePolicy(),
                Clock.systemUTC());

        return new FairQueueApplicationService(engine, dataStore, Runnable::run);
    }

    @Bean
    public WebMvcConfigurer fairQueueCorsConfigurer(
            @Value("${fairqueue.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}") String originsRaw) {
        String[] origins = Arrays.stream(originsRaw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);

        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {
                registry.addMapping("/api/**")
                        .allowedOrigins(origins)
                        .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                        .allowedHeaders("*")
                        .exposedHeaders("Content-Disposition")
                        .maxAge(3600);
            }
        };
    }
}
