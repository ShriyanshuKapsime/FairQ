package com.fairqueue.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Spring Boot REST API entry point exposing FairQueue's Java scheduling, AHP,
 * simulation, experiment, parameter-sweep, persistence, and concept services.
 */
@SpringBootApplication
public class FairQueueApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(FairQueueApiApplication.class, args);
    }
}
