package com.fairqueue.api.service;

import com.fairqueue.simulation.PolicyExperimentMetrics;

import java.util.Optional;
import java.util.function.Function;

/**
 * Analytical metrics supported for research sweep charts and 2D Java heatmap construction.
 */
public enum ResearchMetric {
    AVG_WAIT("Avg Waiting Time (s)", false, PolicyExperimentMetrics::getAverageWaitingSeconds),
    P95_WAIT("95th Percentile Wait (s)", false, PolicyExperimentMetrics::getP95WaitingSeconds),
    MAX_WAIT("Max Waiting Time (s)", false, PolicyExperimentMetrics::getMaxWaitingSeconds),
    JAINS_INDEX("Jain's Fairness Index", true, PolicyExperimentMetrics::getJainsFairnessIndex),
    STARVATION("Starvation Count", false, m -> Optional.of((double) m.getStarvationCount())),
    THROUGHPUT("Throughput (req/hr)", true, PolicyExperimentMetrics::getThroughputPerHour),
    UTILIZATION("Available Capacity Util (%)", true,
            m -> m.getAvailableCapacityUtilizationRatio()
                    .or(() -> m.getResourceUtilizationRatio())
                    .map(v -> v * 100.0));

    private final String label;
    private final boolean higherIsBetter;
    private final Function<PolicyExperimentMetrics, Optional<Double>> extractor;

    ResearchMetric(
            String label,
            boolean higherIsBetter,
            Function<PolicyExperimentMetrics, Optional<Double>> extractor) {
        this.label = label;
        this.higherIsBetter = higherIsBetter;
        this.extractor = extractor;
    }

    public String getLabel() {
        return label;
    }

    public boolean isHigherIsBetter() {
        return higherIsBetter;
    }

    public Optional<Double> extract(PolicyExperimentMetrics m) {
        return extractor.apply(m);
    }
}
