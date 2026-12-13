package com.fairqueue.demo.controller;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.config.ResourceSelectionPolicy;
import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.demo.state.PolicyCatalog;
import com.fairqueue.demo.view.FormattingHelper;
import com.fairqueue.simulation.CustomScenario;
import com.fairqueue.simulation.ExperimentConfig;
import com.fairqueue.simulation.ExperimentMode;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.ExperimentRunner;
import com.fairqueue.simulation.PolicyExperimentMetrics;
import com.fairqueue.simulation.PolicyRepetitionMetrics;
import com.fairqueue.simulation.ResourceAnalytics;
import com.fairqueue.simulation.SimulationWorkload;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Controller for the Advanced Experiment Lab workspace supporting deterministic and seeded
 * stochastic execution modes, threshold configuration, aggregate statistics, and repetition inspection.
 */
public final class ExperimentLabController implements ApplicationSession.SessionObserver {

    public sealed interface ScenarioChoice permits DomainSampleChoice, CustomScenarioChoice {
        String displayLabel();
    }

    public record DomainSampleChoice(DomainProfile domain) implements ScenarioChoice {
        @Override
        public String displayLabel() {
            return "Domain Sample: " + domain.getDomainName();
        }
    }

    public record CustomScenarioChoice(CustomScenario scenario) implements ScenarioChoice {
        @Override
        public String displayLabel() {
            return "Custom: " + scenario.name() + " (" + scenario.requests().size() + " reqs)";
        }
    }

    private ApplicationSession session;
    private Consumer<String> statusNotifier;
    private AtomicBoolean activeCancelFlag;
    private ExperimentReport latestReport;

    private final ObservableList<PolicyExperimentMetrics> metricRows = FXCollections.observableArrayList();
    private final ObservableList<PolicyRepetitionMetrics> repetitionRows = FXCollections.observableArrayList();
    private final ObservableList<ResourceAnalytics> resourceRows = FXCollections.observableArrayList();
    private final ObservableList<ExperimentReport> savedReports = FXCollections.observableArrayList();

    @FXML private TextField experimentNameField;
    @FXML private ComboBox<DomainProfile> domainCombo;
    @FXML private ComboBox<ScenarioChoice> scenarioCombo;
    @FXML private ComboBox<StoredWeightProfile> weightProfileCombo;
    @FXML private ComboBox<ExperimentMode> modeCombo;
    @FXML private ComboBox<PolicyCatalog.ResourcePolicyOption> resourceStrategyCombo;
    @FXML private TextField agingSaturationField;
    @FXML private TextField maxDebtField;
    @FXML private TextField urgentThresholdField;
    @FXML private TextField starvationThresholdField;
    @FXML private TextField repetitionsField;
    @FXML private TextField seedField;
    @FXML private TextField arrivalVarField;
    @FXML private TextField durationVarField;

    @FXML private CheckBox cbAfas;
    @FXML private CheckBox cbFcfs;
    @FXML private CheckBox cbStatic;
    @FXML private CheckBox cbAgingOnly;
    @FXML private CheckBox cbAgingDebt;

    @FXML private Button runExperimentBtn;
    @FXML private Button cancelExperimentBtn;
    @FXML private Button saveExperimentBtn;
    @FXML private ProgressBar experimentProgressBar;
    @FXML private Label progressStatusLabel;
    @FXML private Label workloadSummaryLabel;

    @FXML private TableView<PolicyExperimentMetrics> opMetricsTable;
    @FXML private TableColumn<PolicyExperimentMetrics, String> opPolicyCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> opCompletedCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> opAvgWaitCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> opMedianWaitCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> opP95WaitCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> opMaxWaitCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> opUrgentRespCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> opTurnaroundCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> opThroughputCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> opAvailUtilCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> opTotalUtilCol;

    @FXML private TableView<PolicyExperimentMetrics> fairnessMetricsTable;
    @FXML private TableColumn<PolicyExperimentMetrics, String> fairPolicyCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> fairBypassesCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> fairTotalDebtCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> fairAvgDebtCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> fairMaxDebtCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> fairStarvationCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> fairJainsCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> fairCompatFailCol;
    @FXML private TableColumn<PolicyExperimentMetrics, String> fairCategoryAllocCol;

    @FXML private BarChart<String, Number> waitChart;
    @FXML private BarChart<String, Number> debtUtilChart;

    @FXML private ComboBox<PolicyExperimentMetrics> analyticsPolicyCombo;
    @FXML private Label aggregateSummaryLabel;
    @FXML private TableView<PolicyRepetitionMetrics> repetitionTable;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> repIdxCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> repSeedCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> repAvgWaitCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> repMedWaitCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> repP95WaitCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> repMaxWaitCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> repUrgentCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> repStarvCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> repJainsCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> repBypassesCol;

    @FXML private TableView<ResourceAnalytics> resourceAnalyticsTable;
    @FXML private TableColumn<ResourceAnalytics, String> resAnIdCol;
    @FXML private TableColumn<ResourceAnalytics, String> resAnNameCol;
    @FXML private TableColumn<ResourceAnalytics, String> resAnBusyCol;
    @FXML private TableColumn<ResourceAnalytics, String> resAnIdleCol;
    @FXML private TableColumn<ResourceAnalytics, String> resAnUtilCol;
    @FXML private TableColumn<ResourceAnalytics, String> resAnAllocCol;

    @FXML private ListView<ExperimentReport> savedExperimentsListView;
    @FXML private Button rerunSavedBtn;
    @FXML private Button deleteSavedExpBtn;
    @FXML private ComboBox<ExperimentReport> compareExpACombo;
    @FXML private ComboBox<ExperimentReport> compareExpBCombo;
    @FXML private Label expComparisonLabel;

    @FXML
    public void initialize() {
        configureCombos();
        configureTables();
        syncModeControls();
    }

    public void bind(ApplicationSession session, Consumer<String> statusNotifier) {
        this.session = session;
        this.statusNotifier = statusNotifier;
        this.session.addObserver(this);

        domainCombo.setItems(FXCollections.observableArrayList(session.listDomainProfiles()));
        if (!domainCombo.getItems().isEmpty()) {
            domainCombo.setValue(session.getActiveDomainProfile().orElse(domainCombo.getItems().getFirst()));
        }
        weightProfileCombo.setItems(FXCollections.observableArrayList(session.getStoredWeightProfiles()));
        if (!weightProfileCombo.getItems().isEmpty()) {
            weightProfileCombo.setValue(weightProfileCombo.getItems().getFirst());
        }
        refreshScenarioOptions();
        refreshSavedExperiments(session.getSavedExperiments());
    }

    @Override
    public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
        // Experiment Lab benchmarks offline deterministic or seeded workloads.
    }

    @Override
    public void onStoredProfilesChanged(List<StoredWeightProfile> profiles) {
        StoredWeightProfile prev = weightProfileCombo.getValue();
        weightProfileCombo.setItems(FXCollections.observableArrayList(profiles));
        if (prev != null) {
            profiles.stream()
                    .filter(p -> p.profile().getProfileId().equals(prev.profile().getProfileId()))
                    .findFirst()
                    .ifPresent(weightProfileCombo::setValue);
        }
        if (weightProfileCombo.getValue() == null && !profiles.isEmpty()) {
            weightProfileCombo.setValue(profiles.getFirst());
        }
    }

    @Override
    public void onScenariosChanged(List<CustomScenario> scenarios) {
        refreshScenarioOptions();
    }

    @Override
    public void onExperimentsChanged(List<ExperimentReport> reports) {
        refreshSavedExperiments(reports);
    }

    @FXML
    private void handleRunExperiment() {
        DomainProfile domain = domainCombo.getValue();
        ScenarioChoice scenarioChoice = scenarioCombo.getValue();
        StoredWeightProfile weightOpt = weightProfileCombo.getValue();
        PolicyCatalog.ResourcePolicyOption resOpt = resourceStrategyCombo.getValue();
        ExperimentMode mode = modeCombo.getValue() == null ? ExperimentMode.DETERMINISTIC : modeCombo.getValue();
        if (session == null || domain == null || scenarioChoice == null || weightOpt == null || resOpt == null) {
            notifyStatus("Select domain, scenario, resource strategy, and weight profile first.", true);
            return;
        }
        try {
            String expName = experimentNameField.getText() == null || experimentNameField.getText().isBlank()
                    ? domain.getDomainName() + " Experiment"
                    : experimentNameField.getText().trim();
            long agingSec = Long.parseLong(agingSaturationField.getText().trim());
            int maxDebt = Integer.parseInt(maxDebtField.getText().trim());
            double urgentThreshold = Double.parseDouble(urgentThresholdField.getText().trim());
            long starvationSec = Long.parseLong(starvationThresholdField.getText().trim());
            int reps = Integer.parseInt(repetitionsField.getText().trim());
            long seed = Long.parseLong(seedField.getText().trim());
            double arrVar = mode == ExperimentMode.SEEDED_STOCHASTIC
                    ? Double.parseDouble(arrivalVarField.getText().trim()) : 0.0;
            double durVar = mode == ExperimentMode.SEEDED_STOCHASTIC
                    ? Double.parseDouble(durationVarField.getText().trim()) : 0.0;

            List<ExperimentRunner.PolicyEntry> selectedPolicies = collectSelectedPolicies();
            if (selectedPolicies.isEmpty()) {
                notifyStatus("Select at least one scheduling policy checkbox.", true);
                return;
            }

            SimulationWorkload workload;
            String scenarioId;
            String scenarioName;
            if (scenarioChoice instanceof CustomScenarioChoice custom) {
                workload = custom.scenario().toSimulationWorkload(domain);
                scenarioId = custom.scenario().scenarioId();
                scenarioName = custom.scenario().name();
            } else {
                workload = SimulationWorkload.fromDomainProfile(domain);
                scenarioId = "sample-" + domain.getDomainId();
                scenarioName = domain.getDomainName() + " Illustrative Sample";
            }

            WeightProfile wp = weightOpt.profile();
            ExperimentConfig config = new ExperimentConfig(
                    "exp-" + UUID.randomUUID().toString().substring(0, 8),
                    expName,
                    domain.getDomainId(),
                    domain.getDomainName(),
                    scenarioId,
                    scenarioName,
                    selectedPolicies.stream().map(ExperimentRunner.PolicyEntry::policyId).toList(),
                    resOpt.createPolicy().getName(),
                    wp.getProfileId(),
                    wp.getLabel(),
                    wp.getUrgencyWeight(),
                    wp.getAgingWeight(),
                    wp.getFairnessDebtWeight(),
                    agingSec,
                    maxDebt,
                    reps,
                    seed,
                    mode,
                    urgentThreshold,
                    starvationSec,
                    arrVar,
                    durVar);

            launchExperiment(config, workload, selectedPolicies, resOpt.createPolicy(), wp);
        } catch (RuntimeException ex) {
            notifyStatus("Invalid experiment setup: " + ex.getMessage(), true);
        }
    }

    @FXML
    private void handleCancelExperiment() {
        if (activeCancelFlag != null) {
            activeCancelFlag.set(true);
            progressStatusLabel.setText("Cancelling experiment...");
        }
    }

    @FXML
    private void handleSaveCurrentExperiment() {
        if (session == null || latestReport == null) {
            return;
        }
        session.saveExperimentReport(latestReport);
        saveExperimentBtn.setDisable(true);
        notifyStatus("Saved experiment '" + latestReport.experimentName() + "' to persistent history.", false);
    }

    @FXML
    private void handleRerunSelectedExperiment() {
        ExperimentReport selected = savedExperimentsListView.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        ExperimentConfig cfg = selected.config();
        DomainProfile domain = session.listDomainProfiles().stream()
                .filter(d -> d.getDomainId().equals(cfg.domainId()))
                .findFirst()
                .orElse(null);
        if (domain == null) {
            notifyStatus("Cannot rerun: unknown domain '" + cfg.domainId() + "'.", true);
            return;
        }
        SimulationWorkload workload = session.getSavedScenarios().stream()
                .filter(s -> s.scenarioId().equals(cfg.scenarioId()))
                .findFirst()
                .map(s -> s.toSimulationWorkload(domain))
                .orElseGet(() -> SimulationWorkload.fromDomainProfile(domain));

        WeightProfile wp = session.getStoredWeightProfiles().stream()
                .map(StoredWeightProfile::profile)
                .filter(p -> p.getProfileId().equals(cfg.weightProfileId()))
                .findFirst()
                .orElseGet(() -> WeightProfile.of(
                        cfg.weightProfileId(), "1.0", cfg.weightProfileLabel(),
                        cfg.urgencyWeight(), cfg.agingWeight(), cfg.fairnessDebtWeight(),
                        java.time.Instant.now(), false));

        ResourceSelectionPolicy resPolicy = PolicyCatalog.ResourcePolicyOption
                .fromPolicyName(cfg.resourceSelectionPolicyId())
                .map(PolicyCatalog.ResourcePolicyOption::createPolicy)
                .orElse(PolicyCatalog.ResourcePolicyOption.CAPABILITY_SPECIFICITY.createPolicy());

        List<ExperimentRunner.PolicyEntry> policyEntries = new ArrayList<>();
        for (String id : cfg.policyIds()) {
            PolicyCatalog.SchedulingPolicyOption opt = PolicyCatalog.SchedulingPolicyOption.fromPolicyName(id)
                    .orElseGet(() -> PolicyCatalog.SchedulingPolicyOption.valueOf(id));
            policyEntries.add(new ExperimentRunner.PolicyEntry(opt.name(), opt::createPolicy));
        }

        ExperimentConfig rerunConfig = new ExperimentConfig(
                "exp-" + UUID.randomUUID().toString().substring(0, 8),
                cfg.experimentName() + " (Rerun)",
                cfg.domainId(),
                cfg.domainName(),
                cfg.scenarioId(),
                cfg.scenarioName(),
                cfg.policyIds(),
                cfg.resourceSelectionPolicyId(),
                cfg.weightProfileId(),
                cfg.weightProfileLabel(),
                cfg.urgencyWeight(),
                cfg.agingWeight(),
                cfg.fairnessDebtWeight(),
                cfg.agingSaturationSeconds(),
                cfg.maxDebt(),
                cfg.repetitions(),
                cfg.randomSeed(),
                cfg.mode(),
                cfg.urgentThreshold(),
                cfg.starvationThresholdSeconds(),
                cfg.arrivalVariationRatio(),
                cfg.durationVariationRatio());
        launchExperiment(rerunConfig, workload, policyEntries, resPolicy, wp);
    }

    @FXML
    private void handleDeleteSavedExperiment() {
        ExperimentReport selected = savedExperimentsListView.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        session.deleteExperimentReport(selected.experimentId());
        notifyStatus("Deleted saved experiment '" + selected.experimentName() + "'.", false);
    }

    private void launchExperiment(
            ExperimentConfig config,
            SimulationWorkload workload,
            List<ExperimentRunner.PolicyEntry> policies,
            ResourceSelectionPolicy resPolicy,
            WeightProfile wp) {
        activeCancelFlag = new AtomicBoolean(false);
        runExperimentBtn.setDisable(true);
        cancelExperimentBtn.setDisable(false);
        saveExperimentBtn.setDisable(true);
        experimentProgressBar.setProgress(0.0);
        progressStatusLabel.setText("Running " + config.mode().name() + " simulation...");

        AtomicBoolean flagRef = activeCancelFlag;
        session.runExperimentAsync(
                () -> session.executeExperiment(config, workload, policies, resPolicy, wp, flagRef,
                        (pct, msg) -> dispatchFx(() -> {
                            experimentProgressBar.setProgress(pct);
                            progressStatusLabel.setText(msg);
                        })),
                report -> {
                    latestReport = report;
                    runExperimentBtn.setDisable(false);
                    cancelExperimentBtn.setDisable(true);
                    saveExperimentBtn.setDisable(false);
                    experimentProgressBar.setProgress(1.0);
                    progressStatusLabel.setText("Completed experiment '" + report.experimentName() + "'.");
                    renderReport(report);
                    notifyStatus("Experiment '" + report.experimentName() + "' completed across "
                            + report.policyResults().size() + " policies (" + config.repetitions() + " rep(s)).", false);
                },
                err -> {
                    runExperimentBtn.setDisable(false);
                    cancelExperimentBtn.setDisable(true);
                    if (err instanceof CancellationException) {
                        experimentProgressBar.setProgress(0.0);
                        progressStatusLabel.setText("Experiment cancelled.");
                        notifyStatus("Experiment execution cancelled.", false);
                    } else {
                        progressStatusLabel.setText("Failed: " + err.getMessage());
                        notifyStatus("Experiment failed: " + err.getMessage(), true);
                    }
                }
        );
    }

    private void renderReport(ExperimentReport report) {
        if (report == null) {
            return;
        }
        latestReport = report;
        workloadSummaryLabel.setText(report.workloadSummary() + "  |  Weights: "
                + report.config().weightProfileLabel()
                + String.format(" (wU=%.2f, wA=%.2f, wF=%.2f)",
                report.config().urgencyWeight(), report.config().agingWeight(), report.config().fairnessDebtWeight())
                + "  |  " + report.percentileMethodology());

        metricRows.setAll(report.policyResults());
        analyticsPolicyCombo.setItems(metricRows);
        if (!metricRows.isEmpty()) {
            analyticsPolicyCombo.setValue(metricRows.getFirst());
            renderPolicyAnalytics(metricRows.getFirst());
        } else {
            resourceRows.clear();
            repetitionRows.clear();
            aggregateSummaryLabel.setText("No policy analytics available.");
        }
        rebuildCharts(report.policyResults());
    }

    private void renderPolicyAnalytics(PolicyExperimentMetrics sel) {
        if (sel == null) {
            resourceRows.clear();
            repetitionRows.clear();
            aggregateSummaryLabel.setText("Select a policy to inspect repetition breakdowns and aggregate statistics.");
            return;
        }
        resourceRows.setAll(sel.getResourceAnalytics());
        repetitionRows.setAll(sel.getRepetitionResults());
        sel.getAggregateMetrics().ifPresentOrElse(agg -> {
            String avg = agg.getAverageWaitingSeconds()
                    .map(s -> String.format("mean=%.1fs [%.1f..%.1f, sd=%.2f]", s.mean(), s.min(), s.max(), s.stdDev()))
                    .orElse("N/A");
            String p95 = agg.getP95WaitingSeconds()
                    .map(s -> String.format("mean=%.1fs [%.1f..%.1f, sd=%.2f]", s.mean(), s.min(), s.max(), s.stdDev()))
                    .orElse("N/A");
            String jain = agg.getJainsFairnessIndex()
                    .map(s -> String.format("mean=%.4f [%.4f..%.4f, sd=%.4f]", s.mean(), s.min(), s.max(), s.stdDev()))
                    .orElse("N/A");
            String starv = agg.getStarvationCount()
                    .map(s -> String.format("mean=%.1f [%.0f..%.0f, sd=%.2f]", s.mean(), s.min(), s.max(), s.stdDev()))
                    .orElse("N/A");
            aggregateSummaryLabel.setText(sel.getPolicyName() + " (" + sel.getRepetitionResults().size()
                    + " rep(s))  |  AvgWait: " + avg + "  |  P95Wait: " + p95
                    + "  |  Jain J: " + jain + "  |  Starved: " + starv);
        }, () -> aggregateSummaryLabel.setText(sel.getPolicyName() + " — legacy report (no per-repetition aggregates stored)."));
    }

    private void rebuildCharts(List<PolicyExperimentMetrics> results) {
        waitChart.getData().clear();
        XYChart.Series<String, Number> avgSeries = new XYChart.Series<>();
        avgSeries.setName("Avg Wait (s)");
        XYChart.Series<String, Number> medSeries = new XYChart.Series<>();
        medSeries.setName("Median Wait (s)");
        XYChart.Series<String, Number> p95Series = new XYChart.Series<>();
        p95Series.setName("P95 Wait (s)");
        XYChart.Series<String, Number> maxSeries = new XYChart.Series<>();
        maxSeries.setName("Max Wait (s)");

        debtUtilChart.getData().clear();
        XYChart.Series<String, Number> debtSeries = new XYChart.Series<>();
        debtSeries.setName("Total Debt Accrued");
        XYChart.Series<String, Number> utilSeries = new XYChart.Series<>();
        utilSeries.setName("Avail Utilization (%)");

        for (PolicyExperimentMetrics m : results) {
            avgSeries.getData().add(new XYChart.Data<>(m.getPolicyName(), m.getAverageWaitingSeconds().orElse(0.0)));
            medSeries.getData().add(new XYChart.Data<>(m.getPolicyName(), m.getMedianWaitingSeconds().orElse(0.0)));
            p95Series.getData().add(new XYChart.Data<>(m.getPolicyName(), m.getP95WaitingSeconds().orElse(0.0)));
            maxSeries.getData().add(new XYChart.Data<>(m.getPolicyName(), m.getMaxWaitingSeconds().orElse(0.0)));
            debtSeries.getData().add(new XYChart.Data<>(m.getPolicyName(), m.getTotalDebtAccrued()));
            utilSeries.getData().add(new XYChart.Data<>(m.getPolicyName(),
                    m.getAvailableCapacityUtilizationRatio()
                            .or(() -> m.getResourceUtilizationRatio())
                            .orElse(0.0) * 100.0));
        }
        waitChart.getData().add(avgSeries);
        waitChart.getData().add(medSeries);
        waitChart.getData().add(p95Series);
        waitChart.getData().add(maxSeries);
        debtUtilChart.getData().add(debtSeries);
        debtUtilChart.getData().add(utilSeries);
    }

    private List<ExperimentRunner.PolicyEntry> collectSelectedPolicies() {
        List<ExperimentRunner.PolicyEntry> list = new ArrayList<>();
        if (cbAfas.isSelected()) {
            addPolicy(list, PolicyCatalog.SchedulingPolicyOption.FAIRQUEUE_AFAS);
        }
        if (cbFcfs.isSelected()) {
            addPolicy(list, PolicyCatalog.SchedulingPolicyOption.FCFS);
        }
        if (cbStatic.isSelected()) {
            addPolicy(list, PolicyCatalog.SchedulingPolicyOption.STATIC_PRIORITY);
        }
        if (cbAgingOnly.isSelected()) {
            addPolicy(list, PolicyCatalog.SchedulingPolicyOption.AGING_ONLY);
        }
        if (cbAgingDebt.isSelected()) {
            addPolicy(list, PolicyCatalog.SchedulingPolicyOption.AGING_DEBT);
        }
        return list;
    }

    private static void addPolicy(
            List<ExperimentRunner.PolicyEntry> list,
            PolicyCatalog.SchedulingPolicyOption opt) {
        list.add(new ExperimentRunner.PolicyEntry(opt.name(), opt::createPolicy));
    }

    private void syncModeControls() {
        boolean stochastic = modeCombo.getValue() == ExperimentMode.SEEDED_STOCHASTIC;
        arrivalVarField.setDisable(!stochastic);
        durationVarField.setDisable(!stochastic);
        if (stochastic && "1".equals(repetitionsField.getText().trim())) {
            repetitionsField.setText("5");
        }
    }

    private void refreshScenarioOptions() {
        DomainProfile domain = domainCombo.getValue();
        List<ScenarioChoice> choices = new ArrayList<>();
        if (domain != null) {
            choices.add(new DomainSampleChoice(domain));
        }
        if (session != null) {
            for (CustomScenario sc : session.getSavedScenarios()) {
                if (domain == null || sc.domainId().equals(domain.getDomainId())) {
                    choices.add(new CustomScenarioChoice(sc));
                }
            }
        }
        ScenarioChoice prev = scenarioCombo.getValue();
        scenarioCombo.setItems(FXCollections.observableArrayList(choices));
        if (prev != null && choices.contains(prev)) {
            scenarioCombo.setValue(prev);
        } else if (!choices.isEmpty()) {
            scenarioCombo.setValue(choices.getFirst());
        }
    }

    private void refreshSavedExperiments(List<ExperimentReport> reports) {
        savedReports.setAll(reports);
        if (!reports.isEmpty()) {
            if (compareExpACombo.getValue() == null || !reports.contains(compareExpACombo.getValue())) {
                compareExpACombo.setValue(reports.getFirst());
            }
            if (compareExpBCombo.getValue() == null || !reports.contains(compareExpBCombo.getValue())) {
                compareExpBCombo.setValue(reports.get(Math.min(1, reports.size() - 1)));
            }
        }
        updateExperimentComparison();
    }

    private void updateExperimentComparison() {
        ExperimentReport a = compareExpACombo.getValue();
        ExperimentReport b = compareExpBCombo.getValue();
        if (a == null || b == null) {
            expComparisonLabel.setText("Save at least two experiments to compare AFAS / baseline deltas across runs.");
            return;
        }
        PolicyExperimentMetrics mA = findPrimaryMetric(a);
        PolicyExperimentMetrics mB = findPrimaryMetric(b);
        if (mA == null || mB == null) {
            expComparisonLabel.setText("Selected experiments have no policy metrics to compare.");
            return;
        }
        String p95A = mA.getP95WaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A");
        String p95B = mB.getP95WaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A");
        String jA = mA.getJainsFairnessIndex().map(v -> String.format("%.4f", v)).orElse("N/A");
        String jB = mB.getJainsFairnessIndex().map(v -> String.format("%.4f", v)).orElse("N/A");
        expComparisonLabel.setText(String.format(
                "Exp A (%s): %s [%s | Done=%d/%d | P95=%s | Starved=%d | Jain=%s | Bypasses=%d]%n"
                        + "Exp B (%s): %s [%s | Done=%d/%d | P95=%s | Starved=%d | Jain=%s | Bypasses=%d]",
                a.config().mode().name(), a.experimentName(), mA.getPolicyName(), mA.getCompletedRequests(), mA.getTotalRequests(), p95A,
                mA.getStarvationCount(), jA, mA.getTotalBypasses(),
                b.config().mode().name(), b.experimentName(), mB.getPolicyName(), mB.getCompletedRequests(), mB.getTotalRequests(), p95B,
                mB.getStarvationCount(), jB, mB.getTotalBypasses()));
    }

    private static PolicyExperimentMetrics findPrimaryMetric(ExperimentReport report) {
        return report.policyResults().stream()
                .filter(m -> m.getPolicyName().contains("AFAS"))
                .findFirst()
                .orElse(report.policyResults().isEmpty() ? null : report.policyResults().getFirst());
    }

    private void configureCombos() {
        modeCombo.setItems(FXCollections.observableArrayList(ExperimentMode.values()));
        modeCombo.setValue(ExperimentMode.DETERMINISTIC);
        modeCombo.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(ExperimentMode item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null
                        : (item == ExperimentMode.DETERMINISTIC ? "Deterministic (Exact Workload)" : "Seeded Stochastic"));
            }
        });
        modeCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(ExperimentMode item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null
                        : (item == ExperimentMode.DETERMINISTIC ? "Deterministic (Exact Workload)" : "Seeded Stochastic"));
            }
        });
        modeCombo.setOnAction(e -> syncModeControls());

        domainCombo.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(DomainProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getDomainName());
            }
        });
        domainCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(DomainProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getDomainName());
            }
        });
        domainCombo.setOnAction(e -> refreshScenarioOptions());

        scenarioCombo.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(ScenarioChoice item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.displayLabel());
            }
        });
        scenarioCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(ScenarioChoice item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.displayLabel());
            }
        });

        weightProfileCombo.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(StoredWeightProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.profile().getLabel());
            }
        });
        weightProfileCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(StoredWeightProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.profile().getLabel());
            }
        });

        resourceStrategyCombo.setItems(FXCollections.observableArrayList(PolicyCatalog.ResourcePolicyOption.values()));
        resourceStrategyCombo.setValue(PolicyCatalog.ResourcePolicyOption.CAPABILITY_SPECIFICITY);

        analyticsPolicyCombo.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(PolicyExperimentMetrics item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getPolicyName());
            }
        });
        analyticsPolicyCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(PolicyExperimentMetrics item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getPolicyName());
            }
        });
        analyticsPolicyCombo.setOnAction(e -> renderPolicyAnalytics(analyticsPolicyCombo.getValue()));

        savedExperimentsListView.setItems(savedReports);
        savedExperimentsListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(ExperimentReport item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null
                        : item.experimentName() + " [" + item.config().mode().name() + " · " + item.config().domainName() + "]");
            }
        });
        savedExperimentsListView.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            rerunSavedBtn.setDisable(n == null);
            deleteSavedExpBtn.setDisable(n == null);
            if (n != null) {
                renderReport(n);
                saveExperimentBtn.setDisable(true);
            }
        });

        configureReportCombo(compareExpACombo);
        configureReportCombo(compareExpBCombo);
        compareExpACombo.setItems(savedReports);
        compareExpBCombo.setItems(savedReports);
        compareExpACombo.setOnAction(e -> updateExperimentComparison());
        compareExpBCombo.setOnAction(e -> updateExperimentComparison());
    }

    private static void configureReportCombo(ComboBox<ExperimentReport> combo) {
        combo.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(ExperimentReport item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.experimentName());
            }
        });
        combo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(ExperimentReport item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.experimentName());
            }
        });
    }

    private void configureTables() {
        opPolicyCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getPolicyName()));
        opCompletedCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getCompletedRequests() + "/" + d.getValue().getTotalRequests()));
        opAvgWaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getAverageWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        opMedianWaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMedianWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        opP95WaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getP95WaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        opMaxWaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMaxWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        opUrgentRespCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getUrgentResponseTimeSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        opTurnaroundCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getAverageTurnaroundSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        opThroughputCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getThroughputPerHour().map(v -> String.format("%.1f/hr", v)).orElse("Unavailable")));
        opAvailUtilCol.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatUtilization(d.getValue().getAvailableCapacityUtilizationRatio())));
        opTotalUtilCol.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatUtilization(d.getValue().getResourceUtilizationRatio())));
        opMetricsTable.setItems(metricRows);

        fairPolicyCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getPolicyName()));
        fairBypassesCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getTotalBypasses())));
        fairTotalDebtCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getTotalDebtAccrued())));
        fairAvgDebtCol.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f", d.getValue().getAverageFairnessDebt())));
        fairMaxDebtCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getMaxFairnessDebt())));
        fairStarvationCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getStarvationCount())));
        fairJainsCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getJainsFairnessIndex().map(v -> String.format("%.4f", v)).orElse("Unavailable")));
        fairCompatFailCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getCompatibilityFailureCount())));
        fairCategoryAllocCol.setCellValueFactory(d -> new SimpleStringProperty(formatMap(d.getValue().getAllocationDistributionByCategory())));
        fairnessMetricsTable.setItems(metricRows);

        repIdxCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().repetitionIndex())));
        repSeedCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().repetitionSeed())));
        repAvgWaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getAverageWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        repMedWaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMedianWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        repP95WaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getP95WaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        repMaxWaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMaxWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        repUrgentCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getUrgentResponseTimeSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        repStarvCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().starvationCount())));
        repJainsCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getJainsFairnessIndex().map(v -> String.format("%.4f", v)).orElse("Unavailable")));
        repBypassesCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().totalBypasses())));
        repetitionTable.setItems(repetitionRows);

        resAnIdCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().resourceId()));
        resAnNameCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().displayName()));
        resAnBusyCol.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.1fs", d.getValue().busyMillis() / 1000.0)));
        resAnIdleCol.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.1fs", d.getValue().idleMillis() / 1000.0)));
        resAnUtilCol.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatUtilization(d.getValue().getUtilizationRatio())));
        resAnAllocCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().allocationCount())));
        resourceAnalyticsTable.setItems(resourceRows);
    }

    private static String formatMap(Map<String, Long> map) {
        if (map == null || map.isEmpty()) {
            return "—";
        }
        return map.entrySet().stream()
                .map(e -> e.getKey() + ": " + e.getValue())
                .collect(Collectors.joining(", "));
    }

    private static void dispatchFx(Runnable r) {
        try {
            if (Platform.isFxApplicationThread()) {
                r.run();
            } else {
                Platform.runLater(r);
            }
        } catch (IllegalStateException ex) {
            r.run();
        }
    }

    private void notifyStatus(String message, boolean error) {
        if (statusNotifier != null) {
            statusNotifier.accept((error ? "ERROR|" : "OK|") + message);
        }
    }
}
