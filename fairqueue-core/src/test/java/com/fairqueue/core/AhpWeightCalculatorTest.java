package com.fairqueue.core;

import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.ahp.ConsistencyAnalyzer;
import com.fairqueue.core.ahp.PairwiseComparisonMatrix;
import com.fairqueue.core.ahp.WeightPresetCatalog;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.exception.InvalidProfileException;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.ServiceResource;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AhpWeightCalculatorTest {

    @Test
    void validatesMatrixDimensionsPositivityAndReciprocals() {
        assertThrows(InvalidProfileException.class, () ->
                PairwiseComparisonMatrix.of(List.of("A"), new double[][]{{1.0}}));

        assertThrows(InvalidProfileException.class, () ->
                PairwiseComparisonMatrix.of(List.of("A", "B"), new double[][]{{1.0, 2.0}}));

        assertThrows(InvalidProfileException.class, () ->
                PairwiseComparisonMatrix.of(List.of("A", "B"), new double[][]{{1.0, 0.0}, {1.0, 1.0}}));

        assertThrows(InvalidProfileException.class, () ->
                PairwiseComparisonMatrix.of(List.of("A", "B"), new double[][]{{2.0, 1.0}, {1.0, 1.0}}));

        assertThrows(InvalidProfileException.class, () ->
                PairwiseComparisonMatrix.of(
                        List.of("U", "A", "F"),
                        new double[][]{
                                {1.0, 3.0, 5.0},
                                {0.5, 1.0, 2.0},
                                {0.2, 0.5, 1.0}
                        }));
    }

    @Test
    void equalComparisonsProduceEqualNormalizedWeightsAndZeroConsistencyRatio() {
        PairwiseComparisonMatrix equalMatrix = PairwiseComparisonMatrix.forThreeCriteria(1.0, 1.0, 1.0);
        AhpWeightCalculator calculator = new AhpWeightCalculator();

        WeightProfile profile = calculator.buildThreeCriterionProfile(
                "ahp-equal",
                "1.0",
                "Equal Importance",
                equalMatrix,
                AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR,
                Instant.EPOCH,
                false);

        assertEquals(1.0 / 3.0, profile.getUrgencyWeight(), 1e-6);
        assertEquals(1.0 / 3.0, profile.getAgingWeight(), 1e-6);
        assertEquals(1.0 / 3.0, profile.getFairnessDebtWeight(), 1e-6);
        assertEquals(1.0, profile.getUrgencyWeight() + profile.getAgingWeight() + profile.getFairnessDebtWeight(), 1e-9);

        var report = profile.getConsistencyReport().orElseThrow();
        assertEquals(3.0, report.lambdaMax(), 1e-6);
        assertEquals(0.0, report.consistencyIndex(), 1e-6);
        assertEquals(0.0, report.consistencyRatio(), 1e-6);
        assertFalse(report.warningTriggered());
    }

    @Test
    void derivesNormalizedWeightsAndPassesConsistentMatrixCheck() {
        PairwiseComparisonMatrix matrix = PairwiseComparisonMatrix.forThreeCriteria(3.0, 5.0, 2.0);
        AhpWeightCalculator calculator = new AhpWeightCalculator();

        double[] eigenWeights = calculator.calculateWeights(
                matrix, AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR);
        double[] colAvgWeights = calculator.calculateWeights(
                matrix, AhpWeightCalculator.CalculationMethod.NORMALIZED_COLUMN_AVERAGE);

        assertEquals(1.0, eigenWeights[0] + eigenWeights[1] + eigenWeights[2], 1e-9);
        assertEquals(1.0, colAvgWeights[0] + colAvgWeights[1] + colAvgWeights[2], 1e-9);
        assertTrue(eigenWeights[0] > eigenWeights[1] && eigenWeights[1] > eigenWeights[2]);

        WeightProfile profile = calculator.buildThreeCriterionProfile(
                "ahp-consistent",
                "1.0",
                "Consistent Profile",
                matrix,
                AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR,
                Instant.EPOCH,
                true);

        var report = profile.getConsistencyReport().orElseThrow();
        assertEquals(0.58, report.randomIndex(), 1e-9);
        assertTrue(report.lambdaMax() >= 3.0 - 1e-6);
        assertTrue(report.consistencyRatio() < ConsistencyAnalyzer.DEFAULT_WARNING_THRESHOLD);
        assertFalse(report.warningTriggered());
        assertTrue(profile.getSourceMatrix().isPresent());
    }

    @Test
    void handlesExtremeConsistentSaatyValuesAndDetectsInconsistency() {
        // Consistent extreme dominance: U=9 vs A, U=9 vs F, A=1 vs F
        PairwiseComparisonMatrix extremeConsistent = PairwiseComparisonMatrix.forThreeCriteria(9.0, 9.0, 1.0);
        assertTrue(PairwiseComparisonMatrix.isStandardSaatyScaleValue(9.0));
        assertTrue(PairwiseComparisonMatrix.isStandardSaatyScaleValue(1.0 / 9.0));

        AhpWeightCalculator calculator = new AhpWeightCalculator();
        WeightProfile extremeProfile = calculator.buildThreeCriterionProfile(
                "ahp-extreme",
                "1.0",
                "Extreme Consistent",
                extremeConsistent,
                AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR,
                Instant.EPOCH,
                false);
        assertEquals(1.0,
                extremeProfile.getUrgencyWeight()
                        + extremeProfile.getAgingWeight()
                        + extremeProfile.getFairnessDebtWeight(),
                1e-9);
        assertFalse(extremeProfile.getConsistencyReport().orElseThrow().warningTriggered());

        // Intransitive preferences: U >> A (9), A >> F (9), yet F >> U (9 => U/F = 1/9)
        PairwiseComparisonMatrix inconsistent = PairwiseComparisonMatrix.forThreeCriteria(9.0, 1.0 / 9.0, 9.0);
        WeightProfile badProfile = calculator.buildThreeCriterionProfile(
                "ahp-inconsistent",
                "1.0",
                "Inconsistent Matrix",
                inconsistent,
                AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR,
                Instant.EPOCH,
                true);

        var report = badProfile.getConsistencyReport().orElseThrow();
        assertTrue(report.consistencyRatio() >= 0.10);
        assertTrue(report.warningTriggered());
        assertTrue(report.message().contains("Consistency warning"));
    }

    @Test
    void presetsHaveValidWeightsDistinctFromAhpAndApplyToAfasEngine() {
        List<WeightProfile> presets = WeightPresetCatalog.listPresets();
        assertEquals(4, presets.size());
        for (WeightProfile preset : presets) {
            assertEquals(1.0, preset.getUrgencyWeight() + preset.getAgingWeight() + preset.getFairnessDebtWeight(),
                    1e-6);
            assertTrue(preset.getSourceMatrix().isEmpty());
        }

        // Apply AHP weights emphasizing Urgency into FairQueue AFAS and verify allocation reflects them.
        PairwiseComparisonMatrix matrix = PairwiseComparisonMatrix.forThreeCriteria(5.0, 7.0, 2.0);
        WeightProfile ahpWeights = new AhpWeightCalculator().buildThreeCriterionProfile(
                "ahp-applied", "1.0", "Urgency-Heavy AHP",
                matrix, AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR, Instant.EPOCH, false);

        QueueProfile profile = QueueProfile.builder("ahp-exec", "1.0", "Generic")
                .weightProfile(ahpWeights)
                .build();
        QueueEngine engine = new DefaultQueueEngine(profile, new FairQueuePolicy(),
                Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), java.time.ZoneOffset.UTC));
        engine.registerResource(ServiceResource.create("R-1", "Desk 1", Set.of("GEN")));
        engine.register(QueueRequest.create("REQ-LOW", "Routine", Set.of("GEN"), 0.1));
        engine.register(QueueRequest.create("REQ-HIGH", "Priority", Set.of("GEN"), 0.9));

        AllocationResult result = engine.allocateNext();
        assertEquals("REQ-HIGH", result.getDecisionRecord().orElseThrow().getSelectedRequestId());
    }

    @Test
    void rejectsWeightsNotSummingToOne() {
        assertThrows(InvalidProfileException.class, () ->
                WeightProfile.of("bad", "1.0", "Bad Sum", 0.5, 0.5, 0.5, Instant.EPOCH, true));
        assertThrows(InvalidProfileException.class, () ->
                WeightProfile.of("neg", "1.0", "Negative", -0.1, 0.6, 0.5, Instant.EPOCH, true));
    }
}
