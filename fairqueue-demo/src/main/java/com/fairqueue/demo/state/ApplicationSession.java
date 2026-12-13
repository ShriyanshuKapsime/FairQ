package com.fairqueue.demo.state;

import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;
import com.fairqueue.simulation.CustomScenario;
import com.fairqueue.simulation.ExperimentConfig;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.ExperimentRunner;
import com.fairqueue.simulation.PolicyComparisonMetrics;
import com.fairqueue.simulation.PolicyComparisonTarget;
import com.fairqueue.simulation.SimulationWorkload;
import com.fairqueue.simulation.persistence.DomainConfigRecord;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import com.fairqueue.simulation.sweep.ParameterSweepConfig;
import com.fairqueue.simulation.sweep.ParameterSweepProgress;
import com.fairqueue.simulation.sweep.ParameterSweepReport;
import javafx.application.Platform;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * JavaFX application-layer session facade delegating all business orchestration,
 * engine commands, persistence, simulations, and exports to {@link FairQueueApplicationService}
 * while preserving JavaFX thread dispatching.
 */
public final class ApplicationSession {

    public interface SessionObserver {
        void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics);

        default void onActivityEvent(String formattedMessage) {
        }

        default void onDomainChanged(DomainProfile activeDomain) {
        }

        default void onWeightProfilesChanged(List<WeightProfile> profiles) {
        }

        default void onStoredProfilesChanged(List<StoredWeightProfile> profiles) {
        }

        default void onScenariosChanged(List<CustomScenario> scenarios) {
        }

        default void onExperimentsChanged(List<ExperimentReport> reports) {
        }

        default void onResearchSweepsChanged(List<ParameterSweepReport> sweeps) {
        }
    }

    private final FairQueueApplicationService service;
    private final Map<SessionObserver, FairQueueApplicationService.SessionObserver> observerBridges =
            new ConcurrentHashMap<>();

    public ApplicationSession() {
        this(defaultEngine(), new FairQueueDataStore());
    }

    public ApplicationSession(QueueEngine engine) {
        this(engine, null);
    }

    public ApplicationSession(FairQueueDataStore dataStore) {
        this(defaultEngine(), dataStore);
    }

    public ApplicationSession(QueueEngine engine, FairQueueDataStore dataStore) {
        this.service = new FairQueueApplicationService(
                Objects.requireNonNull(engine, "engine must not be null"),
                dataStore,
                ApplicationSession::dispatchToUiThread);
    }

    public FairQueueApplicationService getApplicationService() {
        return service;
    }

    private static QueueEngine defaultEngine() {
        return new DefaultQueueEngine(
                QueueProfile.builder(
                                "baseline-illustrative-v1",
                                "1.0.0-illustrative",
                                "Generic Queue (Illustrative Baseline)")
                        .resourceSelectionPolicy(new CapabilitySpecificityFirstPolicy())
                        .build(),
                new FairQueuePolicy(),
                Clock.systemUTC());
    }

    public List<String> getRecoveryWarnings() {
        return service.getRecoveryWarnings();
    }

    public void addObserver(SessionObserver observer) {
        Objects.requireNonNull(observer, "observer must not be null");
        observerBridges.computeIfAbsent(observer, obs -> {
            FairQueueApplicationService.SessionObserver bridge = new FairQueueApplicationService.SessionObserver() {
                @Override
                public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
                    obs.onSnapshotUpdated(snapshot, metrics);
                }

                @Override
                public void onActivityEvent(String formattedMessage) {
                    obs.onActivityEvent(formattedMessage);
                }

                @Override
                public void onDomainChanged(DomainProfile activeDomain) {
                    obs.onDomainChanged(activeDomain);
                }

                @Override
                public void onWeightProfilesChanged(List<WeightProfile> profiles) {
                    obs.onWeightProfilesChanged(profiles);
                }

                @Override
                public void onStoredProfilesChanged(List<StoredWeightProfile> profiles) {
                    obs.onStoredProfilesChanged(profiles);
                }

                @Override
                public void onScenariosChanged(List<CustomScenario> scenarios) {
                    obs.onScenariosChanged(scenarios);
                }

                @Override
                public void onExperimentsChanged(List<ExperimentReport> reports) {
                    obs.onExperimentsChanged(reports);
                }

                @Override
                public void onResearchSweepsChanged(List<ParameterSweepReport> sweeps) {
                    obs.onResearchSweepsChanged(sweeps);
                }
            };
            service.addObserver(bridge);
            return bridge;
        });
    }

    public void removeObserver(SessionObserver observer) {
        FairQueueApplicationService.SessionObserver bridge = observerBridges.remove(observer);
        if (bridge != null) {
            service.removeObserver(bridge);
        }
    }

    public QueueRequest registerRequest(
            String requestId,
            String category,
            String label,
            String rawCapabilities,
            double normalizedUrgency) {
        return service.registerRequest(requestId, category, label, rawCapabilities, normalizedUrgency);
    }

    public QueueRequest registerRequest(
            String requestId,
            String category,
            String rawCapabilities,
            double normalizedUrgency) {
        return service.registerRequest(requestId, category, rawCapabilities, normalizedUrgency);
    }

    public ServiceResource registerResource(
            String resourceId,
            String displayName,
            String rawCapabilities) {
        return service.registerResource(resourceId, displayName, rawCapabilities);
    }

    public AllocationResult allocateNext() {
        return service.allocateNext();
    }

    public QueueRequest startService(String requestId) {
        return service.startService(requestId);
    }

    public QueueRequest completeRequest(String requestId) {
        return service.completeRequest(requestId);
    }

    public QueueRequest cancelRequest(String requestId) {
        return service.cancelRequest(requestId);
    }

    public QueueRequest expireRequest(String requestId) {
        return service.expireRequest(requestId);
    }

    public ServiceResource setResourceStatus(String resourceId, ResourceStatus targetStatus) {
        return service.setResourceStatus(resourceId, targetStatus);
    }

    public void setSchedulingPolicy(PolicyCatalog.SchedulingPolicyOption option) {
        Objects.requireNonNull(option, "option must not be null");
        service.setSchedulingPolicy(option.toCanonical());
    }

    public void setResourceSelectionPolicy(PolicyCatalog.ResourcePolicyOption option) {
        Objects.requireNonNull(option, "option must not be null");
        service.setResourceSelectionPolicy(option.toCanonical());
    }

    public void switchDomain(DomainProfile domainProfile, boolean loadSampleScenario) {
        service.switchDomain(domainProfile, loadSampleScenario);
    }

    public void loadActiveDomainSample() {
        service.loadActiveDomainSample();
    }

    public void saveWeightProfile(WeightProfile weightProfile) {
        service.saveWeightProfile(weightProfile);
    }

    public void saveStoredWeightProfile(StoredWeightProfile stored) {
        service.saveStoredWeightProfile(stored);
    }

    public StoredWeightProfile duplicateWeightProfile(
            StoredWeightProfile source,
            String copyId,
            String copyLabel) {
        return service.duplicateWeightProfile(source, copyId, copyLabel);
    }

    public StoredWeightProfile renameWeightProfile(
            StoredWeightProfile existing,
            String newId,
            String newLabel) {
        return service.renameWeightProfile(existing, newId, newLabel);
    }

    public void deleteWeightProfile(String profileId) {
        service.deleteWeightProfile(profileId);
    }

    public void applyWeightProfile(WeightProfile weightProfile, boolean activateAfasPolicy) {
        service.applyWeightProfile(weightProfile, activateAfasPolicy);
    }

    public void saveDomainConfiguration(DomainConfigRecord record) {
        service.saveDomainConfiguration(record);
    }

    public void resetDomainConfiguration(String domainId) {
        service.resetDomainConfiguration(domainId);
    }

    public Optional<DomainConfigRecord> getDomainConfigOverride(String domainId) {
        return service.getDomainConfigOverride(domainId);
    }

    public List<WeightProfile> getSavedWeightProfiles() {
        return service.getSavedWeightProfiles();
    }

    public List<StoredWeightProfile> getStoredWeightProfiles() {
        return service.getStoredWeightProfiles();
    }

    public void saveScenario(CustomScenario scenario) {
        service.saveScenario(scenario);
    }

    public CustomScenario duplicateScenario(CustomScenario source, String copyId, String copyName) {
        return service.duplicateScenario(source, copyId, copyName);
    }

    public void deleteScenario(String scenarioId) {
        service.deleteScenario(scenarioId);
    }

    public List<CustomScenario> getSavedScenarios() {
        return service.getSavedScenarios();
    }

    public ExperimentReport executeExperiment(
            ExperimentConfig config,
            SimulationWorkload workload,
            List<ExperimentRunner.PolicyEntry> policies,
            com.fairqueue.core.config.ResourceSelectionPolicy resourceSelectionPolicy,
            WeightProfile weightProfile,
            AtomicBoolean cancelFlag,
            BiConsumer<Double, String> progressCallback) {
        return service.executeExperiment(
                config, workload, policies, resourceSelectionPolicy, weightProfile, cancelFlag, progressCallback);
    }

    public void runExperimentAsync(
            Callable<ExperimentReport> work,
            Consumer<ExperimentReport> onSuccess,
            Consumer<Throwable> onError) {
        service.runExperimentAsync(work, onSuccess, onError);
    }

    public void saveExperimentReport(ExperimentReport report) {
        service.saveExperimentReport(report);
    }

    public void deleteExperimentReport(String experimentId) {
        service.deleteExperimentReport(experimentId);
    }

    public List<ExperimentReport> getSavedExperiments() {
        return service.getSavedExperiments();
    }

    public void exportReportCsv(ExperimentReport report, Path targetFile) throws IOException {
        service.exportReportCsv(report, targetFile);
    }

    public void exportReportPdf(ExperimentReport report, Path targetFile) throws IOException {
        service.exportReportPdf(report, targetFile);
    }

    public ParameterSweepReport executeParameterSweep(
            ParameterSweepConfig config,
            SimulationWorkload baseWorkload,
            List<ExperimentRunner.PolicyEntry> policies,
            com.fairqueue.core.config.ResourceSelectionPolicy resourceSelectionPolicy,
            boolean includeThroughputInPareto,
            AtomicBoolean cancelFlag,
            Consumer<ParameterSweepProgress> progressConsumer) {
        return service.executeParameterSweep(
                config, baseWorkload, policies, resourceSelectionPolicy, includeThroughputInPareto, cancelFlag, progressConsumer);
    }

    public void runParameterSweepAsync(
            Callable<ParameterSweepReport> work,
            Consumer<ParameterSweepReport> onSuccess,
            Consumer<Throwable> onError) {
        service.runParameterSweepAsync(work, onSuccess, onError);
    }

    public void saveResearchSweep(ParameterSweepReport sweepReport) {
        service.saveResearchSweep(sweepReport);
    }

    public void deleteResearchSweep(String sweepId) {
        service.deleteResearchSweep(sweepId);
    }

    public List<ParameterSweepReport> getSavedResearchSweeps() {
        return service.getSavedResearchSweeps();
    }

    public void exportResearchCsv(ParameterSweepReport report, Path targetFile) throws IOException {
        service.exportResearchCsv(report, targetFile);
    }

    public void exportResearchPdf(ParameterSweepReport report, Path targetFile) throws IOException {
        service.exportResearchPdf(report, targetFile);
    }

    public List<DomainProfile> listDomainProfiles() {
        return service.listDomainProfiles();
    }

    public Optional<DomainProfile> getActiveDomainProfile() {
        return service.getActiveDomainProfile();
    }

    public List<PolicyComparisonMetrics> runPolicyComparison(
            SimulationWorkload workload,
            List<PolicyComparisonTarget> targets) {
        return service.runPolicyComparison(workload, targets);
    }

    public void resetSession() {
        service.resetSession();
    }

    public void loadIllustrativeSample() {
        service.loadIllustrativeSample();
    }

    public <T> void runAsync(
            Callable<T> work,
            Consumer<T> onSuccess,
            Consumer<Throwable> onError) {
        service.runAsync(work, onSuccess, onError);
    }

    public void shutdown() {
        service.shutdown();
    }

    public QueueSnapshot getSnapshot() {
        return service.getSnapshot();
    }

    public OperationalMetrics getMetrics() {
        return service.getMetrics();
    }

    public OperationalMetrics calculateMetrics(QueueSnapshot snapshot) {
        return service.calculateMetrics(snapshot);
    }

    public double calculateAgingPreview(QueueRequest request, QueueSnapshot snapshot) {
        return service.calculateAgingPreview(request, snapshot);
    }

    public QueueProfile getProfile() {
        return service.getProfile();
    }

    public String getActivePolicyName() {
        return service.getActivePolicyName();
    }

    public List<String> getActivityLog() {
        return service.getActivityLog();
    }

    public String nextSuggestedRequestId() {
        return service.nextSuggestedRequestId();
    }

    public String nextSuggestedResourceId() {
        return service.nextSuggestedResourceId();
    }

    public static Set<String> parseCapabilities(String raw) {
        return FairQueueApplicationService.parseCapabilities(raw);
    }

    public QueueProfile resolveEffectiveQueueProfile(DomainProfile domainProfile) {
        return service.resolveEffectiveQueueProfile(domainProfile);
    }

    private static void dispatchToUiThread(Runnable action) {
        try {
            if (Platform.isFxApplicationThread()) {
                action.run();
            } else {
                Platform.runLater(action);
            }
        } catch (IllegalStateException fxNotStarted) {
            action.run();
        }
    }
}
