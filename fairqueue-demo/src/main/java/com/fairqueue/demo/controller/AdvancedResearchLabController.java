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
import com.fairqueue.simulation.ExperimentMode;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.ExperimentRunner;
import com.fairqueue.simulation.PolicyExperimentMetrics;
import com.fairqueue.simulation.SimulationWorkload;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import com.fairqueue.simulation.sweep.HeatmapMatrixData;
import com.fairqueue.simulation.sweep.ParameterCombination;
import com.fairqueue.simulation.sweep.ParameterSweepCombinationResult;
import com.fairqueue.simulation.sweep.ParameterSweepConfig;
import com.fairqueue.simulation.sweep.ParameterSweepReport;
import com.fairqueue.simulation.sweep.ParameterSweepType;
import com.fairqueue.simulation.sweep.ParameterSweepValidator;
import com.fairqueue.simulation.sweep.ParetoCandidate;
import com.fairqueue.simulation.sweep.SweepCancelledException;
import com.fairqueue.simulation.sweep.SweepValidationResult;
import com.fairqueue.simulation.sweep.WeightCriterion;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.ScatterChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Controller for the Phase 6 Advanced Research Lab workspace providing multi-dimensional parameter
 * sweeps, combination preview &amp; validation, heatmaps, sensitivity charts, Pareto trade-off analysis,
 * rule-based insights, persistence, drill-down into Experiment Reports, and CSV/PDF export.
 */
public final class AdvancedResearchLabController implements ApplicationSession.SessionObserver {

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

        @Override
        public String toString() {
            return label;
        }
    }

    private final ParameterSweepValidator validator = new ParameterSweepValidator();

    private ApplicationSession session;
    private Consumer<String> statusNotifier;
    private Consumer<ExperimentReport> experimentReportOpener;
    private AtomicBoolean activeCancelFlag;
    private ParameterSweepReport displayedReport;

    private final ObservableList<ParetoCandidate> paretoRows = FXCollections.observableArrayList();
    private final ObservableList<PolicyExperimentMetrics> drillPolicyRows = FXCollections.observableArrayList();
    private final ObservableList<String> insightRows = FXCollections.observableArrayList();
    private final ObservableList<ParameterSweepReport> savedSweeps = FXCollections.observableArrayList();

    @FXML private Button previewSweepBtn;
    @FXML private Button runSweepBtn;
    @FXML private Button cancelSweepBtn;
    @FXML private Button saveSweepBtn;

    @FXML private TextField sweepNameField;
    @FXML private ComboBox<DomainProfile> domainCombo;
    @FXML private ComboBox<ScenarioChoice> scenarioCombo;
    @FXML private ComboBox<ParameterSweepType> sweepTypeCombo;
    @FXML private ComboBox<WeightCriterion> weightCriterionCombo;
    @FXML private TextField singleWeightValuesField;
    @FXML private TextField weightGridStepField;
    @FXML private TextField arrivalLoadsField;
    @FXML private TextField resourceCapacitiesField;
    @FXML private TextField durationMultipliersField;
    @FXML private ComboBox<StoredWeightProfile> baseWeightProfileCombo;
    @FXML private ComboBox<PolicyCatalog.ResourcePolicyOption> resourceStrategyCombo;
    @FXML private ComboBox<ExperimentMode> modeCombo;
    @FXML private TextField offlineCountField;
    @FXML private TextField agingSatField;
    @FXML private TextField maxDebtField;
    @FXML private TextField urgentThresholdField;
    @FXML private TextField starvationThresholdField;
    @FXML private TextField repetitionsField;
    @FXML private TextField seedField;
    @FXML private TextField arrivalVarField;
    @FXML private TextField durationVarField;
    @FXML private TextField maxCombosField;

    @FXML private CheckBox cbAfas;
    @FXML private CheckBox cbFcfs;
    @FXML private CheckBox cbStaticPriority;
    @FXML private CheckBox cbAgingOnly;
    @FXML private CheckBox cbAgingDebt;
    @FXML private CheckBox cbParetoThroughput;

    @FXML private Label previewSummaryLabel;
    @FXML private ProgressBar sweepProgressBar;
    @FXML private Label progressStatusLabel;
    @FXML private TabPane researchTabPane;

    @FXML private ComboBox<ResearchMetric> chartMetricCombo;
    @FXML private Label activeSweepBadge;
    @FXML private LineChart<String, Number> sensitivityLineChart;
    @FXML private CategoryAxis lineXAxis;
    @FXML private NumberAxis lineYAxis;
    @FXML private BarChart<String, Number> policyComparisonBarChart;

    @FXML private ComboBox<String> heatmapPolicyCombo;
    @FXML private ComboBox<ResearchMetric> heatmapMetricCombo;
    @FXML private Label heatmapHoverLabel;
    @FXML private Label heatmapTitleLabel;
    @FXML private GridPane heatmapGrid;

    @FXML private CheckBox cbParetoOnly;
    @FXML private Label paretoSummaryLabel;
    @FXML private TableView<ParetoCandidate> paretoTable;
    @FXML private TableColumn<ParetoCandidate, String> pColStatus;
    @FXML private TableColumn<ParetoCandidate, String> pColCombo;
    @FXML private TableColumn<ParetoCandidate, String> pColPolicy;
    @FXML private TableColumn<ParetoCandidate, String> pColAvgWait;
    @FXML private TableColumn<ParetoCandidate, String> pColP95;
    @FXML private TableColumn<ParetoCandidate, String> pColStarved;
    @FXML private TableColumn<ParetoCandidate, String> pColJain;
    @FXML private TableColumn<ParetoCandidate, String> pColThroughput;
    @FXML private TableColumn<ParetoCandidate, String> pColNote;
    @FXML private ScatterChart<Number, Number> paretoScatterChart;

    @FXML private ComboBox<ParameterSweepCombinationResult> drillComboSelector;
    @FXML private Button openCombinationReportBtn;
    @FXML private Label drillComboMetaLabel;
    @FXML private TableView<PolicyExperimentMetrics> drillPolicyTable;
    @FXML private TableColumn<PolicyExperimentMetrics, String> dColPolicy;
    @FXML private TableColumn<PolicyExperimentMetrics, String> dColDone;
    @FXML private TableColumn<PolicyExperimentMetrics, String> dColAvgWait;
    @FXML private TableColumn<PolicyExperimentMetrics, String> dColMedWait;
    @FXML private TableColumn<PolicyExperimentMetrics, String> dColP95;
    @FXML private TableColumn<PolicyExperimentMetrics, String> dColMax;
    @FXML private TableColumn<PolicyExperimentMetrics, String> dColUrgent;
    @FXML private TableColumn<PolicyExperimentMetrics, String> dColStarved;
    @FXML private TableColumn<PolicyExperimentMetrics, String> dColJain;
    @FXML private TableColumn<PolicyExperimentMetrics, String> dColUtil;
    @FXML private TableColumn<PolicyExperimentMetrics, String> dColBypasses;

    @FXML private ListView<String> insightsListView;
    @FXML private ListView<ParameterSweepReport> savedSweepsListView;
    @FXML private Button exportCsvBtn;
    @FXML private Button exportPdfBtn;
    @FXML private Button deleteSweepBtn;

    @FXML
    public void initialize() {
        configureCombos();
        configureTablesAndLists();
        handleSweepTypeChanged();
        handleModeChanged();
    }

    public void bind(
            ApplicationSession session,
            Consumer<String> statusNotifier,
            Consumer<ExperimentReport> experimentReportOpener) {
        this.session = session;
        this.statusNotifier = statusNotifier;
        this.experimentReportOpener = experimentReportOpener;
        this.session.addObserver(this);

        domainCombo.setItems(FXCollections.observableArrayList(session.listDomainProfiles()));
        if (!domainCombo.getItems().isEmpty()) {
            domainCombo.setValue(session.getActiveDomainProfile().orElse(domainCombo.getItems().getFirst()));
        }
        baseWeightProfileCombo.setItems(FXCollections.observableArrayList(session.getStoredWeightProfiles()));
        if (!baseWeightProfileCombo.getItems().isEmpty()) {
            baseWeightProfileCombo.setValue(baseWeightProfileCombo.getItems().getFirst());
        }
        refreshScenarioOptions();
        onResearchSweepsChanged(session.getSavedResearchSweeps());
        if (!session.getSavedResearchSweeps().isEmpty()) {
            displayReport(session.getSavedResearchSweeps().getFirst(), false);
        }
        handlePreviewSweep();
    }

    @Override
    public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
        // Research sweeps execute against immutable copies of baseline workloads.
    }

    @Override
    public void onDomainChanged(DomainProfile activeDomain) {
        if (activeDomain != null && domainCombo != null) {
            domainCombo.getItems().stream()
                    .filter(d -> d.getDomainId().equals(activeDomain.getDomainId()))
                    .findFirst()
                    .ifPresent(d -> {
                        domainCombo.setValue(d);
                        refreshScenarioOptions();
                        handlePreviewSweep();
                    });
        }
    }

    @Override
    public void onStoredProfilesChanged(List<StoredWeightProfile> profiles) {
        StoredWeightProfile prev = baseWeightProfileCombo.getValue();
        baseWeightProfileCombo.setItems(FXCollections.observableArrayList(profiles));
        if (prev != null) {
            profiles.stream()
                    .filter(p -> p.profile().getProfileId().equals(prev.profile().getProfileId()))
                    .findFirst()
                    .ifPresent(baseWeightProfileCombo::setValue);
        }
        if (baseWeightProfileCombo.getValue() == null && !profiles.isEmpty()) {
            baseWeightProfileCombo.setValue(profiles.getFirst());
        }
    }

    @Override
    public void onScenariosChanged(List<CustomScenario> scenarios) {
        refreshScenarioOptions();
    }

    @Override
    public void onResearchSweepsChanged(List<ParameterSweepReport> sweeps) {
        ParameterSweepReport prev = savedSweepsListView.getSelectionModel().getSelectedItem();
        savedSweeps.setAll(sweeps);
        if (prev != null) {
            sweeps.stream()
                    .filter(s -> s.sweepId().equals(prev.sweepId()))
                    .findFirst()
                    .ifPresent(savedSweepsListView.getSelectionModel()::select);
        }
    }

    @FXML
    private void handleDomainChanged() {
        refreshScenarioOptions();
        handlePreviewSweep();
    }

    @FXML
    private void handleSweepTypeChanged() {
        ParameterSweepType type = sweepTypeCombo.getValue();
        boolean singleWeight = type == ParameterSweepType.WEIGHT_SINGLE_VARIABLE || type == ParameterSweepType.COMBINED;
        boolean gridWeight = type == ParameterSweepType.WEIGHT_GRID;
        boolean loadActive = type == ParameterSweepType.ARRIVAL_LOAD || type == ParameterSweepType.COMBINED;
        boolean capActive = type == ParameterSweepType.RESOURCE_CAPACITY || type == ParameterSweepType.COMBINED;
        boolean durActive = type == ParameterSweepType.SERVICE_DURATION || type == ParameterSweepType.COMBINED;

        weightCriterionCombo.setDisable(!singleWeight);
        singleWeightValuesField.setDisable(!singleWeight);
        weightGridStepField.setDisable(!gridWeight);
        arrivalLoadsField.setDisable(!loadActive);
        resourceCapacitiesField.setDisable(!capActive);
        durationMultipliersField.setDisable(!durActive);
        if (session != null) {
            handlePreviewSweep();
        }
    }

    @FXML
    private void handleModeChanged() {
        boolean stochastic = modeCombo.getValue() == ExperimentMode.SEEDED_STOCHASTIC;
        arrivalVarField.setDisable(!stochastic);
        durationVarField.setDisable(!stochastic);
        if (stochastic && "1".equals(repetitionsField.getText().trim())) {
            repetitionsField.setText("3");
        }
    }

    @FXML
    public SweepValidationResult handlePreviewSweep() {
        if (session == null) {
            return new SweepValidationResult(false, List.of("Session not bound."), List.of(), List.of(), 0);
        }
        try {
            ConfigBundle bundle = parseConfigBundle();
            SweepValidationResult res = validator.validateAndExpand(
                    bundle.config(), bundle.baseWorkload().getResources().size());
            if (!res.valid()) {
                previewSummaryLabel.setText("Invalid sweep setup: " + String.join(" | ", res.errors()));
                notifyStatus(res.errors().getFirst(), true);
            } else if (!res.warnings().isEmpty()) {
                previewSummaryLabel.setText("Preview: " + res.combinations().size() + " combinations · "
                        + res.totalPolicyExecutions() + " total simulations. WARNING: "
                        + String.join(" ", res.warnings()));
            } else {
                previewSummaryLabel.setText("Preview Ready: " + res.combinations().size() + " combinations × "
                        + bundle.config().policyIds().size() + " policies × "
                        + bundle.config().repetitions() + " rep(s) = "
                        + res.totalPolicyExecutions() + " total simulation executions.");
            }
            return res;
        } catch (RuntimeException ex) {
            previewSummaryLabel.setText("Configuration error: " + ex.getMessage());
            return new SweepValidationResult(false, List.of(ex.getMessage()), List.of(), List.of(), 0);
        }
    }

    @FXML
    public void handleRunSweep() {
        if (session == null) {
            return;
        }
        try {
            ConfigBundle bundle = parseConfigBundle();
            SweepValidationResult res = validator.validateAndExpand(
                    bundle.config(), bundle.baseWorkload().getResources().size());
            if (!res.valid()) {
                previewSummaryLabel.setText("Cannot start sweep: " + String.join(" | ", res.errors()));
                notifyStatus(res.errors().getFirst(), true);
                return;
            }
            launchSweep(bundle);
        } catch (RuntimeException ex) {
            notifyStatus("Sweep configuration error: " + ex.getMessage(), true);
        }
    }

    @FXML
    private void handleCancelSweep() {
        if (activeCancelFlag != null) {
            activeCancelFlag.set(true);
            progressStatusLabel.setText("Cancelling after active simulation...");
        }
    }

    @FXML
    public void handleSaveSweep() {
        if (session == null || displayedReport == null) {
            return;
        }
        session.saveResearchSweep(displayedReport);
        saveSweepBtn.setDisable(true);
        notifyStatus("Saved research sweep '" + displayedReport.sweepName() + "' to disk.", false);
    }

    @FXML
    private void handleDeleteSavedSweep() {
        ParameterSweepReport sel = savedSweepsListView.getSelectionModel().getSelectedItem();
        if (session == null || sel == null) {
            return;
        }
        session.deleteResearchSweep(sel.sweepId());
        if (displayedReport != null && displayedReport.sweepId().equals(sel.sweepId())) {
            deleteSweepBtn.setDisable(true);
        }
        notifyStatus("Deleted saved research sweep '" + sel.sweepName() + "'.", false);
    }

    @FXML
    private void handleExportResearchCsv() {
        if (session == null || displayedReport == null) {
            return;
        }
        File target = chooseTargetFile("Export Research Sweep as CSV",
                sanitizeFilename(displayedReport.sweepName()) + ".csv",
                "CSV Files", "*.csv");
        if (target == null) {
            return;
        }
        try {
            session.exportResearchCsv(displayedReport, target.toPath());
            notifyStatus("Exported research CSV to '" + target.getAbsolutePath() + "'.", false);
        } catch (IOException ex) {
            notifyStatus("CSV export failed: " + ex.getMessage(), true);
        }
    }

    @FXML
    private void handleExportResearchPdf() {
        if (session == null || displayedReport == null) {
            return;
        }
        File target = chooseTargetFile("Export Research Sweep as PDF",
                sanitizeFilename(displayedReport.sweepName()) + ".pdf",
                "PDF Documents", "*.pdf");
        if (target == null) {
            return;
        }
        try {
            session.exportResearchPdf(displayedReport, target.toPath());
            notifyStatus("Exported research PDF to '" + target.getAbsolutePath() + "'.", false);
        } catch (IOException ex) {
            notifyStatus("PDF export failed: " + ex.getMessage(), true);
        }
    }

    @FXML
    private void handleChartSelectionChanged() {
        if (displayedReport != null) {
            renderSensitivityCharts(displayedReport);
        }
    }

    @FXML
    private void handleHeatmapSelectionChanged() {
        if (displayedReport != null) {
            renderHeatmap(displayedReport);
        }
    }

    @FXML
    private void handleParetoFilterChanged() {
        if (displayedReport != null) {
            renderParetoSection(displayedReport);
        }
    }

    @FXML
    private void handleDrillComboChanged() {
        ParameterSweepCombinationResult sel = drillComboSelector.getValue();
        renderDrillDownCombination(sel);
        if (displayedReport != null && sel != null) {
            renderPolicyComparisonBar(sel);
        }
    }

    @FXML
    private void handleOpenSelectedInExperimentReports() {
        ParameterSweepCombinationResult sel = drillComboSelector.getValue();
        if (sel != null && experimentReportOpener != null) {
            experimentReportOpener.accept(sel.experimentReport());
        }
    }

    public ParameterSweepReport getDisplayedReport() {
        return displayedReport;
    }

    private void launchSweep(ConfigBundle bundle) {
        activeCancelFlag = new AtomicBoolean(false);
        runSweepBtn.setDisable(true);
        previewSweepBtn.setDisable(true);
        cancelSweepBtn.setDisable(false);
        saveSweepBtn.setDisable(true);
        sweepProgressBar.setProgress(0.0);
        progressStatusLabel.setText("Starting sweep...");

        AtomicBoolean flagRef = activeCancelFlag;
        boolean includeThroughput = cbParetoThroughput.isSelected();

        session.runParameterSweepAsync(
                () -> session.executeParameterSweep(
                        bundle.config(),
                        bundle.baseWorkload(),
                        bundle.policyEntries(),
                        bundle.resourceSelectionPolicy(),
                        includeThroughput,
                        flagRef,
                        prog -> dispatchFx(() -> {
                            sweepProgressBar.setProgress(prog.fractionComplete());
                            progressStatusLabel.setText(prog.statusMessage());
                        })),
                report -> dispatchFx(() -> {
                    runSweepBtn.setDisable(false);
                    previewSweepBtn.setDisable(false);
                    cancelSweepBtn.setDisable(true);
                    sweepProgressBar.setProgress(1.0);
                    progressStatusLabel.setText("Completed (" + report.combinationResults().size() + " combos)");
                    displayReport(report, true);
                    notifyStatus("Research sweep '" + report.sweepName() + "' completed across "
                            + report.combinationResults().size() + " combinations.", false);
                }),
                error -> dispatchFx(() -> {
                    runSweepBtn.setDisable(false);
                    previewSweepBtn.setDisable(false);
                    cancelSweepBtn.setDisable(true);
                    if (error instanceof SweepCancelledException cancelled) {
                        ParameterSweepReport partial = cancelled.getPartialReport();
                        progressStatusLabel.setText("Cancelled (" + partial.combinationResults().size() + " saved)");
                        if (!partial.combinationResults().isEmpty()) {
                            displayReport(partial, true);
                            notifyStatus(cancelled.getMessage() + " Partial results retained for review or saving.", false);
                        } else {
                            notifyStatus("Sweep cancelled before any combination completed.", true);
                        }
                    } else {
                        progressStatusLabel.setText("Failed");
                        notifyStatus("Sweep failed: " + error.getMessage(), true);
                    }
                }));
    }

    public void displayReport(ParameterSweepReport report, boolean unsaved) {
        this.displayedReport = report;
        if (report == null) {
            return;
        }
        saveSweepBtn.setDisable(!unsaved);
        exportCsvBtn.setDisable(false);
        exportPdfBtn.setDisable(false);
        activeSweepBadge.setText(report.sweepName() + " · "
                + report.combinationResults().size() + " combos · "
                + report.config().mode().name()
                + (report.partialDueToCancellation() ? " [PARTIAL]" : ""));

        // Populate selectors
        String prevHeatPol = heatmapPolicyCombo.getValue();
        heatmapPolicyCombo.setItems(FXCollections.observableArrayList(report.config().policyIds()));
        if (prevHeatPol != null && report.config().policyIds().contains(prevHeatPol)) {
            heatmapPolicyCombo.setValue(prevHeatPol);
        } else if (!report.config().policyIds().isEmpty()) {
            heatmapPolicyCombo.setValue(report.config().policyIds().getFirst());
        }

        drillComboSelector.setItems(FXCollections.observableArrayList(report.combinationResults()));
        if (!report.combinationResults().isEmpty()) {
            drillComboSelector.setValue(report.combinationResults().getFirst());
        } else {
            drillComboSelector.setValue(null);
        }
        openCombinationReportBtn.setDisable(report.combinationResults().isEmpty());

        insightRows.setAll(report.insights());
        renderSensitivityCharts(report);
        renderHeatmap(report);
        renderParetoSection(report);
        handleDrillComboChanged();
    }

    private void renderSensitivityCharts(ParameterSweepReport report) {
        sensitivityLineChart.getData().clear();
        ResearchMetric metric = chartMetricCombo.getValue() == null
                ? ResearchMetric.AVG_WAIT : chartMetricCombo.getValue();
        lineYAxis.setLabel(metric.getLabel());
        sensitivityLineChart.setTitle("Sensitivity: " + metric.getLabel() + " across Parameter Combinations");

        List<String> policyIds = report.config().policyIds();
        for (String policyId : policyIds) {
            XYChart.Series<String, Number> series = new XYChart.Series<>();
            series.setName(policyId);
            for (ParameterSweepCombinationResult cr : report.combinationResults()) {
                ParameterCombination c = cr.combination();
                String xLabel = "#" + c.combinationIndex() + " " + shortenLabel(c.label());
                cr.experimentReport().policyResults().stream()
                        .filter(m -> m.getPolicyId().equals(policyId))
                        .findFirst()
                        .flatMap(metric::extract)
                        .ifPresent(val -> series.getData().add(new XYChart.Data<>(xLabel, val)));
            }
            sensitivityLineChart.getData().add(series);
        }
    }

    private void renderPolicyComparisonBar(ParameterSweepCombinationResult cr) {
        policyComparisonBarChart.getData().clear();
        if (cr == null) {
            return;
        }
        policyComparisonBarChart.setTitle("Combo #" + cr.combination().combinationIndex()
                + " [" + shortenLabel(cr.combination().label()) + "]");

        XYChart.Series<String, Number> avgSeries = new XYChart.Series<>();
        avgSeries.setName("Avg Wait (s)");
        XYChart.Series<String, Number> p95Series = new XYChart.Series<>();
        p95Series.setName("p95 Wait (s)");
        XYChart.Series<String, Number> starvSeries = new XYChart.Series<>();
        starvSeries.setName("Starved");

        for (PolicyExperimentMetrics m : cr.experimentReport().policyResults()) {
            avgSeries.getData().add(new XYChart.Data<>(m.getPolicyId(), m.getAverageWaitingSeconds().orElse(0.0)));
            p95Series.getData().add(new XYChart.Data<>(m.getPolicyId(), m.getP95WaitingSeconds().orElse(0.0)));
            starvSeries.getData().add(new XYChart.Data<>(m.getPolicyId(), m.getStarvationCount()));
        }
        policyComparisonBarChart.getData().add(avgSeries);
        policyComparisonBarChart.getData().add(p95Series);
        policyComparisonBarChart.getData().add(starvSeries);
    }

    private void renderHeatmap(ParameterSweepReport report) {
        heatmapGrid.getChildren().clear();
        String policyId = heatmapPolicyCombo.getValue();
        ResearchMetric metric = heatmapMetricCombo.getValue() == null
                ? ResearchMetric.AVG_WAIT : heatmapMetricCombo.getValue();
        if (policyId == null || report.combinationResults().isEmpty()) {
            heatmapTitleLabel.setText("Heatmap Matrix (no data)");
            return;
        }
        HeatmapMatrixData matrix = HeatmapMatrixData.build(report, policyId, metric.getLabel(), metric::extract);
        heatmapTitleLabel.setText(matrix.title());

        // Column headers (Row 0, cols 1..N)
        Label corner = new Label(matrix.yAxisLabel() + " \\ " + matrix.xAxisLabel());
        corner.getStyleClass().add("heatmap-axis-label");
        heatmapGrid.add(corner, 0, 0);

        for (int xi = 0; xi < matrix.xLabels().size(); xi++) {
            Label xHdr = new Label(matrix.xLabels().get(xi));
            xHdr.getStyleClass().add("heatmap-axis-label");
            xHdr.setMaxWidth(Double.MAX_VALUE);
            xHdr.setAlignment(Pos.CENTER);
            heatmapGrid.add(xHdr, xi + 1, 0);
        }

        double min = matrix.minVal();
        double max = matrix.maxVal();
        double span = Math.max(1e-9, max - min);

        for (int yi = 0; yi < matrix.yLabels().size(); yi++) {
            Label yHdr = new Label(matrix.yLabels().get(yi));
            yHdr.getStyleClass().add("heatmap-axis-label");
            heatmapGrid.add(yHdr, 0, yi + 1);

            for (int xi = 0; xi < matrix.xLabels().size(); xi++) {
                Double val = matrix.values()[yi][xi];
                Integer comboIdx = matrix.combinationIndices()[yi][xi];
                String text = val == null ? "—"
                        : (metric == ResearchMetric.JAINS_INDEX ? String.format(Locale.US, "%.3f", val)
                        : String.format(Locale.US, "%.1f", val));

                VBox cell = new VBox();
                cell.setPrefSize(96, 44);
                cell.getStyleClass().add("heatmap-cell");
                Label valLbl = new Label(text);
                valLbl.setStyle("-fx-font-weight: 700; -fx-font-size: 11.5px; -fx-text-fill: #0F172A;");
                cell.getChildren().add(valLbl);

                if (val != null) {
                    double norm = (val - min) / span;
                    double goodness = metric.isHigherIsBetter() ? norm : (1.0 - norm);
                    cell.setStyle("-fx-background-color: " + colorForGoodness(goodness) + ";");

                    String detail = String.format(Locale.US, "%s | X=%s, Y=%s -> %s = %.4f (Combo #%d)",
                            policyId, matrix.xLabels().get(xi), matrix.yLabels().get(yi),
                            metric.getLabel(), val, comboIdx != null ? comboIdx : -1);
                    Tooltip.install(cell, new Tooltip(detail));
                    cell.setOnMouseEntered(e -> heatmapHoverLabel.setText(detail));
                    if (comboIdx != null) {
                        int targetIdx = comboIdx;
                        cell.setOnMouseClicked(e -> drillToCombinationIndex(targetIdx));
                    }
                } else {
                    cell.setStyle("-fx-background-color: #F1F5F9;");
                }
                heatmapGrid.add(cell, xi + 1, yi + 1);
            }
        }
    }

    private void renderParetoSection(ParameterSweepReport report) {
        paretoScatterChart.getData().clear();
        List<ParetoCandidate> all = report.paretoCandidates();
        long effCount = all.stream().filter(ParetoCandidate::paretoEfficient).count();
        paretoSummaryLabel.setText(effCount + " Pareto-Efficient / " + all.size() + " Total Evaluated");

        boolean onlyEff = cbParetoOnly.isSelected();
        List<ParetoCandidate> visible = onlyEff
                ? all.stream().filter(ParetoCandidate::paretoEfficient).toList()
                : all;
        paretoRows.setAll(visible);

        XYChart.Series<Number, Number> effSeries = new XYChart.Series<>();
        effSeries.setName("Pareto-Efficient ★");
        XYChart.Series<Number, Number> domSeries = new XYChart.Series<>();
        domSeries.setName("Dominated");

        for (ParetoCandidate pc : all) {
            if (pc.averageWaitingSeconds() == null || pc.jainsFairnessIndex() == null) {
                continue;
            }
            XYChart.Data<Number, Number> pt = new XYChart.Data<>(pc.averageWaitingSeconds(), pc.jainsFairnessIndex());
            if (pc.paretoEfficient()) {
                effSeries.getData().add(pt);
            } else {
                domSeries.getData().add(pt);
            }
        }
        paretoScatterChart.getData().add(domSeries);
        paretoScatterChart.getData().add(effSeries);
    }

    private void renderDrillDownCombination(ParameterSweepCombinationResult sel) {
        if (sel == null) {
            drillPolicyRows.clear();
            drillComboMetaLabel.setText("Select an executed parameter combination to inspect full metrics.");
            return;
        }
        ParameterCombination c = sel.combination();
        drillComboMetaLabel.setText(String.format(Locale.US,
                "Combination #%d: %s  |  Weights (wU=%.3f, wA=%.3f, wF=%.3f)  |  Load=%.2fx  |  Resources=%d (Offline=%d)  |  Duration=%.2fx",
                c.combinationIndex(), c.label(), c.urgencyWeight(), c.agingWeight(), c.fairnessDebtWeight(),
                c.arrivalLoadMultiplier(), c.resourceCount(), c.offlineResourceCount(), c.durationMultiplier()));
        drillPolicyRows.setAll(sel.experimentReport().policyResults());
    }

    private void drillToCombinationIndex(int comboIndex) {
        if (displayedReport == null) {
            return;
        }
        displayedReport.combinationResults().stream()
                .filter(cr -> cr.combination().combinationIndex() == comboIndex)
                .findFirst()
                .ifPresent(cr -> {
                    drillComboSelector.setValue(cr);
                    renderDrillDownCombination(cr);
                    renderPolicyComparisonBar(cr);
                    researchTabPane.getSelectionModel().select(3); // Drill-down tab
                });
    }

    private record ConfigBundle(
            ParameterSweepConfig config,
            SimulationWorkload baseWorkload,
            List<ExperimentRunner.PolicyEntry> policyEntries,
            ResourceSelectionPolicy resourceSelectionPolicy) {
    }

    private ConfigBundle parseConfigBundle() {
        DomainProfile domain = domainCombo.getValue();
        ScenarioChoice scenarioChoice = scenarioCombo.getValue();
        StoredWeightProfile weightOpt = baseWeightProfileCombo.getValue();
        PolicyCatalog.ResourcePolicyOption resOpt = resourceStrategyCombo.getValue();
        ParameterSweepType sweepType = sweepTypeCombo.getValue();
        WeightCriterion criterion = weightCriterionCombo.getValue();
        ExperimentMode mode = modeCombo.getValue() == null ? ExperimentMode.DETERMINISTIC : modeCombo.getValue();

        if (domain == null || scenarioChoice == null || weightOpt == null || resOpt == null || sweepType == null) {
            throw new IllegalArgumentException("Domain, scenario, sweep type, weight profile, and resource strategy must be selected.");
        }

        List<ExperimentRunner.PolicyEntry> policyEntries = collectSelectedPolicies();
        if (policyEntries.isEmpty()) {
            throw new IllegalArgumentException("Select at least one scheduling policy checkbox.");
        }

        SimulationWorkload baseWorkload;
        String scenarioId;
        String scenarioName;
        if (scenarioChoice instanceof CustomScenarioChoice custom) {
            baseWorkload = custom.scenario().toSimulationWorkload(domain);
            scenarioId = custom.scenario().scenarioId();
            scenarioName = custom.scenario().name();
        } else {
            baseWorkload = SimulationWorkload.fromDomainProfile(domain);
            scenarioId = "sample-" + domain.getDomainId();
            scenarioName = domain.getDomainName() + " Illustrative Sample";
        }

        WeightProfile wp = weightOpt.profile();
        String name = sweepNameField.getText() == null || sweepNameField.getText().isBlank()
                ? sweepType.getDisplayName() + " Study"
                : sweepNameField.getText().trim();

        ParameterSweepConfig config = new ParameterSweepConfig(
                "sweep-" + UUID.randomUUID().toString().substring(0, 8),
                name,
                domain.getDomainId(),
                domain.getDomainName(),
                scenarioId,
                scenarioName,
                sweepType,
                criterion == null ? WeightCriterion.URGENCY : criterion,
                parseDoubleCsv(singleWeightValuesField.getText(), "Single Weight Values"),
                Double.parseDouble(weightGridStepField.getText().trim()),
                parseDoubleCsv(arrivalLoadsField.getText(), "Arrival Load Multipliers"),
                parseIntCsv(resourceCapacitiesField.getText(), "Resource Capacities"),
                parseDoubleCsv(durationMultipliersField.getText(), "Duration Multipliers"),
                Integer.parseInt(offlineCountField.getText().trim()),
                policyEntries.stream().map(ExperimentRunner.PolicyEntry::policyId).toList(),
                resOpt.createPolicy().getName(),
                wp.getProfileId(),
                wp.getLabel(),
                wp.getUrgencyWeight(),
                wp.getAgingWeight(),
                wp.getFairnessDebtWeight(),
                Long.parseLong(agingSatField.getText().trim()),
                Integer.parseInt(maxDebtField.getText().trim()),
                mode,
                Integer.parseInt(repetitionsField.getText().trim()),
                Long.parseLong(seedField.getText().trim()),
                Double.parseDouble(urgentThresholdField.getText().trim()),
                Long.parseLong(starvationThresholdField.getText().trim()),
                mode == ExperimentMode.SEEDED_STOCHASTIC
                        ? Double.parseDouble(arrivalVarField.getText().trim()) : 0.0,
                mode == ExperimentMode.SEEDED_STOCHASTIC
                        ? Double.parseDouble(durationVarField.getText().trim()) : 0.0,
                Integer.parseInt(maxCombosField.getText().trim()));

        return new ConfigBundle(config, baseWorkload, policyEntries, resOpt.createPolicy());
    }

    private List<ExperimentRunner.PolicyEntry> collectSelectedPolicies() {
        List<ExperimentRunner.PolicyEntry> list = new ArrayList<>();
        if (cbAfas.isSelected()) {
            addPolicy(list, PolicyCatalog.SchedulingPolicyOption.FAIRQUEUE_AFAS);
        }
        if (cbFcfs.isSelected()) {
            addPolicy(list, PolicyCatalog.SchedulingPolicyOption.FCFS);
        }
        if (cbStaticPriority.isSelected()) {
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

    private void configureCombos() {
        domainCombo.setCellFactory(l -> new ListCell<>() {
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

        scenarioCombo.setCellFactory(l -> new ListCell<>() {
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

        sweepTypeCombo.setItems(FXCollections.observableArrayList(ParameterSweepType.values()));
        sweepTypeCombo.setValue(ParameterSweepType.WEIGHT_SINGLE_VARIABLE);

        weightCriterionCombo.setItems(FXCollections.observableArrayList(WeightCriterion.values()));
        weightCriterionCombo.setValue(WeightCriterion.URGENCY);

        baseWeightProfileCombo.setCellFactory(l -> new ListCell<>() {
            @Override
            protected void updateItem(StoredWeightProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.profile().getLabel() + " [" + item.origin().name() + "]");
            }
        });
        baseWeightProfileCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(StoredWeightProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.profile().getLabel() + " [" + item.origin().name() + "]");
            }
        });

        resourceStrategyCombo.setItems(FXCollections.observableArrayList(PolicyCatalog.ResourcePolicyOption.values()));
        resourceStrategyCombo.setValue(PolicyCatalog.ResourcePolicyOption.CAPABILITY_SPECIFICITY);

        modeCombo.setItems(FXCollections.observableArrayList(ExperimentMode.values()));
        modeCombo.setValue(ExperimentMode.DETERMINISTIC);

        chartMetricCombo.setItems(FXCollections.observableArrayList(ResearchMetric.values()));
        chartMetricCombo.setValue(ResearchMetric.AVG_WAIT);

        heatmapMetricCombo.setItems(FXCollections.observableArrayList(ResearchMetric.values()));
        heatmapMetricCombo.setValue(ResearchMetric.AVG_WAIT);

        drillComboSelector.setCellFactory(l -> new ListCell<>() {
            @Override
            protected void updateItem(ParameterSweepCombinationResult item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null
                        : "#" + item.combination().combinationIndex() + " · " + item.combination().label());
            }
        });
        drillComboSelector.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(ParameterSweepCombinationResult item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null
                        : "#" + item.combination().combinationIndex() + " · " + item.combination().label());
            }
        });
    }

    private void configureTablesAndLists() {
        pColStatus.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().paretoEfficient() ? "Efficient ★" : "Dominated"));
        pColCombo.setCellValueFactory(d -> new SimpleStringProperty(
                "#" + d.getValue().combinationIndex() + " " + d.getValue().combinationLabel()));
        pColPolicy.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().policyId()));
        pColAvgWait.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getAverageWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A")));
        pColP95.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getP95WaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A")));
        pColStarved.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().starvationCount())));
        pColJain.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getJainsFairnessIndex().map(v -> String.format("%.4f", v)).orElse("N/A")));
        pColThroughput.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getThroughputPerHour().map(v -> String.format("%.1f", v)).orElse("N/A")));
        pColNote.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().dominanceSummary()));
        paretoTable.setItems(paretoRows);
        paretoTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            if (n != null && displayedReport != null) {
                displayedReport.combinationResults().stream()
                        .filter(cr -> cr.combination().combinationIndex() == n.combinationIndex())
                        .findFirst()
                        .ifPresent(cr -> {
                            drillComboSelector.setValue(cr);
                            renderDrillDownCombination(cr);
                        });
            }
        });

        dColPolicy.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getPolicyName()));
        dColDone.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getCompletedRequests() + "/" + d.getValue().getTotalRequests()));
        dColAvgWait.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getAverageWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A")));
        dColMedWait.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMedianWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A")));
        dColP95.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getP95WaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A")));
        dColMax.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMaxWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A")));
        dColUrgent.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getUrgentResponseTimeSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A")));
        dColStarved.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getStarvationCount())));
        dColJain.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getJainsFairnessIndex().map(v -> String.format("%.4f", v)).orElse("N/A")));
        dColUtil.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatUtilization(
                        d.getValue().getAvailableCapacityUtilizationRatio()
                                .or(() -> d.getValue().getResourceUtilizationRatio()))));
        dColBypasses.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getTotalBypasses())));
        drillPolicyTable.setItems(drillPolicyRows);

        insightsListView.setItems(insightRows);
        savedSweepsListView.setItems(savedSweeps);
        savedSweepsListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(ParameterSweepReport item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item.sweepName() + " [" + item.config().sweepType().name()
                            + " · " + item.combinationResults().size() + " combos · "
                            + item.config().mode().name() + "]");
                }
            }
        });
        savedSweepsListView.getSelectionModel().selectedItemProperty().addListener((obs, o, sel) -> {
            deleteSweepBtn.setDisable(sel == null);
            if (sel != null) {
                displayReport(sel, false);
            }
        });
    }

    private static List<Double> parseDoubleCsv(String raw, String fieldLabel) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(fieldLabel + " cannot be empty.");
        }
        String[] parts = raw.split(",");
        List<Double> values = new ArrayList<>(parts.length);
        for (String p : parts) {
            String trimmed = p.trim();
            if (!trimmed.isEmpty()) {
                values.add(Double.parseDouble(trimmed));
            }
        }
        if (values.isEmpty()) {
            throw new IllegalArgumentException(fieldLabel + " must specify at least one numeric value.");
        }
        return values;
    }

    private static List<Integer> parseIntCsv(String raw, String fieldLabel) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(fieldLabel + " cannot be empty.");
        }
        String[] parts = raw.split(",");
        List<Integer> values = new ArrayList<>(parts.length);
        for (String p : parts) {
            String trimmed = p.trim();
            if (!trimmed.isEmpty()) {
                values.add(Integer.parseInt(trimmed));
            }
        }
        if (values.isEmpty()) {
            throw new IllegalArgumentException(fieldLabel + " must specify at least one integer value.");
        }
        return values;
    }

    private static String colorForGoodness(double goodness) {
        double g = Math.max(0.0, Math.min(1.0, goodness));
        // Blend soft red (#FECACA) -> amber (#FEF3C7) -> teal/green (#CCFBF1 / #99F6E4)
        int r, gr, b;
        if (g >= 0.5) {
            double t = (g - 0.5) * 2.0;
            r = (int) Math.round(254 + (153 - 254) * t);
            gr = (int) Math.round(243 + (246 - 243) * t);
            b = (int) Math.round(199 + (228 - 199) * t);
        } else {
            double t = g * 2.0;
            r = (int) Math.round(254);
            gr = (int) Math.round(202 + (243 - 202) * t);
            b = (int) Math.round(202 + (199 - 202) * t);
        }
        return String.format("#%02X%02X%02X", r, gr, b);
    }

    private static String shortenLabel(String label) {
        if (label == null || label.length() <= 24) {
            return label == null ? "" : label;
        }
        return label.substring(0, 21) + "...";
    }

    private File chooseTargetFile(String title, String initialName, String extDesc, String extPattern) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.setInitialFileName(initialName);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(extDesc, extPattern));
        Window owner = savedSweepsListView.getScene() != null ? savedSweepsListView.getScene().getWindow() : null;
        return chooser.showSaveDialog(owner);
    }

    private static String sanitizeFilename(String raw) {
        String s = raw == null ? "research-sweep" : raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-");
        return s.isBlank() ? "research-sweep" : s;
    }

    private void notifyStatus(String message, boolean error) {
        if (statusNotifier != null) {
            statusNotifier.accept((error ? "ERROR|" : "OK|") + message);
        }
    }

    private static void dispatchFx(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }
}
