package com.fairqueue.core.ahp;

import com.fairqueue.core.exception.InvalidProfileException;

import java.util.List;
import java.util.Objects;

/**
 * Validated reciprocal pairwise comparison matrix following Saaty's Analytic Hierarchy Process (AHP).
 *
 * <p>Standard Saaty fundamental scale values range from {@code 1} (equal importance) to {@code 9}
 * (extreme importance), with corresponding reciprocals {@code 1/9 .. 1}.
 */
public final class PairwiseComparisonMatrix {

    private static final double DIAGONAL_TOLERANCE = 1e-9;
    private static final double RECIPROCAL_TOLERANCE = 1e-6;

    private final List<String> criteriaNames;
    private final double[][] entries;

    private PairwiseComparisonMatrix(List<String> criteriaNames, double[][] entries) {
        this.criteriaNames = List.copyOf(criteriaNames);
        this.entries = deepCopy(entries);
    }

    /**
     * Constructs and validates a full {@code n x n} pairwise comparison matrix.
     */
    public static PairwiseComparisonMatrix of(List<String> criteriaNames, double[][] matrix) {
        Objects.requireNonNull(criteriaNames, "criteriaNames must not be null");
        Objects.requireNonNull(matrix, "matrix must not be null");

        int n = criteriaNames.size();
        if (n < 2) {
            throw new InvalidProfileException("AHP matrix requires at least 2 criteria, got: " + n);
        }
        for (String criterion : criteriaNames) {
            if (criterion == null || criterion.isBlank()) {
                throw new InvalidProfileException("AHP criterion names must not be null or blank");
            }
        }
        if (matrix.length != n) {
            throw new InvalidProfileException(
                    "AHP matrix row count (" + matrix.length + ") does not match criteria count (" + n + ")");
        }
        for (int row = 0; row < n; row++) {
            if (matrix[row] == null || matrix[row].length != n) {
                throw new InvalidProfileException(
                        "AHP matrix must be square (" + n + "x" + n + "), invalid row " + row);
            }
        }

        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                double value = matrix[i][j];
                if (Double.isNaN(value) || Double.isInfinite(value) || value <= 0.0) {
                    throw new InvalidProfileException(
                            "AHP matrix entries must be finite and strictly positive at (" + i + "," + j + "): " + value);
                }
                if (i == j && Math.abs(value - 1.0) > DIAGONAL_TOLERANCE) {
                    throw new InvalidProfileException(
                            "AHP diagonal entry (" + i + "," + i + ") must equal 1.0, got: " + value);
                }
                if (i < j) {
                    double reciprocal = matrix[j][i];
                    if (Double.isNaN(reciprocal) || Double.isInfinite(reciprocal) || reciprocal <= 0.0) {
                        throw new InvalidProfileException(
                                "AHP reciprocal entry (" + j + "," + i + ") must be positive: " + reciprocal);
                    }
                    double product = value * reciprocal;
                    if (Math.abs(product - 1.0) > RECIPROCAL_TOLERANCE) {
                        throw new InvalidProfileException(
                                "AHP reciprocal violation at (" + i + "," + j + ")=" + value
                                        + " and (" + j + "," + i + ")=" + reciprocal
                                        + " (product=" + product + ")");
                    }
                }
            }
        }

        return new PairwiseComparisonMatrix(criteriaNames, matrix);
    }

    /**
     * Convenience factory for FairQueue's three standard criteria (Urgency, Aging, Fairness Debt)
     * given upper-triangle pairwise ratios, automatically populating exact reciprocals.
     *
     * @param urgencyVsAging relative importance of Urgency over Aging
     * @param urgencyVsFairnessDebt relative importance of Urgency over Fairness Debt
     * @param agingVsFairnessDebt relative importance of Aging over Fairness Debt
     */
    public static PairwiseComparisonMatrix forThreeCriteria(
            double urgencyVsAging,
            double urgencyVsFairnessDebt,
            double agingVsFairnessDebt) {
        validatePositiveFinite(urgencyVsAging, "urgencyVsAging");
        validatePositiveFinite(urgencyVsFairnessDebt, "urgencyVsFairnessDebt");
        validatePositiveFinite(agingVsFairnessDebt, "agingVsFairnessDebt");

        double[][] matrix = {
                {1.0, urgencyVsAging, urgencyVsFairnessDebt},
                {1.0 / urgencyVsAging, 1.0, agingVsFairnessDebt},
                {1.0 / urgencyVsFairnessDebt, 1.0 / agingVsFairnessDebt, 1.0}
        };
        return of(List.of("Urgency", "Aging", "FairnessDebt"), matrix);
    }

    /**
     * Returns whether a value matches a standard Saaty integer (1..9) or its reciprocal (1/9..1).
     */
    public static boolean isStandardSaatyScaleValue(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value) || value <= 0.0) {
            return false;
        }
        for (int k = 1; k <= 9; k++) {
            if (Math.abs(value - k) <= 1e-6 || Math.abs(value - (1.0 / k)) <= 1e-6) {
                return true;
            }
        }
        return false;
    }

    public int size() {
        return criteriaNames.size();
    }

    public List<String> getCriteriaNames() {
        return criteriaNames;
    }

    public double getEntry(int row, int col) {
        return entries[row][col];
    }

    /**
     * Returns a defensive copy of the underlying comparison matrix.
     */
    public double[][] toArray() {
        return deepCopy(entries);
    }

    private static void validatePositiveFinite(double value, String label) {
        if (Double.isNaN(value) || Double.isInfinite(value) || value <= 0.0) {
            throw new InvalidProfileException(label + " must be finite and strictly positive, got: " + value);
        }
    }

    private static double[][] deepCopy(double[][] source) {
        double[][] copy = new double[source.length][];
        for (int i = 0; i < source.length; i++) {
            copy[i] = source[i].clone();
        }
        return copy;
    }
}
