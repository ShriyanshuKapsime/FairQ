package com.fairqueue.app.service;

import com.fairqueue.app.domain.DomainProfileCatalog;
import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.ahp.PairwiseComparisonMatrix;
import com.fairqueue.core.ahp.WeightPresetCatalog;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.PriorityCalculator;
import com.fairqueue.core.algorithm.SchedulingPolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.config.ResourceSelectionPolicy;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.EngineEventListener;
import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.engine.OperationalMetricsCalculator;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRegistry;
import com.fairqueue.core.integration.DomainRequestSpec;
import com.fairqueue.core.integration.DomainResourceSpec;
import com.fairqueue.core.integration.DomainUrgencyResult;
import com.fairqueue.core.model.AllocationDecisionRecord;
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
import com.fairqueue.simulation.ScenarioValidationResult;
import com.fairqueue.simulation.ScenarioValidator;
import com.fairqueue.simulation.SimulationRequestSpec;
import com.fairqueue.simulation.SimulationWorkload;
import com.fairqueue.simulation.WorkloadComparisonRunner;
import com.fairqueue.simulation.persistence.AppSettingsRecord;
import com.fairqueue.simulation.persistence.DomainConfigRecord;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import com.fairqueue.simulation.persistence.StorageLoadResult;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import com.fairqueue.simulation.persistence.WeightProfileOrigin;
import com.fairqueue.simulation.report.CsvReportExporter;
import com.fairqueue.simulation.report.PdfReportExporter;
import com.fairqueue.simulation.report.ResearchCsvExporter;
import com.fairqueue.simulation.report.ResearchPdfExporter;
import com.fairqueue.simulation.sweep.ParameterSweepConfig;
import com.fairqueue.simulation.sweep.ParameterSweepProgress;
import com.fairqueue.simulation.sweep.ParameterSweepReport;
import com.fairqueue.simulation.sweep.ParameterSweepRunner;
import com.fairqueue.simulation.sweep.ParameterSweepValidator;
import com.fairqueue.simulation.sweep.SweepValidationResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * UI-agnostic application service coordinating {@link QueueEngine}, domain adapters, AHP calculations,
 * local persistence, simulations, controlled experiments, parameter sweeps, and report exporters.
 *
 * <p>Contains zero UI toolkit dependencies so both the REST API and legacy desktop UI share one
 * single source of truth.
 */
public final class FairQueueApplicationService {

    private static final DateTimeFormatter LOG_TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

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

    private final QueueEngine engine;
    private final FairQueueDataStore dataStore;
    private final DomainRegistry domainRegistry;
    private final Consumer<Runnable> eventDispatcher;
    private final OperationalMetricsCalculator metricsCalculator = new OperationalMetricsCalculator();
    private final AhpWeightCalculator ahpCalculator = new AhpWeightCalculator();
    private final PriorityCalculator priorityCalculator = new PriorityCalculator();
    private final ScenarioValidator scenarioValidator = new ScenarioValidator();
    private final ParameterSweepValidator sweepValidator = new ParameterSweepValidator();
    private final WorkloadComparisonRunner comparisonRunner = new WorkloadComparisonRunner();
    private final ExperimentRunner experimentRunner = new ExperimentRunner();
    private final ParameterSweepRunner parameterSweepRunner = new ParameterSweepRunner();
    private final CsvReportExporter csvExporter = new CsvReportExporter();
    private final PdfReportExporter pdfExporter = new PdfReportExporter();
    private final ResearchCsvExporter researchCsvExporter = new ResearchCsvExporter();
    private final ResearchPdfExporter researchPdfExporter = new ResearchPdfExporter();

    private final CopyOnWriteArrayList<SessionObserver> observers = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<String> activityLog = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<String> recoveryWarnings = new CopyOnWriteArrayList<>();
    private final List<StoredWeightProfile> storedWeightProfiles = new ArrayList<>();
    private final Map<String, DomainConfigRecord> domainConfigsById = new LinkedHashMap<>();
    private final List<CustomScenario> savedScenarios = new ArrayList<>();
    private final List<ExperimentReport> savedExperiments = new ArrayList<>();
    private final List<ParameterSweepReport> savedResearchSweeps = new ArrayList<>();
    private final ExecutorService workerExecutor;
    private final ExecutorService experimentExecutor;

    private AppSettingsRecord appSettings = AppSettingsRecord.defaults();
    private DomainProfile activeDomainProfile;
    private int requestCounter = 1;
    private int resourceCounter = 1;

    public FairQueueApplicationService() {
        this(defaultEngine(), new FairQueueDataStore(), Runnable::run);
    }

    public FairQueueApplicationService(QueueEngine engine) {
        this(engine, null, Runnable::run);
    }

    public FairQueueApplicationService(FairQueueDataStore dataStore) {
        this(defaultEngine(), dataStore, Runnable::run);
    }

    public FairQueueApplicationService(
            QueueEngine engine,
            FairQueueDataStore dataStore,
            Consumer<Runnable> eventDispatcher) {
        this.engine = Objects.requireNonNull(engine, "engine must not be null");
        this.dataStore = dataStore;
        this.eventDispatcher = Objects.requireNonNull(eventDispatcher, "eventDispatcher must not be null");
        this.domainRegistry = DomainProfileCatalog.createDefaultRegistry();
        for (WeightProfile preset : WeightPresetCatalog.listPresets()) {
            this.storedWeightProfiles.add(new StoredWeightProfile(preset, WeightProfileOrigin.BUILTIN_PRESET));
        }

        this.workerExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "fairqueue-engine-worker");
            thread.setDaemon(true);
            return thread;
        });
        this.experimentExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "fairqueue-experiment-worker");
            thread.setDaemon(true);
            return thread;
        });

        EngineEventListener listener = this::handleEngineUpdated;
        this.engine.addListener(listener);

        if (this.dataStore != null) {
            loadPersistedState();
        }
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

    private void loadPersistedState() {
        StorageLoadResult<StoredWeightProfile> loadedWeights = dataStore.profiles().loadAllWeightProfiles();
        for (StoredWeightProfile item : loadedWeights.items()) {
            storedWeightProfiles.removeIf(p -> p.profile().getProfileId().equals(item.profile().getProfileId()));
            storedWeightProfiles.add(item);
        }

        StorageLoadResult<DomainConfigRecord> loadedDomains = dataStore.profiles().loadAllDomainConfigs();
        for (DomainConfigRecord rec : loadedDomains.items()) {
            domainConfigsById.put(rec.domainId(), rec);
        }

        StorageLoadResult<CustomScenario> loadedScenarios = dataStore.scenarios().loadAll();
        savedScenarios.addAll(loadedScenarios.items());

        StorageLoadResult<ExperimentReport> loadedExperiments = dataStore.experiments().loadAll();
        savedExperiments.addAll(loadedExperiments.items());

        StorageLoadResult<ParameterSweepReport> loadedResearch = dataStore.research().loadAll();
        savedResearchSweeps.addAll(loadedResearch.items());

        StorageLoadResult<AppSettingsRecord> loadedSettings = dataStore.settings().load();
        if (!loadedSettings.items().isEmpty()) {
            this.appSettings = loadedSettings.items().getFirst();
        }
        loadedSettings.recoveryWarnings().forEach(this::recordRecoveryWarning);
        loadedWeights.recoveryWarnings().forEach(this::recordRecoveryWarning);
        loadedDomains.recoveryWarnings().forEach(this::recordRecoveryWarning);
        loadedScenarios.recoveryWarnings().forEach(this::recordRecoveryWarning);
        loadedExperiments.recoveryWarnings().forEach(this::recordRecoveryWarning);
        loadedResearch.recoveryWarnings().forEach(this::recordRecoveryWarning);

        restoreStartupDomainAndWeights();
    }

    private void restoreStartupDomainAndWeights() {
        String targetDomainId = appSettings.activeDomainId();
        DomainProfile targetDomain = null;
        if (targetDomainId != null && !targetDomainId.isBlank()) {
            targetDomain = domainRegistry.listAll().stream()
                    .filter(d -> d.getDomainId().equals(targetDomainId))
                    .findFirst()
                    .orElse(null);
            if (targetDomain == null) {
                recordRecoveryWarning("Recovery warning: Saved active domain '" + targetDomainId
                        + "' was not found; falling back to built-in domain.");
            }
        }
        if (targetDomain == null && !domainRegistry.listAll().isEmpty()) {
            targetDomain = domainRegistry.listAll().getFirst();
        }
        if (targetDomain == null) {
            return;
        }

        activeDomainProfile = targetDomain;
        QueueProfile effectiveProfile = resolveEffectiveQueueProfile(targetDomain);
        SchedulingPolicy effectivePolicy = resolveEffectiveSchedulingPolicy(targetDomain);

        String targetWeightId = appSettings.activeWeightProfileId();
        if (targetWeightId != null && !targetWeightId.isBlank()) {
            WeightProfile restoredWeight = storedWeightProfiles.stream()
                    .map(StoredWeightProfile::profile)
                    .filter(p -> p.getProfileId().equals(targetWeightId))
                    .findFirst()
                    .orElse(null);
            if (restoredWeight != null) {
                effectiveProfile = QueueProfile.builder(
                                effectiveProfile.getProfileId(),
                                effectiveProfile.getVersion(),
                                effectiveProfile.getDomainName())
                        .urgencyPolicy(effectiveProfile.getUrgencyPolicy())
                        .agingPolicyConfig(effectiveProfile.getAgingPolicyConfig())
                        .fairnessPolicyConfig(effectiveProfile.getFairnessPolicyConfig())
                        .weightProfile(restoredWeight)
                        .resourceSelectionPolicy(effectiveProfile.getResourceSelectionPolicy())
                        .tieBreakingPolicy(effectiveProfile.getTieBreakingPolicy())
                        .illustrativeDefault(restoredWeight.isIllustrativeDefault())
                        .build();
            } else {
                recordRecoveryWarning("Recovery warning: Saved active weight profile '" + targetWeightId
                        + "' is missing or deleted; fell back to '"
                        + effectiveProfile.getWeightProfile().getLabel() + "'.");
            }
        }

        engine.updateProfile(effectiveProfile);
        engine.setSchedulingPolicy(effectivePolicy);
        recordActivity("Restored active domain '" + targetDomain.getDomainName()
                + "' with weight profile '" + effectiveProfile.getWeightProfile().getLabel()
                + "' (clean operational queue).");
    }

    private void recordRecoveryWarning(String warning) {
        recoveryWarnings.add(warning);
        recordActivity(warning);
    }

    public List<String> getRecoveryWarnings() {
        return List.copyOf(recoveryWarnings);
    }

    public synchronized AppSettingsRecord getAppSettings() {
        return appSettings;
    }

    public void addObserver(SessionObserver observer) {
        Objects.requireNonNull(observer, "observer must not be null");
        observers.addIfAbsent(observer);
    }

    public void removeObserver(SessionObserver observer) {
        observers.remove(observer);
    }

    public QueueRequest registerRequest(
            String requestId,
            String category,
            String label,
            String rawCapabilities,
            double normalizedUrgency) {
        return registerRequest(requestId, category, label, parseCapabilities(rawCapabilities), normalizedUrgency);
    }

    public QueueRequest registerRequest(
            String requestId,
            String category,
            String label,
            Set<String> capabilities,
            double normalizedUrgency) {
        Set<String> normalizedCaps = normalizeCapabilities(capabilities);
        QueueRequest submission = QueueRequest.create(requestId, category, normalizedCaps, normalizedUrgency, label);
        QueueRequest created = engine.register(submission);
        recordActivity("Registered " + created.getRequestId() + " (" + created.getLabel()
                + ", urgency=" + String.format("%.2f", created.getNormalizedUrgency())
                + ", caps=" + created.getRequiredCapabilities() + ") as WAITING.");
        return created;
    }

    public QueueRequest registerRequest(
            String requestId,
            String category,
            String rawCapabilities,
            double normalizedUrgency) {
        return registerRequest(requestId, category, category, rawCapabilities, normalizedUrgency);
    }

    public ServiceResource registerResource(
            String resourceId,
            String displayName,
            String rawCapabilities) {
        return registerResource(resourceId, displayName, parseCapabilities(rawCapabilities));
    }

    public ServiceResource registerResource(
            String resourceId,
            String displayName,
            Set<String> capabilities) {
        Set<String> normalizedCaps = normalizeCapabilities(capabilities);
        ServiceResource resource = ServiceResource.create(resourceId, displayName, normalizedCaps);
        ServiceResource created = engine.registerResource(resource);
        recordActivity("Registered resource " + created.getResourceId()
                + " (" + created.getDisplayName() + ", caps=" + created.getCapabilities() + ").");
        return created;
    }

    public AllocationResult allocateNext() {
        AllocationResult result = engine.allocateNext();
        recordActivity(result.getExplanation());
        return result;
    }

    public QueueRequest startService(String requestId) {
        QueueRequest serving = engine.startService(requestId);
        recordActivity("Started service for " + serving.getRequestId()
                + " on " + serving.getAssignedResourceId().orElse("-") + " -> SERVING.");
        return serving;
    }

    public QueueRequest completeRequest(String requestId) {
        QueueRequest completed = engine.complete(requestId);
        recordActivity("Completed " + completed.getRequestId() + "; resource "
                + completed.getAssignedResourceId().orElse("-") + " released to AVAILABLE.");
        return completed;
    }

    public QueueRequest cancelRequest(String requestId) {
        QueueRequest cancelled = engine.cancel(requestId);
        recordActivity("Cancelled " + cancelled.getRequestId()
                + (cancelled.getAssignedResourceId().isPresent()
                ? " (released resource " + cancelled.getAssignedResourceId().get() + ")"
                : "")
                + ".");
        return cancelled;
    }

    public QueueRequest expireRequest(String requestId) {
        QueueRequest expired = engine.expire(requestId);
        recordActivity("Expired waiting request " + expired.getRequestId() + ".");
        return expired;
    }

    public ServiceResource setResourceStatus(String resourceId, ResourceStatus targetStatus) {
        ServiceResource updated = engine.setResourceStatus(resourceId, targetStatus);
        recordActivity("Resource " + updated.getResourceId() + " set to " + updated.getStatus() + ".");
        return updated;
    }

    public void setSchedulingPolicy(PolicyCatalog.SchedulingPolicyOption option) {
        Objects.requireNonNull(option, "option must not be null");
        SchedulingPolicy policy = option.createPolicy();
        engine.setSchedulingPolicy(policy);
        recordActivity("Switched active scheduling policy to " + policy.getName() + ".");
    }

    public void setResourceSelectionPolicy(PolicyCatalog.ResourcePolicyOption option) {
        Objects.requireNonNull(option, "option must not be null");
        ResourceSelectionPolicy policy = option.createPolicy();
        engine.setResourceSelectionPolicy(policy);
        recordActivity("Switched resource-selection strategy to " + policy.getName() + ".");
    }

    public synchronized void switchDomain(DomainProfile domainProfile, boolean loadSampleScenario) {
        Objects.requireNonNull(domainProfile, "domainProfile must not be null");
        engine.reset();
        requestCounter = 1;
        resourceCounter = 1;
        activeDomainProfile = domainProfile;

        QueueProfile effectiveQueueProfile = resolveEffectiveQueueProfile(domainProfile);
        SchedulingPolicy effectivePolicy = resolveEffectiveSchedulingPolicy(domainProfile);

        engine.updateProfile(effectiveQueueProfile);
        engine.setSchedulingPolicy(effectivePolicy);
        persistSettingsQuietly(domainProfile.getDomainId(), effectiveQueueProfile.getWeightProfile().getProfileId());
        recordActivity("Switched active domain to " + domainProfile.getDomainName()
                + " (engine reset to prevent cross-domain state leakage).");

        if (loadSampleScenario) {
            loadActiveDomainSample();
        }

        dispatchEvent(() -> {
            for (SessionObserver observer : observers) {
                observer.onDomainChanged(activeDomainProfile);
            }
        });
    }

    public synchronized void loadActiveDomainSample() {
        if (activeDomainProfile == null) {
            loadIllustrativeSample();
            return;
        }
        var adapter = activeDomainProfile.getAdapter();
        if (engine.getSnapshot().getResources().isEmpty()) {
            for (DomainResourceSpec resSpec : activeDomainProfile.getDefaultResources()) {
                engine.registerResource(adapter.toServiceResource(resSpec));
            }
        }
        for (DomainRequestSpec reqSpec : activeDomainProfile.getIllustrativeSampleRequests()) {
            String candidateId = reqSpec.requestId();
            boolean exists = engine.getSnapshot().getRequests().stream()
                    .anyMatch(r -> r.getRequestId().equals(candidateId));
            String finalId = exists ? nextSuggestedRequestId() : candidateId;
            engine.register(adapter.toQueueRequest(finalId, reqSpec));
        }
        recordActivity("Loaded illustrative sample scenario for " + activeDomainProfile.getDomainName()
                + " via " + adapter.getClass().getSimpleName() + ".");
    }

    public WeightProfile computeAhpProfile(
            String profileId,
            String version,
            String label,
            double urgencyVsAging,
            double urgencyVsFairnessDebt,
            double agingVsFairnessDebt,
            AhpWeightCalculator.CalculationMethod method,
            boolean illustrativeDefault) {
        PairwiseComparisonMatrix matrix = PairwiseComparisonMatrix.forThreeCriteria(
                urgencyVsAging, urgencyVsFairnessDebt, agingVsFairnessDebt);
        return ahpCalculator.buildThreeCriterionProfile(
                profileId,
                version,
                label,
                matrix,
                method,
                Instant.now(),
                illustrativeDefault);
    }

    public double calculateEducationalAfasScore(double u, double a, double f, double wU, double wA, double wF) {
        WeightProfile wp = WeightProfile.of(
                "educational-sandbox", "1.0", "Educational Sandbox",
                wU, wA, wF, Instant.now(), true);
        return priorityCalculator.calculateAfasScore(u, a, f, wp);
    }

    public synchronized void saveWeightProfile(WeightProfile weightProfile) {
        WeightProfileOrigin origin = weightProfile.getSourceMatrix().isPresent()
                ? WeightProfileOrigin.AHP_GENERATED
                : WeightProfileOrigin.USER_CUSTOM;
        saveStoredWeightProfile(new StoredWeightProfile(weightProfile, origin));
    }

    public synchronized void saveStoredWeightProfile(StoredWeightProfile stored) {
        Objects.requireNonNull(stored, "stored must not be null");
        storedWeightProfiles.removeIf(existing ->
                existing.profile().getProfileId().equals(stored.profile().getProfileId()));
        storedWeightProfiles.add(stored);
        if (dataStore != null) {
            try {
                dataStore.profiles().saveWeightProfile(stored);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to persist weight profile: " + ex.getMessage(), ex);
            }
        }
        recordActivity("Saved " + stored.origin() + " weight profile '" + stored.profile().getLabel() + "' ("
                + String.format("wU=%.3f, wA=%.3f, wF=%.3f",
                stored.profile().getUrgencyWeight(),
                stored.profile().getAgingWeight(),
                stored.profile().getFairnessDebtWeight())
                + ").");
        notifyProfileObservers();
    }

    public synchronized StoredWeightProfile duplicateWeightProfile(
            StoredWeightProfile source,
            String copyId,
            String copyLabel) {
        Objects.requireNonNull(source, "source must not be null");
        WeightProfile p = source.profile();
        WeightProfileOrigin origin = source.origin() == WeightProfileOrigin.BUILTIN_PRESET
                ? WeightProfileOrigin.USER_CUSTOM
                : source.origin();
        WeightProfile copy = cloneWeightProfile(p, copyId, "1.0-copy", copyLabel);
        StoredWeightProfile storedCopy = new StoredWeightProfile(copy, origin);
        saveStoredWeightProfile(storedCopy);
        return storedCopy;
    }

    public synchronized StoredWeightProfile renameWeightProfile(
            StoredWeightProfile existing,
            String newId,
            String newLabel) {
        Objects.requireNonNull(existing, "existing must not be null");
        if (existing.origin() == WeightProfileOrigin.BUILTIN_PRESET) {
            throw new IllegalArgumentException("Built-in presets cannot be renamed; duplicate instead.");
        }
        String oldId = existing.profile().getProfileId();
        WeightProfile updated = cloneWeightProfile(
                existing.profile(), newId, existing.profile().getVersion(), newLabel);
        StoredWeightProfile storedUpdated = new StoredWeightProfile(updated, existing.origin());
        storedWeightProfiles.removeIf(s -> s.profile().getProfileId().equals(oldId));
        if (dataStore != null) {
            try {
                dataStore.profiles().deleteWeightProfile(oldId);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to remove old weight profile file: " + ex.getMessage(), ex);
            }
        }
        saveStoredWeightProfile(storedUpdated);
        return storedUpdated;
    }

    public synchronized void deleteWeightProfile(String profileId) {
        StoredWeightProfile target = storedWeightProfiles.stream()
                .filter(s -> s.profile().getProfileId().equals(profileId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown weight profile: " + profileId));
        if (target.origin() == WeightProfileOrigin.BUILTIN_PRESET) {
            throw new IllegalArgumentException("Built-in presets cannot be deleted.");
        }
        storedWeightProfiles.remove(target);
        if (dataStore != null) {
            try {
                dataStore.profiles().deleteWeightProfile(profileId);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to delete weight profile file: " + ex.getMessage(), ex);
            }
        }
        recordActivity("Deleted weight profile '" + target.profile().getLabel() + "'.");
        notifyProfileObservers();
    }

    public synchronized Optional<StoredWeightProfile> findStoredWeightProfile(String profileId) {
        return storedWeightProfiles.stream()
                .filter(s -> s.profile().getProfileId().equals(profileId))
                .findFirst();
    }

    public synchronized void applyWeightProfile(WeightProfile weightProfile, boolean activateAfasPolicy) {
        Objects.requireNonNull(weightProfile, "weightProfile must not be null");
        QueueProfile current = engine.getProfile();
        QueueProfile updated = QueueProfile.builder(
                        current.getProfileId(),
                        current.getVersion(),
                        current.getDomainName())
                .urgencyPolicy(current.getUrgencyPolicy())
                .agingPolicyConfig(current.getAgingPolicyConfig())
                .fairnessPolicyConfig(current.getFairnessPolicyConfig())
                .weightProfile(weightProfile)
                .resourceSelectionPolicy(current.getResourceSelectionPolicy())
                .tieBreakingPolicy(current.getTieBreakingPolicy())
                .illustrativeDefault(weightProfile.isIllustrativeDefault())
                .build();
        engine.updateProfile(updated);
        if (activateAfasPolicy) {
            engine.setSchedulingPolicy(new FairQueuePolicy());
        }
        persistSettingsQuietly(
                activeDomainProfile != null ? activeDomainProfile.getDomainId() : appSettings.activeDomainId(),
                weightProfile.getProfileId());
        recordActivity("Applied weight profile '" + weightProfile.getLabel() + "' to active QueueProfile"
                + (activateAfasPolicy ? " with FairQueue AFAS active." : "."));
    }

    public synchronized void saveDomainConfiguration(DomainConfigRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        domainConfigsById.put(record.domainId(), record);
        if (dataStore != null) {
            try {
                dataStore.profiles().saveDomainConfig(record);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to save domain config: " + ex.getMessage(), ex);
            }
        }
        if (activeDomainProfile != null && activeDomainProfile.getDomainId().equals(record.domainId())) {
            QueueProfile effective = resolveEffectiveQueueProfile(activeDomainProfile);
            engine.updateProfile(effective);
            engine.setSchedulingPolicy(resolveEffectiveSchedulingPolicy(activeDomainProfile));
            persistSettingsQuietly(record.domainId(), effective.getWeightProfile().getProfileId());
        }
        recordActivity("Saved persistent configuration for domain '" + record.domainId()
                + "' (aging=" + record.agingSaturationSeconds() + "s, Dmax=" + record.maxDebt() + ").");
    }

    public synchronized void resetDomainConfiguration(String domainId) {
        Objects.requireNonNull(domainId, "domainId must not be null");
        domainConfigsById.remove(domainId);
        if (dataStore != null) {
            try {
                dataStore.profiles().deleteDomainConfig(domainId);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to delete domain config: " + ex.getMessage(), ex);
            }
        }
        DomainProfile target = domainRegistry.listAll().stream()
                .filter(d -> d.getDomainId().equals(domainId))
                .findFirst()
                .orElse(null);
        if (target != null && activeDomainProfile != null && activeDomainProfile.getDomainId().equals(domainId)) {
            engine.updateProfile(target.getQueueProfile());
            engine.setSchedulingPolicy(target.getDefaultSchedulingPolicy());
            persistSettingsQuietly(domainId, target.getQueueProfile().getWeightProfile().getProfileId());
        }
        recordActivity("Reset domain '" + domainId + "' parameters to built-in defaults.");
        if (target != null) {
            dispatchEvent(() -> {
                for (SessionObserver observer : observers) {
                    observer.onDomainChanged(target);
                }
            });
        }
    }

    public synchronized Optional<DomainConfigRecord> getDomainConfigOverride(String domainId) {
        return Optional.ofNullable(domainConfigsById.get(domainId));
    }

    public synchronized List<WeightProfile> getSavedWeightProfiles() {
        return storedWeightProfiles.stream().map(StoredWeightProfile::profile).toList();
    }

    public synchronized List<StoredWeightProfile> getStoredWeightProfiles() {
        return List.copyOf(storedWeightProfiles);
    }

    public ScenarioValidationResult validateScenario(CustomScenario scenario, DomainProfile domainProfile) {
        return scenarioValidator.validate(scenario, domainProfile);
    }

    public DomainUrgencyResult previewDomainUrgency(DomainProfile domainProfile, String priorityTier) {
        return domainProfile.getAdapter().evaluateUrgency(new DomainRequestSpec(
                "PREVIEW", "Preview", priorityTier, priorityTier, Set.of("GENERAL"), 0, 60));
    }

    public synchronized void saveScenario(CustomScenario scenario) {
        Objects.requireNonNull(scenario, "scenario must not be null");
        savedScenarios.removeIf(existing -> existing.scenarioId().equals(scenario.scenarioId()));
        savedScenarios.add(scenario);
        if (dataStore != null) {
            try {
                dataStore.scenarios().save(scenario);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to persist scenario: " + ex.getMessage(), ex);
            }
        }
        recordActivity("Saved custom scenario '" + scenario.name() + "' (" + scenario.requests().size()
                + " requests, " + scenario.resources().size() + " resources).");
        notifyScenarioObservers();
    }

    public synchronized CustomScenario duplicateScenario(CustomScenario source, String copyId, String copyName) {
        CustomScenario copy = new CustomScenario(
                copyId,
                copyName,
                source.description(),
                source.domainId(),
                source.resources(),
                source.requests(),
                Instant.now(),
                Instant.now());
        saveScenario(copy);
        return copy;
    }

    public synchronized void deleteScenario(String scenarioId) {
        boolean removed = savedScenarios.removeIf(s -> s.scenarioId().equals(scenarioId));
        if (!removed) {
            throw new IllegalArgumentException("Unknown scenario ID: " + scenarioId);
        }
        if (dataStore != null) {
            try {
                dataStore.scenarios().delete(scenarioId);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to delete scenario: " + ex.getMessage(), ex);
            }
        }
        recordActivity("Deleted scenario '" + scenarioId + "'.");
        notifyScenarioObservers();
    }

    public synchronized List<CustomScenario> getSavedScenarios() {
        return List.copyOf(savedScenarios);
    }

    public synchronized Optional<CustomScenario> findScenarioById(String scenarioId) {
        return savedScenarios.stream().filter(s -> s.scenarioId().equals(scenarioId)).findFirst();
    }

    public ExperimentReport executeExperiment(
            ExperimentConfig config,
            SimulationWorkload workload,
            List<ExperimentRunner.PolicyEntry> policies,
            ResourceSelectionPolicy resourceSelectionPolicy,
            WeightProfile weightProfile,
            AtomicBoolean cancelFlag,
            BiConsumer<Double, String> progressCallback) {
        return experimentRunner.execute(
                config,
                workload,
                policies,
                resourceSelectionPolicy,
                weightProfile,
                cancelFlag,
                progressCallback);
    }

    public void runExperimentAsync(
            Callable<ExperimentReport> work,
            Consumer<ExperimentReport> onSuccess,
            Consumer<Throwable> onError) {
        experimentExecutor.submit(() -> {
            try {
                ExperimentReport report = work.call();
                if (onSuccess != null) {
                    dispatchEvent(() -> onSuccess.accept(report));
                }
            } catch (Throwable ex) {
                if (onError != null) {
                    dispatchEvent(() -> onError.accept(ex));
                }
            }
        });
    }

    public synchronized void saveExperimentReport(ExperimentReport report) {
        Objects.requireNonNull(report, "report must not be null");
        savedExperiments.removeIf(r -> r.experimentId().equals(report.experimentId()));
        savedExperiments.add(0, report);
        if (dataStore != null) {
            try {
                dataStore.experiments().save(report);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to persist experiment report: " + ex.getMessage(), ex);
            }
        }
        recordActivity("Saved experiment report '" + report.experimentName() + "'.");
        notifyExperimentObservers();
    }

    public synchronized void deleteExperimentReport(String experimentId) {
        boolean removed = savedExperiments.removeIf(r -> r.experimentId().equals(experimentId));
        if (!removed) {
            throw new IllegalArgumentException("Unknown experiment ID: " + experimentId);
        }
        if (dataStore != null) {
            try {
                dataStore.experiments().delete(experimentId);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to delete experiment report: " + ex.getMessage(), ex);
            }
        }
        notifyExperimentObservers();
    }

    public synchronized List<ExperimentReport> getSavedExperiments() {
        return List.copyOf(savedExperiments);
    }

    public synchronized Optional<ExperimentReport> findExperimentById(String experimentId) {
        return savedExperiments.stream().filter(r -> r.experimentId().equals(experimentId)).findFirst();
    }

    public void exportReportCsv(ExperimentReport report, Path targetFile) throws IOException {
        csvExporter.exportToFile(report, targetFile);
        recordActivity("Exported CSV experiment report to " + targetFile.getFileName() + ".");
    }

    public void exportReportPdf(ExperimentReport report, Path targetFile) throws IOException {
        pdfExporter.exportToFile(report, targetFile);
        recordActivity("Exported PDF experiment report to " + targetFile.getFileName() + ".");
    }

    public byte[] exportReportCsvBytes(ExperimentReport report) {
        return csvExporter.toCsv(report).getBytes(StandardCharsets.UTF_8);
    }

    public byte[] exportReportPdfBytes(ExperimentReport report) {
        return pdfExporter.toPdfBytes(report);
    }

    public SweepValidationResult validateParameterSweep(ParameterSweepConfig config, int baseResourceCount) {
        return sweepValidator.validateAndExpand(config, baseResourceCount);
    }

    public ParameterSweepReport executeParameterSweep(
            ParameterSweepConfig config,
            SimulationWorkload baseWorkload,
            List<ExperimentRunner.PolicyEntry> policies,
            ResourceSelectionPolicy resourceSelectionPolicy,
            boolean includeThroughputInPareto,
            AtomicBoolean cancelFlag,
            Consumer<ParameterSweepProgress> progressConsumer) {
        return parameterSweepRunner.execute(
                config,
                baseWorkload,
                policies,
                resourceSelectionPolicy,
                includeThroughputInPareto,
                cancelFlag,
                progressConsumer);
    }

    public void runParameterSweepAsync(
            Callable<ParameterSweepReport> work,
            Consumer<ParameterSweepReport> onSuccess,
            Consumer<Throwable> onError) {
        experimentExecutor.submit(() -> {
            try {
                ParameterSweepReport report = work.call();
                if (onSuccess != null) {
                    dispatchEvent(() -> onSuccess.accept(report));
                }
            } catch (Throwable ex) {
                if (onError != null) {
                    dispatchEvent(() -> onError.accept(ex));
                }
            }
        });
    }

    public synchronized void saveResearchSweep(ParameterSweepReport sweepReport) {
        Objects.requireNonNull(sweepReport, "sweepReport must not be null");
        savedResearchSweeps.removeIf(r -> r.sweepId().equals(sweepReport.sweepId()));
        savedResearchSweeps.add(0, sweepReport);
        if (dataStore != null) {
            try {
                dataStore.research().save(sweepReport);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to persist research sweep report: " + ex.getMessage(), ex);
            }
        }
        recordActivity("Saved research sweep '" + sweepReport.sweepName() + "' ("
                + sweepReport.combinationResults().size() + " combinations).");
        notifyResearchSweepObservers();
    }

    public synchronized void deleteResearchSweep(String sweepId) {
        boolean removed = savedResearchSweeps.removeIf(r -> r.sweepId().equals(sweepId));
        if (!removed) {
            throw new IllegalArgumentException("Unknown research sweep ID: " + sweepId);
        }
        if (dataStore != null) {
            try {
                dataStore.research().delete(sweepId);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to delete research sweep report: " + ex.getMessage(), ex);
            }
        }
        notifyResearchSweepObservers();
    }

    public synchronized List<ParameterSweepReport> getSavedResearchSweeps() {
        return List.copyOf(savedResearchSweeps);
    }

    public synchronized Optional<ParameterSweepReport> findResearchSweepById(String sweepId) {
        return savedResearchSweeps.stream().filter(r -> r.sweepId().equals(sweepId)).findFirst();
    }

    public void exportResearchCsv(ParameterSweepReport report, Path targetFile) throws IOException {
        researchCsvExporter.exportToFile(report, targetFile);
        recordActivity("Exported CSV research sweep report to " + targetFile.getFileName() + ".");
    }

    public void exportResearchPdf(ParameterSweepReport report, Path targetFile) throws IOException {
        researchPdfExporter.exportToFile(report, targetFile);
        recordActivity("Exported PDF research sweep report to " + targetFile.getFileName() + ".");
    }

    public byte[] exportResearchCsvBytes(ParameterSweepReport report) {
        return researchCsvExporter.toCsv(report).getBytes(StandardCharsets.UTF_8);
    }

    public byte[] exportResearchPdfBytes(ParameterSweepReport report) {
        return researchPdfExporter.toPdfBytes(report);
    }

    public List<DomainProfile> listDomainProfiles() {
        return domainRegistry.listAll();
    }

    public Optional<DomainProfile> findDomainProfile(String domainId) {
        return domainRegistry.findById(domainId);
    }

    public synchronized Optional<DomainProfile> getActiveDomainProfile() {
        return Optional.ofNullable(activeDomainProfile);
    }

    public List<PolicyComparisonMetrics> runPolicyComparison(
            SimulationWorkload workload,
            List<PolicyComparisonTarget> targets) {
        return comparisonRunner.comparePolicies(workload, targets);
    }

    public static SimulationWorkload createContentionStressWorkload() {
        QueueProfile profile = QueueProfile.builder(
                        "contention-stress-illustrative",
                        "1.0.0-illustrative",
                        "Shared Contention Benchmark (Illustrative)")
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofSeconds(180), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(4, 1, true))
                .resourceSelectionPolicy(new CapabilitySpecificityFirstPolicy())
                .illustrativeDefault(true)
                .build();

        List<ServiceResource> resources = List.of(
                ServiceResource.create("R-GEN-1", "Shared Counter 1", Set.of("GENERAL")),
                ServiceResource.create("R-SPEC-1", "Specialist & General Counter 2", Set.of("GENERAL", "SPECIALIST"))
        );

        List<SimulationRequestSpec> requests = List.of(
                new SimulationRequestSpec("SIM-01", "Low Priority Early A", "Routine", Set.of("GENERAL"), 0.15, 0, 90),
                new SimulationRequestSpec("SIM-02", "High Priority Intake A", "Urgent", Set.of("GENERAL"), 0.90, 5, 80),
                new SimulationRequestSpec("SIM-03", "Low Priority Early B", "Routine", Set.of("GENERAL"), 0.20, 10, 75),
                new SimulationRequestSpec("SIM-04", "High Priority Intake B", "Urgent", Set.of("GENERAL"), 0.92, 15, 85),
                new SimulationRequestSpec("SIM-05", "Specialist Case A", "Specialist", Set.of("SPECIALIST"), 0.70, 20, 100),
                new SimulationRequestSpec("SIM-06", "High Priority Intake C", "Urgent", Set.of("GENERAL"), 0.88, 30, 80),
                new SimulationRequestSpec("SIM-07", "Medium Request A", "Standard", Set.of("GENERAL"), 0.50, 40, 70),
                new SimulationRequestSpec("SIM-08", "High Priority Intake D", "Urgent", Set.of("GENERAL"), 0.95, 50, 90),
                new SimulationRequestSpec("SIM-09", "Specialist Case B", "Specialist", Set.of("SPECIALIST"), 0.65, 65, 95),
                new SimulationRequestSpec("SIM-10", "Low Priority Late", "Routine", Set.of("GENERAL"), 0.10, 80, 60)
        );

        return new SimulationWorkload(
                "contention-stress",
                "Contention Stress Workload (Illustrative)",
                "10 mixed-urgency requests competing across 2 shared resources to reveal bypass, aging, and debt differences.",
                profile,
                resources,
                requests
        );
    }

    public synchronized void resetSession() {
        engine.reset();
        requestCounter = 1;
        resourceCounter = 1;
        recordActivity("Reset operational state (cleared requests, resources, decisions, and timeline).");
    }

    public synchronized void loadIllustrativeSample() {
        if (activeDomainProfile != null) {
            loadActiveDomainSample();
            return;
        }
        if (engine.getSnapshot().getResources().isEmpty()) {
            registerResource(nextSuggestedResourceId(), "General Desk A (Illustrative)", "GENERAL");
            registerResource(nextSuggestedResourceId(), "Billing & General Desk B (Illustrative)", "GENERAL, BILLING");
            registerResource(nextSuggestedResourceId(), "Specialist Desk C (Illustrative)", "GENERAL, SPECIALIST");
        }
        registerRequest(nextSuggestedRequestId(), "Routine", "Routine Filing (Illustrative)", "GENERAL", 0.20);
        registerRequest(nextSuggestedRequestId(), "Urgent", "Priority Escalation (Illustrative)", "GENERAL", 0.90);
        registerRequest(nextSuggestedRequestId(), "Billing", "Fee Reconciliation (Illustrative)", "BILLING", 0.55);
        registerRequest(nextSuggestedRequestId(), "Routine", "Standard Check-In (Illustrative)", "GENERAL", 0.15);
        registerRequest(nextSuggestedRequestId(), "Specialist", "Specialist Review (Illustrative)", "SPECIALIST", 0.80);
        registerRequest(nextSuggestedRequestId(), "Restricted", "Audit Verification (Illustrative)", "AUDIT", 0.95);
    }

    public <T> void runAsync(
            Callable<T> work,
            Consumer<T> onSuccess,
            Consumer<Throwable> onError) {
        workerExecutor.submit(() -> {
            try {
                T result = work.call();
                if (onSuccess != null) {
                    dispatchEvent(() -> onSuccess.accept(result));
                }
            } catch (Throwable ex) {
                if (onError != null) {
                    dispatchEvent(() -> onError.accept(ex));
                }
            }
        });
    }

    public void shutdown() {
        workerExecutor.shutdownNow();
        experimentExecutor.shutdownNow();
    }

    public QueueSnapshot getSnapshot() {
        return engine.getSnapshot();
    }

    public Optional<AllocationDecisionRecord> getDecisionByOpportunity(long opportunityNumber) {
        return engine.getSnapshot().getDecisionHistory().stream()
                .filter(d -> d.getOpportunityNumber() == opportunityNumber)
                .findFirst();
    }

    public OperationalMetrics getMetrics() {
        return metricsCalculator.calculate(engine.getSnapshot());
    }

    public OperationalMetrics calculateMetrics(QueueSnapshot snapshot) {
        return metricsCalculator.calculate(snapshot);
    }

    public double calculateAgingPreview(QueueRequest request, QueueSnapshot snapshot) {
        return metricsCalculator.calculateAgingPreview(request, snapshot.getCapturedAt(), engine.getProfile());
    }

    public QueueProfile getProfile() {
        return engine.getProfile();
    }

    public String getActivePolicyName() {
        return engine.getSchedulingPolicy().getName();
    }

    public List<String> getActivityLog() {
        return List.copyOf(activityLog);
    }

    public synchronized String nextSuggestedRequestId() {
        QueueSnapshot snapshot = engine.getSnapshot();
        while (true) {
            String candidate = String.format("REQ-%03d", requestCounter++);
            boolean exists = snapshot.getRequests().stream().anyMatch(r -> r.getRequestId().equals(candidate));
            if (!exists) {
                return candidate;
            }
        }
    }

    public synchronized String peekSuggestedRequestId() {
        QueueSnapshot snapshot = engine.getSnapshot();
        int probe = requestCounter;
        while (true) {
            String candidate = String.format("REQ-%03d", probe++);
            boolean exists = snapshot.getRequests().stream().anyMatch(r -> r.getRequestId().equals(candidate));
            if (!exists) {
                return candidate;
            }
        }
    }

    public synchronized String nextSuggestedResourceId() {
        QueueSnapshot snapshot = engine.getSnapshot();
        while (true) {
            String candidate = String.format("RES-%02d", resourceCounter++);
            boolean exists = snapshot.getResources().stream().anyMatch(r -> r.getResourceId().equals(candidate));
            if (!exists) {
                return candidate;
            }
        }
    }

    public synchronized String peekSuggestedResourceId() {
        QueueSnapshot snapshot = engine.getSnapshot();
        int probe = resourceCounter;
        while (true) {
            String candidate = String.format("RES-%02d", probe++);
            boolean exists = snapshot.getResources().stream().anyMatch(r -> r.getResourceId().equals(candidate));
            if (!exists) {
                return candidate;
            }
        }
    }

    public static Set<String> parseCapabilities(String raw) {
        Set<String> result = new LinkedHashSet<>();
        if (raw == null || raw.isBlank()) {
            return result;
        }
        String[] tokens = raw.split(",");
        for (String token : tokens) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed.toUpperCase());
            }
        }
        return result;
    }

    private static Set<String> normalizeCapabilities(Set<String> capabilities) {
        Set<String> normalized = new LinkedHashSet<>();
        if (capabilities != null) {
            for (String cap : capabilities) {
                if (cap != null && !cap.isBlank()) {
                    normalized.add(cap.trim().toUpperCase());
                }
            }
        }
        return normalized;
    }

    public synchronized QueueProfile resolveEffectiveQueueProfile(DomainProfile domainProfile) {
        QueueProfile base = domainProfile.getQueueProfile();
        DomainConfigRecord override = domainConfigsById.get(domainProfile.getDomainId());
        if (override == null) {
            return base;
        }
        WeightProfile resolvedWeight = storedWeightProfiles.stream()
                .map(StoredWeightProfile::profile)
                .filter(w -> w.getProfileId().equals(override.weightProfileId()))
                .findFirst()
                .orElse(null);
        if (resolvedWeight == null) {
            recordRecoveryWarning("Recovery warning: Weight profile '" + override.weightProfileId()
                    + "' configured for domain '" + domainProfile.getDomainId()
                    + "' was missing; fell back to built-in weights '"
                    + base.getWeightProfile().getLabel() + "'.");
            resolvedWeight = base.getWeightProfile();
        }

        ResourceSelectionPolicy resolvedResourcePolicy = PolicyCatalog.ResourcePolicyOption
                .fromPolicyName(override.defaultResourcePolicyId())
                .map(PolicyCatalog.ResourcePolicyOption::createPolicy)
                .orElse(null);
        if (resolvedResourcePolicy == null) {
            recordRecoveryWarning("Recovery warning: Resource strategy '" + override.defaultResourcePolicyId()
                    + "' configured for domain '" + domainProfile.getDomainId()
                    + "' was invalid; fell back to built-in strategy.");
            resolvedResourcePolicy = base.getResourceSelectionPolicy();
        }

        return QueueProfile.builder(base.getProfileId(), base.getVersion(), base.getDomainName())
                .urgencyPolicy(base.getUrgencyPolicy())
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofSeconds(override.agingSaturationSeconds()), false))
                .fairnessPolicyConfig(new FairnessPolicyConfig(override.maxDebt(), override.debtIncrementStep(), false))
                .weightProfile(resolvedWeight)
                .resourceSelectionPolicy(resolvedResourcePolicy)
                .tieBreakingPolicy(base.getTieBreakingPolicy())
                .illustrativeDefault(false)
                .build();
    }

    private SchedulingPolicy resolveEffectiveSchedulingPolicy(DomainProfile domainProfile) {
        DomainConfigRecord override = domainConfigsById.get(domainProfile.getDomainId());
        if (override == null) {
            return domainProfile.getDefaultSchedulingPolicy();
        }
        return PolicyCatalog.SchedulingPolicyOption
                .fromPolicyName(override.defaultSchedulingPolicyId())
                .map(PolicyCatalog.SchedulingPolicyOption::createPolicy)
                .orElse(domainProfile.getDefaultSchedulingPolicy());
    }

    private void persistSettingsQuietly(String domainId, String weightProfileId) {
        if (dataStore == null) {
            return;
        }
        appSettings = new AppSettingsRecord(
                domainId,
                weightProfileId,
                engine.getProfile().getAgingPolicyConfig().getAgingSaturationTime().toSeconds(),
                engine.getProfile().getFairnessPolicyConfig().getMaxDebt());
        try {
            dataStore.settings().save(appSettings);
        } catch (IOException ignored) {
            // Non-fatal settings preference save
        }
    }

    private static WeightProfile cloneWeightProfile(
            WeightProfile source,
            String id,
            String version,
            String label) {
        if (source.getSourceMatrix().isPresent()
                && source.getCalculationMethod().isPresent()
                && source.getConsistencyReport().isPresent()) {
            return WeightProfile.fromAhp(
                    id,
                    version,
                    label,
                    source.getUrgencyWeight(),
                    source.getAgingWeight(),
                    source.getFairnessDebtWeight(),
                    source.getSourceMatrix().get(),
                    source.getCalculationMethod().get(),
                    source.getConsistencyReport().get(),
                    Instant.now(),
                    source.isIllustrativeDefault());
        }
        return WeightProfile.of(
                id,
                version,
                label,
                source.getUrgencyWeight(),
                source.getAgingWeight(),
                source.getFairnessDebtWeight(),
                Instant.now(),
                source.isIllustrativeDefault());
    }

    private void notifyProfileObservers() {
        List<WeightProfile> profiles = getSavedWeightProfiles();
        List<StoredWeightProfile> stored = getStoredWeightProfiles();
        dispatchEvent(() -> {
            for (SessionObserver observer : observers) {
                observer.onWeightProfilesChanged(profiles);
                observer.onStoredProfilesChanged(stored);
            }
        });
    }

    private void notifyScenarioObservers() {
        List<CustomScenario> snapshot = getSavedScenarios();
        dispatchEvent(() -> {
            for (SessionObserver observer : observers) {
                observer.onScenariosChanged(snapshot);
            }
        });
    }

    private void notifyExperimentObservers() {
        List<ExperimentReport> snapshot = getSavedExperiments();
        dispatchEvent(() -> {
            for (SessionObserver observer : observers) {
                observer.onExperimentsChanged(snapshot);
            }
        });
    }

    private void notifyResearchSweepObservers() {
        List<ParameterSweepReport> snapshot = getSavedResearchSweeps();
        dispatchEvent(() -> {
            for (SessionObserver observer : observers) {
                observer.onResearchSweepsChanged(snapshot);
            }
        });
    }

    private void handleEngineUpdated(QueueSnapshot snapshot) {
        OperationalMetrics metrics = metricsCalculator.calculate(snapshot);
        dispatchEvent(() -> {
            for (SessionObserver observer : observers) {
                observer.onSnapshotUpdated(snapshot, metrics);
            }
        });
    }

    private void recordActivity(String message) {
        String stamped = "[" + LOG_TIME_FORMAT.format(engine.getSnapshot().getCapturedAt()) + "] " + message;
        activityLog.add(0, stamped);
        dispatchEvent(() -> {
            for (SessionObserver observer : observers) {
                observer.onActivityEvent(stamped);
            }
        });
    }

    private void dispatchEvent(Runnable action) {
        eventDispatcher.accept(action);
    }
}
