package com.fairqueue.simulation.sweep;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Validates {@link ParameterSweepConfig} constraints and expands parameter dimensions into
 * concrete {@link ParameterCombination} points while guarding against unbounded combinatorial growth.
 */
public final class ParameterSweepValidator {

    private static final double WEIGHT_TOL = 1e-9;

    public SweepValidationResult validateAndExpand(ParameterSweepConfig config, int baseResourceCount) {
        Objects.requireNonNull(config, "config must not be null");
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        if (baseResourceCount < 1) {
            errors.add("Base workload must have at least one resource.");
        }
        if (Double.isNaN(config.baseWu()) || Double.isNaN(config.baseWa()) || Double.isNaN(config.baseWf())
                || config.baseWu() < 0.0 || config.baseWa() < 0.0 || config.baseWf() < 0.0
                || Math.abs((config.baseWu() + config.baseWa() + config.baseWf()) - 1.0) > 1e-6) {
            errors.add("Base weight profile must have non-negative weights summing to 1.0.");
        }

        List<double[]> weightTuples = buildWeightTuples(config, errors);
        List<Double> loads = resolveLoads(config, errors);
        List<Integer> capacities = resolveCapacities(config, baseResourceCount, errors);
        List<Double> durations = resolveDurations(config, errors);

        for (int cap : capacities) {
            if (config.offlineResourceCount() >= cap) {
                errors.add("Offline resource count (" + config.offlineResourceCount()
                        + ") must be less than resource capacity (" + cap + ") so at least 1 resource remains active.");
            }
        }

        if (!errors.isEmpty()) {
            return new SweepValidationResult(false, errors, warnings, List.of(), 0);
        }

        long rawProduct = (long) weightTuples.size() * loads.size() * capacities.size() * durations.size();
        if (rawProduct > config.maxCombinations()) {
            errors.add("Parameter combination count (" + rawProduct + ") exceeds configured safety limit ("
                    + config.maxCombinations() + "). Increase step size or narrow ranges.");
            return new SweepValidationResult(false, errors, warnings, List.of(), 0);
        }

        List<ParameterCombination> combinations = new ArrayList<>((int) rawProduct);
        int idx = 1;
        for (double[] w : weightTuples) {
            for (double load : loads) {
                for (int cap : capacities) {
                    for (double dur : durations) {
                        String label = buildCombinationLabel(config.sweepType(), w, load, cap, dur);
                        combinations.add(new ParameterCombination(
                                idx++,
                                label,
                                w[0],
                                w[1],
                                w[2],
                                load,
                                cap,
                                dur,
                                config.offlineResourceCount()));
                    }
                }
            }
        }

        int totalExecutions = combinations.size() * config.policyIds().size() * config.repetitions();
        if (combinations.size() > 30 || totalExecutions > 200) {
            warnings.add("Large parameter sweep: " + combinations.size() + " combinations x "
                    + config.policyIds().size() + " policies x " + config.repetitions()
                    + " rep(s) = " + totalExecutions + " simulation executions.");
        }
        return new SweepValidationResult(true, errors, warnings, combinations, totalExecutions);
    }

    private static List<double[]> buildWeightTuples(ParameterSweepConfig config, List<String> errors) {
        ParameterSweepType type = config.sweepType();
        if (type == ParameterSweepType.WEIGHT_GRID) {
            double step = config.weightGridStep();
            if (Double.isNaN(step) || Double.isInfinite(step) || step <= 0.0 || step > 1.0) {
                errors.add("weightGridStep must lie in (0.0, 1.0], got: " + step);
                return List.of();
            }
            int steps = (int) Math.round(1.0 / step);
            if (Math.abs((steps * step) - 1.0) > 1e-4) {
                errors.add("weightGridStep (" + step + ") must evenly divide 1.0 (e.g. 0.1, 0.2, 0.25, 0.5).");
                return List.of();
            }
            List<double[]> grid = new ArrayList<>();
            for (int iu = 0; iu <= steps; iu++) {
                for (int ia = 0; ia <= steps - iu; ia++) {
                    int ifair = steps - iu - ia;
                    double wU = round4(iu * step);
                    double wA = round4(ia * step);
                    double wF = round4(Math.max(0.0, 1.0 - wU - wA));
                    if (ifair == 0) {
                        wF = 0.0;
                        wA = round4(1.0 - wU);
                    }
                    if (wU >= -WEIGHT_TOL && wA >= -WEIGHT_TOL && wF >= -WEIGHT_TOL
                            && Math.abs((wU + wA + wF) - 1.0) <= 1e-6) {
                        grid.add(new double[]{wU, wA, wF});
                    }
                }
            }
            if (grid.isEmpty()) {
                errors.add("Weight grid produced zero valid weight combinations.");
            }
            return grid;
        }

        if (type == ParameterSweepType.WEIGHT_SINGLE_VARIABLE
                || (type == ParameterSweepType.COMBINED && config.singleWeightValues().size() > 1)) {
            List<Double> values = config.singleWeightValues();
            if (values.isEmpty()) {
                errors.add("Single-variable weight sweep requires at least one weight value.");
                return List.of();
            }
            List<double[]> out = new ArrayList<>(values.size());
            for (double v : values) {
                if (Double.isNaN(v) || Double.isInfinite(v) || v < 0.0 || v > 1.0) {
                    errors.add("Weight value must be in [0.0, 1.0], got: " + v);
                    return List.of();
                }
                out.add(computeSingleVariableWeights(
                        config.primaryWeightCriterion(), v,
                        config.baseWu(), config.baseWa(), config.baseWf()));
            }
            return out;
        }

        return List.of(new double[]{config.baseWu(), config.baseWa(), config.baseWf()});
    }

    /**
     * Varies one criterion to {@code targetValue} in {@code [0, 1]} while keeping the remaining two
     * criteria in their base ratio (or equal split 0.5/0.5 when both base remaining weights are 0).
     */
    public static double[] computeSingleVariableWeights(
            WeightCriterion criterion,
            double targetValue,
            double baseWu,
            double baseWa,
            double baseWf) {
        double rem = Math.max(0.0, 1.0 - targetValue);
        return switch (criterion) {
            case URGENCY -> {
                double[] split = splitRemainder(rem, baseWa, baseWf);
                yield new double[]{targetValue, split[0], split[1]};
            }
            case AGING -> {
                double[] split = splitRemainder(rem, baseWu, baseWf);
                yield new double[]{split[0], targetValue, split[1]};
            }
            case FAIRNESS_DEBT -> {
                double[] split = splitRemainder(rem, baseWu, baseWa);
                yield new double[]{split[0], split[1], targetValue};
            }
        };
    }

    private static double[] splitRemainder(double remainder, double w1, double w2) {
        double sum = w1 + w2;
        if (sum <= 1e-12) {
            double half = remainder * 0.5;
            return new double[]{half, remainder - half};
        }
        double a = remainder * (w1 / sum);
        double b = Math.max(0.0, remainder - a);
        return new double[]{a, b};
    }

    private static List<Double> resolveLoads(ParameterSweepConfig config, List<String> errors) {
        if (config.sweepType() == ParameterSweepType.ARRIVAL_LOAD
                || config.sweepType() == ParameterSweepType.COMBINED) {
            if (config.arrivalLoadMultipliers().isEmpty()) {
                errors.add("Arrival-load sweep requires at least one multiplier.");
                return List.of();
            }
            for (double m : config.arrivalLoadMultipliers()) {
                if (Double.isNaN(m) || Double.isInfinite(m) || m <= 0.0 || m > 20.0) {
                    errors.add("Arrival load multiplier must lie in (0.0, 20.0], got: " + m);
                    return List.of();
                }
            }
            return config.arrivalLoadMultipliers();
        }
        return List.of(1.0);
    }

    private static List<Integer> resolveCapacities(
            ParameterSweepConfig config,
            int baseResourceCount,
            List<String> errors) {
        if (config.sweepType() == ParameterSweepType.RESOURCE_CAPACITY
                || config.sweepType() == ParameterSweepType.COMBINED) {
            if (config.resourceCapacities().isEmpty()) {
                errors.add("Resource-capacity sweep requires at least one capacity value.");
                return List.of();
            }
            for (int c : config.resourceCapacities()) {
                if (c < 1 || c > 64) {
                    errors.add("Resource capacity must lie in [1, 64], got: " + c);
                    return List.of();
                }
            }
            return config.resourceCapacities();
        }
        return List.of(Math.max(1, baseResourceCount));
    }

    private static List<Double> resolveDurations(ParameterSweepConfig config, List<String> errors) {
        if (config.sweepType() == ParameterSweepType.SERVICE_DURATION
                || config.sweepType() == ParameterSweepType.COMBINED) {
            if (config.durationMultipliers().isEmpty()) {
                errors.add("Service-duration sweep requires at least one multiplier.");
                return List.of();
            }
            for (double d : config.durationMultipliers()) {
                if (Double.isNaN(d) || Double.isInfinite(d) || d <= 0.0 || d > 20.0) {
                    errors.add("Duration multiplier must lie in (0.0, 20.0], got: " + d);
                    return List.of();
                }
            }
            return config.durationMultipliers();
        }
        return List.of(1.0);
    }

    private static String buildCombinationLabel(
            ParameterSweepType type,
            double[] w,
            double load,
            int cap,
            double dur) {
        return switch (type) {
            case WEIGHT_SINGLE_VARIABLE, WEIGHT_GRID ->
                    String.format("wU=%.2f, wA=%.2f, wF=%.2f", w[0], w[1], w[2]);
            case ARRIVAL_LOAD -> String.format("Load=%.2fx", load);
            case RESOURCE_CAPACITY -> "Cap=" + cap;
            case SERVICE_DURATION -> String.format("Dur=%.2fx", dur);
            case COMBINED -> String.format("Load=%.2fx | Cap=%d | Dur=%.2fx | w=(%.2f,%.2f,%.2f)",
                    load, cap, dur, w[0], w[1], w[2]);
        };
    }

    private static double round4(double v) {
        return Math.round(v * 10_000.0) / 10_000.0;
    }
}
