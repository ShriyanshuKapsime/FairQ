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
 * Banking domain adapter mapping customer service tiers and counter capabilities
 * into FairQueue requests and resources.
 */
public final class BankingDomainAdapter extends AbstractDomainAdapter {

    public static final String DOMAIN_ID = "banking";

    private static final Map<String, Double> TIER_SCORES = Map.of(
            "Senior citizen assistance", 0.85,
            "Priority customer service", 0.75,
            "Account-related service", 0.50,
            "General banking enquiry", 0.25
    );

    public BankingDomainAdapter() {
        super(
                DOMAIN_ID,
                "Banking",
                new UrgencyPolicy(TIER_SCORES, UrgencyPolicy.ResolutionMode.MAPPED_WITH_DIRECT_FALLBACK),
                "Branch service-tier policy (illustrative default)"
        );
    }

    public static DomainProfile createProfile() {
        BankingDomainAdapter adapter = new BankingDomainAdapter();
        UrgencyPolicy urgencyPolicy = new UrgencyPolicy(
                TIER_SCORES, UrgencyPolicy.ResolutionMode.MAPPED_WITH_DIRECT_FALLBACK);

        QueueProfile queueProfile = QueueProfile.builder(
                        "domain-banking-v1",
                        "1.0.0-illustrative",
                        "Banking")
                .urgencyPolicy(urgencyPolicy)
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofMinutes(10), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(8, 1, true))
                .weightProfile(WeightPresetCatalog.balanced())
                .resourceSelectionPolicy(new CapabilitySpecificityFirstPolicy())
                .tieBreakingPolicy(TieBreakingPolicy.ARRIVAL_THEN_ID)
                .illustrativeDefault(true)
                .build();

        List<DomainResourceSpec> resources = List.of(
                new DomainResourceSpec("BNK-GEN-01", "General Service Counter",
                        Set.of("GENERAL_COUNTER"),
                        "Routine enquiries and basic teller transactions"),
                new DomainResourceSpec("BNK-ACC-01", "Account Specialist Desk",
                        Set.of("ACCOUNT_SPECIALIST", "GENERAL_COUNTER"),
                        "Account modifications, KYC updates, and general backup"),
                new DomainResourceSpec("BNK-LOAN-01", "Loan Specialist Desk",
                        Set.of("LOAN_SPECIALIST"),
                        "Mortgage, personal, and business loan consultations"),
                new DomainResourceSpec("BNK-ASSIST-01", "Customer Assistance Desk",
                        Set.of("CUSTOMER_ASSISTANCE", "GENERAL_COUNTER"),
                        "Dedicated senior citizen and priority customer assistance")
        );

        List<DomainRequestSpec> samples = List.of(
                new DomainRequestSpec("BNK-001", "Passbook Enquiry (Illustrative)",
                        "General banking enquiry", "General banking enquiry",
                        Set.of("GENERAL_COUNTER"), 0, 120),
                new DomainRequestSpec("BNK-002", "Senior Pension Support (Illustrative)",
                        "Senior citizen assistance", "Senior citizen assistance",
                        Set.of("CUSTOMER_ASSISTANCE"), 10, 210),
                new DomainRequestSpec("BNK-003", "Account KYC Update (Illustrative)",
                        "Account-related service", "Account-related service",
                        Set.of("ACCOUNT_SPECIALIST"), 20, 180),
                new DomainRequestSpec("BNK-004", "Home Loan Review (Illustrative)",
                        "Priority customer service", "Priority customer service",
                        Set.of("LOAN_SPECIALIST"), 30, 300),
                new DomainRequestSpec("BNK-005", "Card Replacement (Illustrative)",
                        "Priority customer service", "Priority customer service",
                        Set.of("GENERAL_COUNTER"), 40, 150),
                new DomainRequestSpec("BNK-006", "Balance Statement (Illustrative)",
                        "General banking enquiry", "General banking enquiry",
                        Set.of("GENERAL_COUNTER"), 50, 90)
        );

        return new DomainProfile(
                DOMAIN_ID,
                "Banking",
                "Schedules branch counters, account specialists, loan officers, and senior-citizen assistance desks fairly without starving routine enquiries.",
                "Illustrative branch configuration for demonstration; urgency tiers and saturation parameters are configurable defaults.",
                List.of("Senior citizen assistance", "Priority customer service",
                        "Account-related service", "General banking enquiry"),
                TIER_SCORES,
                resources,
                samples,
                queueProfile,
                new FairQueuePolicy(),
                adapter
        );
    }
}
