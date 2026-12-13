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
 * Healthcare / Hospital domain adapter translating authorized clinical priority tiers
 * and department capabilities into FairQueue requests and resources.
 */
public final class HospitalDomainAdapter extends AbstractDomainAdapter {

    public static final String DOMAIN_ID = "healthcare";

    private static final Map<String, Double> TIER_SCORES = Map.of(
            "Emergency patient", 0.98,
            "Critical patient", 0.85,
            "Regular consultation", 0.45,
            "Follow-up appointment", 0.25
    );

    public HospitalDomainAdapter() {
        super(
                DOMAIN_ID,
                "Healthcare / Hospital",
                new UrgencyPolicy(TIER_SCORES, UrgencyPolicy.ResolutionMode.MAPPED_WITH_DIRECT_FALLBACK),
                "Authorized clinical priority classification (illustrative default)"
        );
    }

    public static DomainProfile createProfile() {
        HospitalDomainAdapter adapter = new HospitalDomainAdapter();
        UrgencyPolicy urgencyPolicy = new UrgencyPolicy(
                TIER_SCORES, UrgencyPolicy.ResolutionMode.MAPPED_WITH_DIRECT_FALLBACK);

        QueueProfile queueProfile = QueueProfile.builder(
                        "domain-healthcare-v1",
                        "1.0.0-illustrative",
                        "Healthcare / Hospital")
                .urgencyPolicy(urgencyPolicy)
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofMinutes(8), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(6, 1, true))
                .weightProfile(WeightPresetCatalog.urgencyFocused())
                .resourceSelectionPolicy(new CapabilitySpecificityFirstPolicy())
                .tieBreakingPolicy(TieBreakingPolicy.URGENCY_THEN_ARRIVAL_THEN_ID)
                .illustrativeDefault(true)
                .build();

        List<DomainResourceSpec> resources = List.of(
                new DomainResourceSpec("MED-ER-01", "Emergency Department Bay",
                        Set.of("EMERGENCY_DEPT", "GENERAL_PHYSICIAN"),
                        "Handles emergency interventions and general physician intake"),
                new DomainResourceSpec("MED-GP-01", "General Physician Room",
                        Set.of("GENERAL_PHYSICIAN"),
                        "Standard outpatient consultation desk"),
                new DomainResourceSpec("MED-CARD-01", "Cardiology Specialist Suite",
                        Set.of("CARDIOLOGIST", "GENERAL_PHYSICIAN"),
                        "Specialist cardiology care and general backup"),
                new DomainResourceSpec("MED-LAB-01", "Diagnostic Laboratory",
                        Set.of("DIAGNOSTIC_LAB"),
                        "Imaging and clinical diagnostic testing unit")
        );

        List<DomainRequestSpec> samples = List.of(
                new DomainRequestSpec("PAT-001", "Follow-up Review (Illustrative)",
                        "Follow-up appointment", "Follow-up appointment",
                        Set.of("GENERAL_PHYSICIAN"), 0, 180),
                new DomainRequestSpec("PAT-002", "Acute Trauma Intake (Illustrative)",
                        "Emergency patient", "Emergency patient",
                        Set.of("EMERGENCY_DEPT"), 15, 240),
                new DomainRequestSpec("PAT-003", "Cardiac Critical Consult (Illustrative)",
                        "Critical patient", "Critical patient",
                        Set.of("CARDIOLOGIST"), 30, 300),
                new DomainRequestSpec("PAT-004", "Outpatient Checkup (Illustrative)",
                        "Regular consultation", "Regular consultation",
                        Set.of("GENERAL_PHYSICIAN"), 45, 180),
                new DomainRequestSpec("PAT-005", "Blood Panel & Scan (Illustrative)",
                        "Regular consultation", "Regular consultation",
                        Set.of("DIAGNOSTIC_LAB"), 60, 150),
                new DomainRequestSpec("PAT-006", "Post-Op Check (Illustrative)",
                        "Follow-up appointment", "Follow-up appointment",
                        Set.of("GENERAL_PHYSICIAN"), 75, 160)
        );

        return new DomainProfile(
                DOMAIN_ID,
                "Healthcare / Hospital",
                "Coordinates emergency bays, general physicians, cardiology specialists, and diagnostic labs using authorized priority classifications.",
                "Illustrative scheduling demonstration only. FairQueue does not perform medical diagnosis or clinical triage; urgency inputs represent authorized external clinical classifications.",
                List.of("Emergency patient", "Critical patient", "Regular consultation", "Follow-up appointment"),
                TIER_SCORES,
                resources,
                samples,
                queueProfile,
                new FairQueuePolicy(),
                adapter
        );
    }
}
