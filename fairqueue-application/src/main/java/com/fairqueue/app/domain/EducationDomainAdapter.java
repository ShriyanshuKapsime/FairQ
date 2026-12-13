package com.fairqueue.app.domain;

import com.fairqueue.core.ahp.WeightPresetCatalog;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.config.LeastUtilizedCompatiblePolicy;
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
 * Educational Institutions domain adapter mapping campus lab, faculty, and administrative
 * requests into FairQueue entities.
 */
public final class EducationDomainAdapter extends AbstractDomainAdapter {

    public static final String DOMAIN_ID = "education";

    private static final Map<String, Double> TIER_SCORES = Map.of(
            "Laboratory equipment allocation", 0.80,
            "Project laboratory access", 0.65,
            "Faculty appointments", 0.55,
            "Student administrative requests", 0.30
    );

    public EducationDomainAdapter() {
        super(
                DOMAIN_ID,
                "Educational Institutions",
                new UrgencyPolicy(TIER_SCORES, UrgencyPolicy.ResolutionMode.MAPPED_WITH_DIRECT_FALLBACK),
                "Academic deadline & lab-access priority policy (illustrative default)"
        );
    }

    public static DomainProfile createProfile() {
        EducationDomainAdapter adapter = new EducationDomainAdapter();
        UrgencyPolicy urgencyPolicy = new UrgencyPolicy(
                TIER_SCORES, UrgencyPolicy.ResolutionMode.MAPPED_WITH_DIRECT_FALLBACK);

        QueueProfile queueProfile = QueueProfile.builder(
                        "domain-education-v1",
                        "1.0.0-illustrative",
                        "Educational Institutions")
                .urgencyPolicy(urgencyPolicy)
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofMinutes(12), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(6, 1, true))
                .weightProfile(WeightPresetCatalog.fairnessFocused())
                .resourceSelectionPolicy(new LeastUtilizedCompatiblePolicy())
                .tieBreakingPolicy(TieBreakingPolicy.ARRIVAL_THEN_ID)
                .illustrativeDefault(true)
                .build();

        List<DomainResourceSpec> resources = List.of(
                new DomainResourceSpec("EDU-CSLAB-01", "Computer Laboratory A",
                        Set.of("COMPUTER_LAB", "EQUIPMENT_WORKSTATION"),
                        "Computing stations and general lab equipment access"),
                new DomainResourceSpec("EDU-ECLAB-01", "Electronics Laboratory",
                        Set.of("ELECTRONICS_LAB", "EQUIPMENT_WORKSTATION"),
                        "Benchtop electronics instrumentation and oscilloscopes"),
                new DomainResourceSpec("EDU-FAC-01", "Faculty Advisor Office",
                        Set.of("FACULTY_ADVISOR"),
                        "Academic advising, thesis sign-off, and administrative approvals"),
                new DomainResourceSpec("EDU-WKSTN-01", "Equipment Workstation",
                        Set.of("EQUIPMENT_WORKSTATION"),
                        "Shared hardware fabrication and checkout station")
        );

        List<DomainRequestSpec> samples = List.of(
                new DomainRequestSpec("EDU-001", "Transcript Stamp (Illustrative)",
                        "Student administrative requests", "Student administrative requests",
                        Set.of("FACULTY_ADVISOR"), 0, 120),
                new DomainRequestSpec("EDU-002", "Oscilloscope Bench Request (Illustrative)",
                        "Laboratory equipment allocation", "Laboratory equipment allocation",
                        Set.of("ELECTRONICS_LAB"), 15, 240),
                new DomainRequestSpec("EDU-003", "GPU Cluster Slot (Illustrative)",
                        "Project laboratory access", "Project laboratory access",
                        Set.of("COMPUTER_LAB"), 30, 300),
                new DomainRequestSpec("EDU-004", "Capstone Mentor Meeting (Illustrative)",
                        "Faculty appointments", "Faculty appointments",
                        Set.of("FACULTY_ADVISOR"), 45, 180),
                new DomainRequestSpec("EDU-005", "3D Printer Calibration (Illustrative)",
                        "Laboratory equipment allocation", "Laboratory equipment allocation",
                        Set.of("EQUIPMENT_WORKSTATION"), 60, 180),
                new DomainRequestSpec("EDU-006", "Bonafide Letter Request (Illustrative)",
                        "Student administrative requests", "Student administrative requests",
                        Set.of("FACULTY_ADVISOR"), 75, 120)
        );

        return new DomainProfile(
                DOMAIN_ID,
                "Educational Institutions",
                "Manages computer labs, electronics labs, equipment workstations, and faculty advising slots while preventing student request starvation.",
                "Illustrative campus configuration; urgency weights and aging thresholds are configurable demonstration defaults.",
                List.of("Laboratory equipment allocation", "Project laboratory access",
                        "Faculty appointments", "Student administrative requests"),
                TIER_SCORES,
                resources,
                samples,
                queueProfile,
                new FairQueuePolicy(),
                adapter
        );
    }
}
