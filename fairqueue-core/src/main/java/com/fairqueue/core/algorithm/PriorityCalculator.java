package com.fairqueue.core.algorithm;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.exception.InvalidProfileException;

import java.util.Objects;

/**
 * Pure mathematical score calculator for AFAS and reduced-criterion variants.
 *
 * <p>AFAS formula: {@code S(i) = wU * U(i) + wA * A(i) + wF * F(i)}, where all criteria and weights
 * lie in {@code [0.0, 1.0]} and {@code wU + wA + wF = 1.0}.
 */
public final class PriorityCalculator {

    private static final double BOUND_EPSILON = 1e-9;

    /**
     * Computes full AFAS priority score {@code S(i)}.
     */
    public double calculateAfasScore(
            double urgency,
            double aging,
            double fairnessDebt,
            WeightProfile weights) {
        Objects.requireNonNull(weights, "weights must not be null");
        validateUnitInterval(urgency, "urgency");
        validateUnitInterval(aging, "aging");
        validateUnitInterval(fairnessDebt, "fairnessDebt");

        double score = weights.getUrgencyWeight() * urgency
                + weights.getAgingWeight() * aging
                + weights.getFairnessDebtWeight() * fairnessDebt;
        return clampUnit(score);
    }

    /**
     * Computes a normalized two-criterion weighted score {@code w1 * v1 + w2 * v2}
     * where {@code w1 + w2 = 1.0}.
     */
    public double calculateTwoCriterionScore(
            double weight1,
            double value1,
            double weight2,
            double value2) {
        validateUnitInterval(weight1, "weight1");
        validateUnitInterval(weight2, "weight2");
        validateUnitInterval(value1, "value1");
        validateUnitInterval(value2, "value2");
        if (Math.abs((weight1 + weight2) - 1.0) > 1e-6) {
            throw new InvalidProfileException(
                    "Two-criterion weights must sum to 1.0, got: " + (weight1 + weight2));
        }
        return clampUnit(weight1 * value1 + weight2 * value2);
    }

    private static void validateUnitInterval(double value, String label) {
        if (Double.isNaN(value) || Double.isInfinite(value)
                || value < -BOUND_EPSILON || value > 1.0 + BOUND_EPSILON) {
            throw new IllegalArgumentException(label + " must lie in [0.0, 1.0], got: " + value);
        }
    }

    private static double clampUnit(double value) {
        if (value < 0.0) {
            return 0.0;
        }
        if (value > 1.0) {
            return 1.0;
        }
        return value;
    }
}
