package com.fairqueue.core;

import com.fairqueue.core.algorithm.AgingCalculator;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.config.UrgencyPolicy;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.exception.InvalidProfileException;
import com.fairqueue.core.exception.InvalidRequestException;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.RequestStatus;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UrgencyAndAgingTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void normalizesUrgencyAndValidatesMappings() {
        assertEquals(0.0, UrgencyPolicy.normalizeRawValue(1.0, 1.0, 5.0), 1e-9);
        assertEquals(0.5, UrgencyPolicy.normalizeRawValue(3.0, 1.0, 5.0), 1e-9);
        assertEquals(1.0, UrgencyPolicy.normalizeRawValue(5.0, 1.0, 5.0), 1e-9);

        assertThrows(InvalidRequestException.class, () -> UrgencyPolicy.normalizeRawValue(6.0, 1.0, 5.0));
        assertThrows(InvalidRequestException.class, () -> UrgencyPolicy.normalizeRawValue(Double.NaN, 0.0, 1.0));
        assertThrows(InvalidProfileException.class, () -> UrgencyPolicy.normalizeRawValue(2.0, 5.0, 5.0));

        UrgencyPolicy strictPolicy = new UrgencyPolicy(
                Map.of("CRITICAL", 0.95, "ROUTINE", 0.20),
                UrgencyPolicy.ResolutionMode.STRICT_MAPPED_ONLY);

        QueueRequest critical = QueueRequest.create("REQ-1", "critical", Set.of("GEN"), 0.1);
        assertEquals(0.95, strictPolicy.resolveUrgency(critical), 1e-9);
        assertEquals(0.20, strictPolicy.normalizeCategory("Routine"), 1e-9);

        QueueRequest unknown = QueueRequest.create("REQ-2", "UNLISTED", Set.of("GEN"), 0.5);
        assertThrows(InvalidRequestException.class, () -> strictPolicy.resolveUrgency(unknown));

        assertThrows(InvalidProfileException.class, () -> new UrgencyPolicy(
                Map.of("BAD", 1.5),
                UrgencyPolicy.ResolutionMode.MAPPED_WITH_DIRECT_FALLBACK));
        assertThrows(InvalidProfileException.class, () -> new UrgencyPolicy(
                Map.of(),
                UrgencyPolicy.ResolutionMode.STRICT_MAPPED_ONLY));
    }

    @Test
    void calculatesAgingDeterministicallyAndSaturatesAtOne() {
        AgingCalculator calculator = new AgingCalculator();
        AgingPolicyConfig config = new AgingPolicyConfig(Duration.ofSeconds(100), true);

        QueueRequest waiting = QueueRequest.snapshot(
                "REQ-1", "General", "General", Set.of("GEN"), 0.3,
                RequestStatus.WAITING, T0, null, null, null, null, 0);

        assertEquals(0.0, calculator.calculateAging(waiting, T0, config), 1e-9);
        assertEquals(0.25, calculator.calculateAging(waiting, T0.plusSeconds(25), config), 1e-9);
        assertEquals(0.75, calculator.calculateAging(waiting, T0.plusSeconds(75), config), 1e-9);
        assertEquals(1.0, calculator.calculateAging(waiting, T0.plusSeconds(100), config), 1e-9);
        assertEquals(1.0, calculator.calculateAging(waiting, T0.plusSeconds(500), config), 1e-9);

        assertThrows(InvalidProfileException.class, () -> new AgingPolicyConfig(Duration.ZERO, true));
        assertThrows(InvalidProfileException.class, () -> new AgingPolicyConfig(Duration.ofSeconds(-5), true));
    }

    @Test
    void engineRegisterPersistsUrgencyPolicyResolvedScoreOnQueueRequest() {
        UrgencyPolicy policy = new UrgencyPolicy(
                Map.of("CRITICAL", 0.95, "ROUTINE", 0.20),
                UrgencyPolicy.ResolutionMode.STRICT_MAPPED_ONLY);
        QueueProfile profile = QueueProfile.builder("urg-resolve", "1.0", "Urgency Test")
                .urgencyPolicy(policy)
                .build();
        QueueEngine engine = new DefaultQueueEngine(profile, new FcfsPolicy(), Clock.fixed(T0, ZoneOffset.UTC));

        QueueRequest registered = engine.register(QueueRequest.create("REQ-1", "CRITICAL", Set.of("GEN"), 0.10));
        assertEquals(0.95, registered.getNormalizedUrgency(), 1e-9);
    }
}
