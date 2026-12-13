package com.fairqueue.api.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes backend service liveness metadata under {@code /api/v1/health}.
 */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

    public record HealthStatusResponse(
            String applicationName,
            String status,
            String apiVersion) {
    }

    private final String applicationName;

    public HealthController(@Value("${spring.application.name:fairqueue-api}") String applicationName) {
        this.applicationName = applicationName;
    }

    @GetMapping("/health")
    public HealthStatusResponse health() {
        return new HealthStatusResponse(applicationName, "UP", "v1");
    }
}
