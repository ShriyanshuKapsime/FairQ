package com.fairqueue.core.ahp;

import com.fairqueue.core.exception.InvalidProfileException;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;

/**
 * Derives normalized criterion priority weights from a {@link PairwiseComparisonMatrix}.
 *
 * <p>Supports both Principal Eigenvector (power iteration) and Normalized-Column Row-Average
 * methods. Profiles should be computed at configuration time and loaded by the scheduling engine,
 * not recalculated on every allocation event.
 */
public final class AhpWeightCalculator {

    private static final double CONVERGENCE_EPSILON = 1e-12;
    private static final int MAX_ITERATIONS = 500;
    private static final double WEIGHT_SUM_TOLERANCE = 1e-9;

    public enum CalculationMethod {
        PRINCIPAL_EIGENVECTOR,
        NORMALIZED_COLUMN_AVERAGE
    }

    private final ConsistencyAnalyzer consistencyAnalyzer;

    public AhpWeightCalculator() {
        this(new ConsistencyAnalyzer());
    }

    public AhpWeightCalculator(ConsistencyAnalyzer consistencyAnalyzer) {
        this.consistencyAnalyzer = Objects.requireNonNull(
                consistencyAnalyzer, "consistencyAnalyzer must not be null");
    }

    /**
     * Calculates normalized weights using the default Principal Eigenvector method.
     */
    public double[] calculateWeights(PairwiseComparisonMatrix matrix) {
        return calculateWeights(matrix, CalculationMethod.PRINCIPAL_EIGENVECTOR);
    }

    /**
     * Calculates normalized weights using the specified AHP derivation method.
     */
    public double[] calculateWeights(PairwiseComparisonMatrix matrix, CalculationMethod method) {
        Objects.requireNonNull(matrix, "matrix must not be null");
        Objects.requireNonNull(method, "method must not be null");

        double[] raw = switch (method) {
            case PRINCIPAL_EIGENVECTOR -> principalEigenvector(matrix);
            case NORMALIZED_COLUMN_AVERAGE -> normalizedColumnRowAverage(matrix);
        };
        validateNormalizedWeights(raw);
        return raw;
    }

    /**
     * Builds a complete versioned {@link WeightProfile} for a 3-criterion FairQueue matrix
     * (Urgency, Aging, FairnessDebt).
     */
    public WeightProfile buildThreeCriterionProfile(
            String profileId,
            String version,
            String label,
            PairwiseComparisonMatrix matrix,
            CalculationMethod method,
            Instant createdAt,
            boolean illustrativeDefault) {
        Objects.requireNonNull(matrix, "matrix must not be null");
        if (matrix.size() != 3) {
            throw new InvalidProfileException(
                    "FairQueue WeightProfile requires a 3x3 matrix (Urgency, Aging, FairnessDebt), got size "
                            + matrix.size());
        }
        double[] weights = calculateWeights(matrix, method);
        ConsistencyAnalyzer.ConsistencyReport report = consistencyAnalyzer.analyze(matrix, weights);
        return WeightProfile.fromAhp(
                profileId,
                version,
                label,
                weights[0],
                weights[1],
                weights[2],
                matrix,
                method,
                report,
                createdAt,
                illustrativeDefault
        );
    }

    public static void validateNormalizedWeights(double[] weights) {
        if (weights == null || weights.length == 0) {
            throw new InvalidProfileException("Weight array must not be null or empty");
        }
        double sum = 0.0;
        for (double w : weights) {
            if (Double.isNaN(w) || Double.isInfinite(w) || w < 0.0) {
                throw new InvalidProfileException("All AHP weights must be finite and non-negative, got: " + w);
            }
            sum += w;
        }
        if (Math.abs(sum - 1.0) > WEIGHT_SUM_TOLERANCE) {
            throw new InvalidProfileException("AHP weights must sum to 1.0, got: " + sum);
        }
    }

    private static double[] principalEigenvector(PairwiseComparisonMatrix matrix) {
        int n = matrix.size();
        double[] current = new double[n];
        Arrays.fill(current, 1.0 / n);

        for (int iter = 0; iter < MAX_ITERATIONS; iter++) {
            double[] next = new double[n];
            double sum = 0.0;
            for (int i = 0; i < n; i++) {
                double dot = 0.0;
                for (int j = 0; j < n; j++) {
                    dot += matrix.getEntry(i, j) * current[j];
                }
                next[i] = dot;
                sum += dot;
            }
            if (sum <= 0.0) {
                throw new InvalidProfileException("AHP eigenvector iteration produced non-positive sum");
            }
            double maxDiff = 0.0;
            for (int i = 0; i < n; i++) {
                next[i] /= sum;
                maxDiff = Math.max(maxDiff, Math.abs(next[i] - current[i]));
            }
            current = next;
            if (maxDiff < CONVERGENCE_EPSILON) {
                break;
            }
        }
        return current;
    }

    private static double[] normalizedColumnRowAverage(PairwiseComparisonMatrix matrix) {
        int n = matrix.size();
        double[] colSums = new double[n];
        for (int j = 0; j < n; j++) {
            double sum = 0.0;
            for (int i = 0; i < n; i++) {
                sum += matrix.getEntry(i, j);
            }
            colSums[j] = sum;
        }

        double[] weights = new double[n];
        double total = 0.0;
        for (int i = 0; i < n; i++) {
            double rowAvg = 0.0;
            for (int j = 0; j < n; j++) {
                rowAvg += matrix.getEntry(i, j) / colSums[j];
            }
            weights[i] = rowAvg / n;
            total += weights[i];
        }
        for (int i = 0; i < n; i++) {
            weights[i] /= total;
        }
        return weights;
    }
}
