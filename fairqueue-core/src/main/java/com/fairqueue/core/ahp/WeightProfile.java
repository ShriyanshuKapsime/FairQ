package com.fairqueue.core.ahp;

import com.fairqueue.core.exception.InvalidProfileException;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable, versioned weight profile storing normalized AFAS criterion weights
 * ({@code wU + wA + wF = 1}) along with optional AHP matrix and consistency metadata.
 */
public final class WeightProfile {

    private static final double WEIGHT_SUM_TOLERANCE = 1e-6;

    private final String profileId;
    private final String version;
    private final String label;
    private final double urgencyWeight;
    private final double agingWeight;
    private final double fairnessDebtWeight;
    private final PairwiseComparisonMatrix sourceMatrix;
    private final AhpWeightCalculator.CalculationMethod calculationMethod;
    private final ConsistencyAnalyzer.ConsistencyReport consistencyReport;
    private final Instant createdAt;
    private final boolean illustrativeDefault;

    private WeightProfile(
            String profileId,
            String version,
            String label,
            double urgencyWeight,
            double agingWeight,
            double fairnessDebtWeight,
            PairwiseComparisonMatrix sourceMatrix,
            AhpWeightCalculator.CalculationMethod calculationMethod,
            ConsistencyAnalyzer.ConsistencyReport consistencyReport,
            Instant createdAt,
            boolean illustrativeDefault) {
        if (profileId == null || profileId.isBlank()) {
            throw new InvalidProfileException("WeightProfile profileId must not be null or blank");
        }
        if (version == null || version.isBlank()) {
            throw new InvalidProfileException("WeightProfile version must not be null or blank");
        }
        if (label == null || label.isBlank()) {
            throw new InvalidProfileException("WeightProfile label must not be null or blank");
        }
        validateWeight(urgencyWeight, "urgencyWeight");
        validateWeight(agingWeight, "agingWeight");
        validateWeight(fairnessDebtWeight, "fairnessDebtWeight");
        double sum = urgencyWeight + agingWeight + fairnessDebtWeight;
        if (Math.abs(sum - 1.0) > WEIGHT_SUM_TOLERANCE) {
            throw new InvalidProfileException(
                    "AFAS weights must sum to 1.0, got: " + sum
                            + " (wU=" + urgencyWeight + ", wA=" + agingWeight + ", wF=" + fairnessDebtWeight + ")");
        }

        this.profileId = profileId.trim();
        this.version = version.trim();
        this.label = label.trim();
        this.urgencyWeight = urgencyWeight;
        this.agingWeight = agingWeight;
        this.fairnessDebtWeight = fairnessDebtWeight;
        this.sourceMatrix = sourceMatrix;
        this.calculationMethod = calculationMethod;
        this.consistencyReport = consistencyReport;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.illustrativeDefault = illustrativeDefault;
    }

    public static WeightProfile fromAhp(
            String profileId,
            String version,
            String label,
            double urgencyWeight,
            double agingWeight,
            double fairnessDebtWeight,
            PairwiseComparisonMatrix sourceMatrix,
            AhpWeightCalculator.CalculationMethod method,
            ConsistencyAnalyzer.ConsistencyReport report,
            Instant createdAt,
            boolean illustrativeDefault) {
        Objects.requireNonNull(sourceMatrix, "sourceMatrix must not be null");
        Objects.requireNonNull(method, "method must not be null");
        Objects.requireNonNull(report, "report must not be null");
        return new WeightProfile(
                profileId,
                version,
                label,
                urgencyWeight,
                agingWeight,
                fairnessDebtWeight,
                sourceMatrix,
                method,
                report,
                createdAt,
                illustrativeDefault
        );
    }

    /**
     * Creates a validated weight profile directly from normalized weights without an AHP matrix.
     */
    public static WeightProfile of(
            String profileId,
            String version,
            String label,
            double urgencyWeight,
            double agingWeight,
            double fairnessDebtWeight,
            Instant createdAt,
            boolean illustrativeDefault) {
        return new WeightProfile(
                profileId,
                version,
                label,
                urgencyWeight,
                agingWeight,
                fairnessDebtWeight,
                null,
                null,
                null,
                createdAt,
                illustrativeDefault
        );
    }

    /**
     * Provisional illustrative AHP-derived profile (Urgency=3 vs Aging, Urgency=5 vs Debt, Aging=2 vs Debt)
     * strictly for baseline demonstration until calibrated experimentally.
     */
    public static WeightProfile illustrativeDefault() {
        PairwiseComparisonMatrix matrix = PairwiseComparisonMatrix.forThreeCriteria(3.0, 5.0, 2.0);
        return new AhpWeightCalculator().buildThreeCriterionProfile(
                "ahp-illustrative-default",
                "1.0.0-illustrative",
                "Illustrative AHP Default (Provisional)",
                matrix,
                AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR,
                Instant.EPOCH,
                true
        );
    }

    private static void validateWeight(double weight, String name) {
        if (Double.isNaN(weight) || Double.isInfinite(weight) || weight < 0.0 || weight > 1.0) {
            throw new InvalidProfileException(name + " must be finite and within [0.0, 1.0], got: " + weight);
        }
    }

    public String getProfileId() {
        return profileId;
    }

    public String getVersion() {
        return version;
    }

    public String getLabel() {
        return label;
    }

    public double getUrgencyWeight() {
        return urgencyWeight;
    }

    public double getAgingWeight() {
        return agingWeight;
    }

    public double getFairnessDebtWeight() {
        return fairnessDebtWeight;
    }

    public Optional<PairwiseComparisonMatrix> getSourceMatrix() {
        return Optional.ofNullable(sourceMatrix);
    }

    public Optional<AhpWeightCalculator.CalculationMethod> getCalculationMethod() {
        return Optional.ofNullable(calculationMethod);
    }

    public Optional<ConsistencyAnalyzer.ConsistencyReport> getConsistencyReport() {
        return Optional.ofNullable(consistencyReport);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isIllustrativeDefault() {
        return illustrativeDefault;
    }
}
