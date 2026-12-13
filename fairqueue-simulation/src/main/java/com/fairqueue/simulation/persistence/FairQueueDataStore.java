package com.fairqueue.simulation.persistence;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Unified local persistence facade organizing {@code profiles/}, {@code scenarios/},
 * {@code experiments/}, and {@code settings/} under a single data root.
 */
public final class FairQueueDataStore {

    private final Path dataRoot;
    private final ProfileStorage profileStorage;
    private final ScenarioStorage scenarioStorage;
    private final ExperimentStorage experimentStorage;
    private final SettingsStorage settingsStorage;
    private final ParameterSweepStorage parameterSweepStorage;

    public FairQueueDataStore() {
        this(AtomicFileStore.resolveDefaultDataRoot());
    }

    public FairQueueDataStore(Path dataRoot) {
        this.dataRoot = Objects.requireNonNull(dataRoot, "dataRoot must not be null");
        this.profileStorage = new ProfileStorage(dataRoot);
        this.scenarioStorage = new ScenarioStorage(dataRoot);
        this.experimentStorage = new ExperimentStorage(dataRoot);
        this.settingsStorage = new SettingsStorage(dataRoot);
        this.parameterSweepStorage = new ParameterSweepStorage(dataRoot);
    }

    public Path getDataRoot() {
        return dataRoot;
    }

    public ProfileStorage profiles() {
        return profileStorage;
    }

    public ScenarioStorage scenarios() {
        return scenarioStorage;
    }

    public ExperimentStorage experiments() {
        return experimentStorage;
    }

    public SettingsStorage settings() {
        return settingsStorage;
    }

    public ParameterSweepStorage research() {
        return parameterSweepStorage;
    }
}
