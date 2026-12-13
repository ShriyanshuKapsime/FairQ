package com.fairqueue.simulation;

import java.util.List;
import java.util.Optional;

/**
 * Descriptive aggregate summary statistics across experiment repetitions.
 *
 * <p>Standard deviation uses population standard deviation
 * {@code sqrt(sum((x_i - mean)^2) / sampleCount)} so single-repetition runs evaluate cleanly
 * to {@code 0.0} without division by zero.
 */
public record MetricAggregateStats(
        double mean,
        double min,
        double max,
        double stdDev,
        int sampleCount) {

    public static Optional<MetricAggregateStats> fromValues(List<Double> values) {
        if (values == null || values.isEmpty()) {
            return Optional.empty();
        }
        double sum = 0.0;
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (double v : values) {
            sum += v;
            if (v < min) {
                min = v;
            }
            if (v > max) {
                max = v;
            }
        }
        int n = values.size();
        double mean = sum / n;
        double sqDiffSum = 0.0;
        for (double v : values) {
            double diff = v - mean;
            sqDiffSum += diff * diff;
        }
        double stdDev = Math.sqrt(sqDiffSum / n);
        return Optional.of(new MetricAggregateStats(mean, min, max, stdDev, n));
    }
}
