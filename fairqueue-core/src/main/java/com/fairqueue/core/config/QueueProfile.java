package com.fairqueue.core.config;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.exception.InvalidProfileException;

import java.util.Objects;

/**
 * Validated configuration profile governing engine behavior across domains.
 */
public final class QueueProfile {

    private final String profileId;
    private final String version;
    private final String domainName;
    private final UrgencyPolicy urgencyPolicy;
    private final AgingPolicyConfig agingPolicyConfig;
    private final FairnessPolicyConfig fairnessPolicyConfig;
    private final WeightProfile weightProfile;
    private final ResourceSelectionPolicy resourceSelectionPolicy;
    private final TieBreakingPolicy tieBreakingPolicy;
    private final boolean illustrativeDefault;

    public QueueProfile(
            String profileId,
            String version,
            String domainName,
            ResourceSelectionPolicy resourceSelectionPolicy,
            boolean illustrativeDefault) {
        this(
                profileId,
                version,
                domainName,
                UrgencyPolicy.directNormalized(),
                AgingPolicyConfig.illustrativeDefault(),
                FairnessPolicyConfig.illustrativeDefault(),
                WeightProfile.illustrativeDefault(),
                resourceSelectionPolicy,
                TieBreakingPolicy.ARRIVAL_THEN_ID,
                illustrativeDefault
        );
    }

    public QueueProfile(
            String profileId,
            String version,
            String domainName,
            UrgencyPolicy urgencyPolicy,
            AgingPolicyConfig agingPolicyConfig,
            FairnessPolicyConfig fairnessPolicyConfig,
            WeightProfile weightProfile,
            ResourceSelectionPolicy resourceSelectionPolicy,
            TieBreakingPolicy tieBreakingPolicy,
            boolean illustrativeDefault) {
        if (profileId == null || profileId.isBlank()) {
            throw new InvalidProfileException("profileId must not be null or blank");
        }
        if (version == null || version.isBlank()) {
            throw new InvalidProfileException("version must not be null or blank");
        }
        if (domainName == null || domainName.isBlank()) {
            throw new InvalidProfileException("domainName must not be null or blank");
        }
        this.profileId = profileId.trim();
        this.version = version.trim();
        this.domainName = domainName.trim();
        this.urgencyPolicy = Objects.requireNonNull(urgencyPolicy, "urgencyPolicy must not be null");
        this.agingPolicyConfig = Objects.requireNonNull(agingPolicyConfig, "agingPolicyConfig must not be null");
        this.fairnessPolicyConfig = Objects.requireNonNull(
                fairnessPolicyConfig, "fairnessPolicyConfig must not be null");
        this.weightProfile = Objects.requireNonNull(weightProfile, "weightProfile must not be null");
        this.resourceSelectionPolicy = Objects.requireNonNull(
                resourceSelectionPolicy, "resourceSelectionPolicy must not be null");
        this.tieBreakingPolicy = Objects.requireNonNull(tieBreakingPolicy, "tieBreakingPolicy must not be null");
        this.illustrativeDefault = illustrativeDefault;
    }

    /**
     * Returns an illustrative generic baseline profile strictly for demonstration and default testing.
     */
    public static QueueProfile illustrativeBaseline() {
        return new QueueProfile(
                "baseline-illustrative-v1",
                "1.0.0-illustrative",
                "Generic Queue (Illustrative Baseline)",
                UrgencyPolicy.directNormalized(),
                AgingPolicyConfig.illustrativeDefault(),
                FairnessPolicyConfig.illustrativeDefault(),
                WeightProfile.illustrativeDefault(),
                new FirstAvailableResourcePolicy(),
                TieBreakingPolicy.ARRIVAL_THEN_ID,
                true
        );
    }

    public static Builder builder(String profileId, String version, String domainName) {
        return new Builder(profileId, version, domainName);
    }

    public String getProfileId() {
        return profileId;
    }

    public String getVersion() {
        return version;
    }

    public String getDomainName() {
        return domainName;
    }

    public UrgencyPolicy getUrgencyPolicy() {
        return urgencyPolicy;
    }

    public AgingPolicyConfig getAgingPolicyConfig() {
        return agingPolicyConfig;
    }

    public FairnessPolicyConfig getFairnessPolicyConfig() {
        return fairnessPolicyConfig;
    }

    public WeightProfile getWeightProfile() {
        return weightProfile;
    }

    public ResourceSelectionPolicy getResourceSelectionPolicy() {
        return resourceSelectionPolicy;
    }

    public TieBreakingPolicy getTieBreakingPolicy() {
        return tieBreakingPolicy;
    }

    public boolean isIllustrativeDefault() {
        return illustrativeDefault;
    }

    public static final class Builder {
        private final String profileId;
        private final String version;
        private final String domainName;
        private UrgencyPolicy urgencyPolicy = UrgencyPolicy.directNormalized();
        private AgingPolicyConfig agingPolicyConfig = AgingPolicyConfig.illustrativeDefault();
        private FairnessPolicyConfig fairnessPolicyConfig = FairnessPolicyConfig.illustrativeDefault();
        private WeightProfile weightProfile = WeightProfile.illustrativeDefault();
        private ResourceSelectionPolicy resourceSelectionPolicy = new FirstAvailableResourcePolicy();
        private TieBreakingPolicy tieBreakingPolicy = TieBreakingPolicy.ARRIVAL_THEN_ID;
        private boolean illustrativeDefault = true;

        private Builder(String profileId, String version, String domainName) {
            this.profileId = profileId;
            this.version = version;
            this.domainName = domainName;
        }

        public Builder urgencyPolicy(UrgencyPolicy urgencyPolicy) {
            this.urgencyPolicy = urgencyPolicy;
            return this;
        }

        public Builder agingPolicyConfig(AgingPolicyConfig agingPolicyConfig) {
            this.agingPolicyConfig = agingPolicyConfig;
            return this;
        }

        public Builder fairnessPolicyConfig(FairnessPolicyConfig fairnessPolicyConfig) {
            this.fairnessPolicyConfig = fairnessPolicyConfig;
            return this;
        }

        public Builder weightProfile(WeightProfile weightProfile) {
            this.weightProfile = weightProfile;
            return this;
        }

        public Builder resourceSelectionPolicy(ResourceSelectionPolicy resourceSelectionPolicy) {
            this.resourceSelectionPolicy = resourceSelectionPolicy;
            return this;
        }

        public Builder tieBreakingPolicy(TieBreakingPolicy tieBreakingPolicy) {
            this.tieBreakingPolicy = tieBreakingPolicy;
            return this;
        }

        public Builder illustrativeDefault(boolean illustrativeDefault) {
            this.illustrativeDefault = illustrativeDefault;
            return this;
        }

        public QueueProfile build() {
            return new QueueProfile(
                    profileId,
                    version,
                    domainName,
                    urgencyPolicy,
                    agingPolicyConfig,
                    fairnessPolicyConfig,
                    weightProfile,
                    resourceSelectionPolicy,
                    tieBreakingPolicy,
                    illustrativeDefault
            );
        }
    }
}
