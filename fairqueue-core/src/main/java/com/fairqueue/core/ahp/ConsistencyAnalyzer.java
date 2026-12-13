package com.fairqueue.core.ahp;

import com.fairqueue.core.exception.InvalidProfileException;

import java.util.Objects;

/**
 * Evaluates AHP eigenvalue consistency metrics ({@code lambdaMax}, {@code CI}, {@code CR})
 * using Saaty's standard Random Index (RI) table.
 *
 * <p>Note: A Consistency Ratio below {@code 0.10} is a conventional AHP internal-consistency guideline;
 * it does not constitute empirical proof that the resulting weights optimize real queue outcomes.
 */
public final class ConsistencyAnalyzer {

    public static final double DEFAULT_WARNING_THRESHOLD = 0.10;

    /**
     * Standard Saaty Random Index values indexed by matrix dimension n (1..10).
     */
    private static final double[] SAATY_RI = {
            0.00, // n = 0 (unused)
            0.00, // n = 1
            0.00, // n = 2
            0.58, // n = 3
            0.90, // n = 4
            1.12, // n = 5
            1.24, // n = 6
            1.32, // n = 7
            1.41, // n = 8
            1.45, // n = 9
            1.49  // n = 10
    };

    private final double warningThreshold;

    public ConsistencyAnalyzer() {
        this(DEFAULT_WARNING_THRESHOLD);
    }

    public ConsistencyAnalyzer(double warningThreshold) {
        if (Double.isNaN(warningThreshold) || Double.isInfinite(warningThreshold) || warningThreshold <= 0.0) {
            throw new InvalidProfileException("CR warning threshold must be finite and positive: " + warningThreshold);
        }
        this.warningThreshold = warningThreshold;
    }

    public double getWarningThreshold() {
        return warningThreshold;
    }

    /**
     * Returns Saaty's Random Index for matrix size {@code n}.
     */
    public static double randomIndexForSize(int n) {
        if (n < 1 || n >= SAATY_RI.length) {
            throw new InvalidProfileException(
                    "Saaty Random Index is defined for matrix sizes 1..10, got: " + n);
        }
        return SAATY_RI[n];
    }

    /**
     * Computes {@code lambdaMax}, {@code CI}, {@code CR}, and whether a review warning should be raised.
     */
    public ConsistencyReport analyze(PairwiseComparisonMatrix matrix, double[] normalizedWeights) {
        Objects.requireNonNull(matrix, "matrix must not be null");
        Objects.requireNonNull(normalizedWeights, "normalizedWeights must not be null");

        int n = matrix.size();
        if (normalizedWeights.length != n) {
            throw new InvalidProfileException(
                    "Weight vector length (" + normalizedWeights.length + ") does not match matrix size (" + n + ")");
        }

        double lambdaMax = computeLambdaMax(matrix, normalizedWeights);
        double ci = (n <= 1) ? 0.0 : Math.max(0.0, (lambdaMax - n) / (n - 1));
        double ri = randomIndexForSize(n);
        double cr = (ri == 0.0) ? 0.0 : (ci / ri);
        boolean warning = n >= 3 && cr >= warningThreshold;

        String message;
        if (n < 3) {
            message = "2x2 pairwise matrices are always consistent (CR = 0.000).";
        } else if (warning) {
            message = String.format(
                    "Consistency warning: CR = %.4f >= %.2f threshold (CI = %.4f, RI = %.2f). "
                            + "Review pairwise judgments for transitivity.",
                    cr, warningThreshold, ci, ri);
        } else {
            message = String.format(
                    "Judgments satisfy AHP consistency guideline: CR = %.4f < %.2f (CI = %.4f, RI = %.2f). "
                            + "Note: consistency does not prove empirical optimality.",
                    cr, warningThreshold, ci, ri);
        }

        return new ConsistencyReport(lambdaMax, ci, ri, cr, warningThreshold, warning, message);
    }

    private static double computeLambdaMax(PairwiseComparisonMatrix matrix, double[] weights) {
        int n = matrix.size();
        double sumRatio = 0.0;
        for (int i = 0; i < n; i++) {
            double rowWeightedSum = 0.0;
            for (int j = 0; j < n; j++) {
                rowWeightedSum += matrix.getEntry(i, j) * weights[j];
            }
            if (weights[i] <= 0.0) {
                throw new InvalidProfileException("AHP weight at index " + i + " must be positive: " + weights[i]);
            }
            sumRatio += rowWeightedSum / weights[i];
        }
        return sumRatio / n;
    }

    /**
     * Immutable consistency analysis report.
     */
    public record ConsistencyReport(
            double lambdaMax,
            double consistencyIndex,
            double randomIndex,
            double consistencyRatio,
            double warningThreshold,
            boolean warningTriggered,
            String message) {
    }
}
