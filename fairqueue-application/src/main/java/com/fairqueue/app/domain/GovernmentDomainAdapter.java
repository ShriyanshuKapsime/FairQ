package com.fairqueue.app.domain;

import com.fairqueue.core.ahp.WeightPresetCatalog;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.config.TieBreakingPolicy;
import com.fairqueue.core.config.UrgencyPolicy;
import com.fairqueue.core.integration.AbstractDomainAdapter;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRequestSpec;
import com.fairqueue.core.integration.DomainResourceSpec;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Government Services domain adapter translating citizen service requests and counter
 * capabilities into FairQueue entities.
 */
public final class GovernmentDomainAdapter extends AbstractDomainAdapter {

    public static final String DOMAIN_ID = "government";

    private static final Map<String, Double> TIER_SCORES = Map.of(
            "Public grievance requests", 0.85,
            "Citizen documentation", 0.60,
            "Certificate applications", 0.50,
            "General administrative assistance", 0.25
    );

    public GovernmentDomainAdapter() {
        super(
                DOMAIN_ID,
                "Government Services",
                new UrgencyPolicy(TIER_SCORES, UrgencyPolicy.ResolutionMode.MAPPED_WITH_DIRECT_FALLBACK),
                "Citizen service & grievance priority policy (illustrative default)"
        );
    }

    public static DomainProfile createProfile() {
        GovernmentDomainAdapter adapter = new GovernmentDomainAdapter();
        UrgencyPolicy urgencyPolicy = new UrgencyPolicy(
                TIER_SCORES, UrgencyPolicy.ResolutionMode.MAPPED_WITH_DIRECT_FALLBACK);

        QueueProfile queueProfile = QueueProfile.builder(
                        "domain-government-v1",
                        "1.0.0-illustrative",
                        "Government Services")
                .urgencyPolicy(urgencyPolicy)
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofMinutes(10), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(6, 1, true))
                .weightProfile(WeightPresetCatalog.waitingTimeFocused())
                .resourceSelectionPolicy(new CapabilitySpecificityFirstPolicy())
                .tieBreakingPolicy(TieBreakingPolicy.DEBT_THEN_ARRIVAL_THEN_ID)
                .illustrativeDefault(true)
                .build();

        List<DomainResourceSpec> resources = List.of(
                new DomainResourceSpec("GOV-DOC-01", "Documentation Counter",
                        Set.of("DOCUMENTATION_COUNTER", "GENERAL_COUNTER"),
                        "Citizen ID/passport documentation and general assistance backup"),
                new DomainResourceSpec("GOV-VER-01", "Verification Officer Desk",
                        Set.of("VERIFICATION_OFFICER"),
                        "Official attestation, background and certificate verification"),
                new DomainResourceSpec("GOV-GRV-01", "Public Grievance Desk",
                        Set.of("GRIEVANCE_DESK"),
                        "Escalated public complaints and statutory redressal"),
                new DomainResourceSpec("GOV-GEN-01", "General Service Counter",
                        Set.of("GENERAL_COUNTER"),
                        "Citizen information and standard administrative forms")
        );

        List<DomainRequestSpec> samples = List.of(
                new DomainRequestSpec("GOV-001", "Form Guidance Enquiry (Illustrative)",
                        "General administrative assistance", "General administrative assistance",
                        Set.of("GENERAL_COUNTER"), 0, 120),
                new DomainRequestSpec("GOV-002", "Urgent Pension Grievance (Illustrative)",
                        "Public grievance requests", "Public grievance requests",
                        Set.of("GRIEVANCE_DESK"), 10, 240),
                new DomainRequestSpec("GOV-003", "Birth Certificate Attestation (Illustrative)",
                        "Certificate applications", "Certificate applications",
                        Set.of("VERIFICATION_OFFICER"), 25, 180),
                new DomainRequestSpec("GOV-004", "Address Record Update (Illustrative)",
                        "Citizen documentation", "Citizen documentation",
                        Set.of("DOCUMENTATION_COUNTER"), 40, 150),
                new DomainRequestSpec("GOV-005", "Residency Verification (Illustrative)",
                        "Certificate applications", "Certificate applications",
                        Set.of("VERIFICATION_OFFICER"), 55, 180),
                new DomainRequestSpec("GOV-006", "Tax Receipt Copy (Illustrative)",
                        "General administrative assistance", "General administrative assistance",
                        Set.of("GENERAL_COUNTER"), 70, 90)
        );

        return new DomainProfile(
                DOMAIN_ID,
                "Government Services",
                "Allocates citizen documentation counters, verification officers, grievance desks, and general windows with explicit anti-starvation debt tracking.",
                "Illustrative public-service configuration; urgency tiers and waiting thresholds are configurable defaults.",
                List.of("Public grievance requests", "Citizen documentation",
                        "Certificate applications", "General administrative assistance"),
                TIER_SCORES,
                resources,
                samples,
                queueProfile,
                new FairQueuePolicy(),
                adapter
        );
    }
}
