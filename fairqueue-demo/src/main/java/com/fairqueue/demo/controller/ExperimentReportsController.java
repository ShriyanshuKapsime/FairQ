package com.fairqueue.demo.controller;

import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.demo.view.FormattingHelper;
import com.fairqueue.simulation.ExperimentConfig;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.PolicyExperimentMetrics;
import com.fairqueue.simulation.PolicyRepetitionMetrics;
import com.fairqueue.simulation.ResourceAnalytics;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;

/**
 * Controller for the Experiment Reports &amp; Export workspace.
 */
public final class ExperimentReportsController implements ApplicationSession.SessionObserver {

    private static final DateTimeFormatter TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z").withZone(ZoneId.systemDefault());

    private ApplicationSession session;
    private Consumer<String> statusNotifier;

    private final ObservableList<ExperimentReport> savedReports = FXCollections.observableArrayList();
    private final ObservableList<PolicyExperimentMetrics> policyRows = FXCollections.observableArrayList();
    private final ObservableList<PolicyRepetitionMetrics> repetitionRows = FXCollections.observableArrayList();
    private final ObservableList<String> observationRows = FXCollections.observableArrayList();
    private final ObservableList<ResourceAnalytics> resourceRows = FXCollections.observableArrayList();

    @FXML private ListView<ExperimentReport> reportsListView;
    @FXML private Button exportCsvBtn;
    @FXML private Button exportPdfBtn;
    @FXML private Button deleteReportBtn;

    @FXML private Label reportTitleLabel;
    @FXML private Label reportMetaLabel;
    @FXML private Label reportConfigLabel;
    @FXML private Label reportDefinitionsLabel;

    @FXML private TableView<PolicyExperimentMetrics> reportPoliciesTable;
    @FXML private TableColumn<PolicyExperimentMetrics, String> colPolName;
    @FXML private TableColumn<PolicyExperimentMetrics, String> colPolCompleted;
    @FXML private TableColumn<PolicyExperimentMetrics, String> colPolAvgWait;
    @FXML private TableColumn<PolicyExperimentMetrics, String> colPolMedWait;
    @FXML private TableColumn<PolicyExperimentMetrics, String> colPolP95Wait;
    @FXML private TableColumn<PolicyExperimentMetrics, String> colPolMaxWait;
    @FXML private TableColumn<PolicyExperimentMetrics, String> colPolUrgent;
    @FXML private TableColumn<PolicyExperimentMetrics, String> colPolStarv;
    @FXML private TableColumn<PolicyExperimentMetrics, String> colPolJains;
    @FXML private TableColumn<PolicyExperimentMetrics, String> colPolBypasses;
    @FXML private TableColumn<PolicyExperimentMetrics, String> colPolUtil;

    @FXML private ComboBox<PolicyExperimentMetrics> repPolicyCombo;
    @FXML private Label reportAggregateLabel;
    @FXML private TableView<PolicyRepetitionMetrics> reportRepetitionsTable;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> rRepIdxCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> rRepSeedCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> rRepAvgCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> rRepMedCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> rRepP95Col;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> rRepMaxCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> rRepStarvCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> rRepJainCol;
    @FXML private TableColumn<PolicyRepetitionMetrics, String> rRepBypCol;

    @FXML private ListView<String> observationsListView;
    @FXML private TableView<ResourceAnalytics> reportResourcesTable;
    @FXML private TableColumn<ResourceAnalytics, String> colResId;
    @FXML private TableColumn<ResourceAnalytics, String> colResUtil;
    @FXML private TableColumn<ResourceAnalytics, String> colResAlloc;

    @FXML private BarChart<String, Number> reportWaitChart;
    @FXML private BarChart<String, Number> reportFairnessChart;

    @FXML
    public void initialize() {
        reportsListView.setItems(savedReports);
        reportsListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(ExperimentReport item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item.experimentName() + " [" + item.config().mode().name() + " · " + item.config().domainName() + "]");
                }
            }
        });
        reportsListView.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> renderReport(n));

        repPolicyCombo.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(PolicyExperimentMetrics item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getPolicyName());
            }
        });
        repPolicyCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(PolicyExperimentMetrics item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getPolicyName());
            }
        });
        repPolicyCombo.setOnAction(e -> renderSelectedPolicyDetails(repPolicyCombo.getValue()));

        colPolName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getPolicyName()));
        colPolCompleted.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getCompletedRequests() + "/" + d.getValue().getTotalRequests()));
        colPolAvgWait.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getAverageWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        colPolMedWait.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMedianWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        colPolP95Wait.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getP95WaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        colPolMaxWait.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMaxWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        colPolUrgent.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getUrgentResponseTimeSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        colPolStarv.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getStarvationCount())));
        colPolJains.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getJainsFairnessIndex().map(v -> String.format("%.4f", v)).orElse("Unavailable")));
        colPolBypasses.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getTotalBypasses())));
        colPolUtil.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatUtilization(
                        d.getValue().getAvailableCapacityUtilizationRatio()
                                .or(() -> d.getValue().getResourceUtilizationRatio()))));
        reportPoliciesTable.setItems(policyRows);

        rRepIdxCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().repetitionIndex())));
        rRepSeedCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().repetitionSeed())));
        rRepAvgCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getAverageWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        rRepMedCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMedianWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        rRepP95Col.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getP95WaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        rRepMaxCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMaxWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("Unavailable")));
        rRepStarvCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().starvationCount())));
        rRepJainCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getJainsFairnessIndex().map(v -> String.format("%.4f", v)).orElse("Unavailable")));
        rRepBypCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().totalBypasses())));
        reportRepetitionsTable.setItems(repetitionRows);

        observationsListView.setItems(observationRows);

        colResId.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().resourceId() + " (" + d.getValue().displayName() + ")"));
        colResUtil.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatUtilization(d.getValue().getUtilizationRatio())));
        colResAlloc.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().allocationCount())));
        reportResourcesTable.setItems(resourceRows);
    }

    public void bind(ApplicationSession session, Consumer<String> statusNotifier) {
        this.session = session;
        this.statusNotifier = statusNotifier;
        this.session.addObserver(this);
        onExperimentsChanged(session.getSavedExperiments());
    }

    @Override
    public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
        // Experiment Reports listens to saved experiment updates.
    }

    @Override
    public void onExperimentsChanged(List<ExperimentReport> reports) {
        ExperimentReport prev = reportsListView.getSelectionModel().getSelectedItem();
        savedReports.setAll(reports);
        if (prev != null && reports.contains(prev)) {
            reportsListView.getSelectionModel().select(prev);
        } else if (!savedReports.isEmpty()) {
            reportsListView.getSelectionModel().selectFirst();
        } else {
            renderReport(null);
        }
    }

    @FXML
    private void handleExportCsv() {
        ExperimentReport selected = reportsListView.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        File target = chooseTargetFile("Export Experiment Report as CSV",
                sanitizeFilename(selected.experimentName()) + ".csv",
                "CSV Files", "*.csv");
        if (target == null) {
            return;
        }
        try {
            session.exportReportCsv(selected, target.toPath());
            notifyStatus("Exported CSV report to '" + target.getAbsolutePath() + "'.", false);
        } catch (IOException ex) {
            notifyStatus("CSV export failed: " + ex.getMessage(), true);
        }
    }

    @FXML
    private void handleExportPdf() {
        ExperimentReport selected = reportsListView.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        File target = chooseTargetFile("Export Experiment Report as PDF",
                sanitizeFilename(selected.experimentName()) + ".pdf",
                "PDF Documents", "*.pdf");
        if (target == null) {
            return;
        }
        try {
            session.exportReportPdf(selected, target.toPath());
            notifyStatus("Exported PDF report to '" + target.getAbsolutePath() + "'.", false);
        } catch (IOException ex) {
            notifyStatus("PDF export failed: " + ex.getMessage(), true);
        }
    }

    @FXML
    private void handleDeleteReport() {
        ExperimentReport selected = reportsListView.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        session.deleteExperimentReport(selected.experimentId());
        notifyStatus("Deleted experiment report '" + selected.experimentName() + "'.", false);
    }

    private void renderReport(ExperimentReport report) {
        boolean hasReport = report != null;
        exportCsvBtn.setDisable(!hasReport);
        exportPdfBtn.setDisable(!hasReport);
        deleteReportBtn.setDisable(!hasReport);

        if (report == null) {
            reportTitleLabel.setText("Select or Save an Experiment Report");
            reportMetaLabel.setText("—");
            reportConfigLabel.setText("Run and save an experiment in Experiment Lab to view its full report here.");
            reportDefinitionsLabel.setText("P95 & Jain's Fairness definitions appear here.");
            reportAggregateLabel.setText("Select a policy to inspect min/max/mean/stdDev and individual repetitions.");
            policyRows.clear();
            repetitionRows.clear();
            observationRows.clear();
            resourceRows.clear();
            reportWaitChart.getData().clear();
            reportFairnessChart.getData().clear();
            return;
        }

        ExperimentConfig cfg = report.config();
        reportTitleLabel.setText(report.experimentName() + " [" + report.experimentId() + "]");
        reportMetaLabel.setText("Executed: " + TS_FMT.format(report.executedAt())
                + "  |  Mode: " + cfg.mode().name()
                + "  |  Domain: " + cfg.domainName()
                + "  |  Scenario: " + cfg.scenarioName()
                + "  |  " + report.workloadSummary());
        reportConfigLabel.setText(String.format(
                "Weights (%s): wU=%.3f, wA=%.3f, wF=%.3f  |  Aging Sat: %ds  |  Dmax: %d  |  Urgent >= %.2f  |  Starvation >= %ds  |  Reps: %d  |  Seed: %d",
                cfg.weightProfileLabel(), cfg.urgencyWeight(), cfg.agingWeight(), cfg.fairnessDebtWeight(),
                cfg.agingSaturationSeconds(), cfg.maxDebt(), cfg.urgentThreshold(),
                cfg.starvationThresholdSeconds(), cfg.repetitions(), cfg.randomSeed()));
        reportDefinitionsLabel.setText(
                "Percentile: " + report.percentileMethodology() + "   |   Jain's Fairness: " + report.jainsFairnessDefinition());

        policyRows.setAll(report.policyResults());
        observationRows.setAll(report.observations());

        repPolicyCombo.setItems(policyRows);
        PolicyExperimentMetrics primary = report.policyResults().stream()
                .filter(m -> m.getPolicyName().contains("AFAS"))
                .findFirst()
                .orElse(report.policyResults().isEmpty() ? null : report.policyResults().getFirst());
        if (primary != null) {
            repPolicyCombo.setValue(primary);
            renderSelectedPolicyDetails(primary);
        } else {
            resourceRows.clear();
            repetitionRows.clear();
        }

        reportWaitChart.getData().clear();
        XYChart.Series<String, Number> avgWait = new XYChart.Series<>();
        avgWait.setName("Avg Wait (s)");
        XYChart.Series<String, Number> medWait = new XYChart.Series<>();
        medWait.setName("Median Wait (s)");
        XYChart.Series<String, Number> p95Wait = new XYChart.Series<>();
        p95Wait.setName("P95 Wait (s)");
        XYChart.Series<String, Number> maxWait = new XYChart.Series<>();
        maxWait.setName("Max Wait (s)");

        reportFairnessChart.getData().clear();
        XYChart.Series<String, Number> utilPct = new XYChart.Series<>();
        utilPct.setName("Avail Utilization (%)");
        XYChart.Series<String, Number> maxDebt = new XYChart.Series<>();
        maxDebt.setName("Max Fairness Debt");

        for (PolicyExperimentMetrics m : report.policyResults()) {
            avgWait.getData().add(new XYChart.Data<>(m.getPolicyName(), m.getAverageWaitingSeconds().orElse(0.0)));
            medWait.getData().add(new XYChart.Data<>(m.getPolicyName(), m.getMedianWaitingSeconds().orElse(0.0)));
            p95Wait.getData().add(new XYChart.Data<>(m.getPolicyName(), m.getP95WaitingSeconds().orElse(0.0)));
            maxWait.getData().add(new XYChart.Data<>(m.getPolicyName(), m.getMaxWaitingSeconds().orElse(0.0)));
            utilPct.getData().add(new XYChart.Data<>(m.getPolicyName(),
                    m.getAvailableCapacityUtilizationRatio()
                            .or(() -> m.getResourceUtilizationRatio())
                            .orElse(0.0) * 100.0));
            maxDebt.getData().add(new XYChart.Data<>(m.getPolicyName(), m.getMaxFairnessDebt()));
        }
        reportWaitChart.getData().add(avgWait);
        reportWaitChart.getData().add(medWait);
        reportWaitChart.getData().add(p95Wait);
        reportWaitChart.getData().add(maxWait);
        reportFairnessChart.getData().add(utilPct);
        reportFairnessChart.getData().add(maxDebt);
    }

    private void renderSelectedPolicyDetails(PolicyExperimentMetrics sel) {
        if (sel == null) {
            resourceRows.clear();
            repetitionRows.clear();
            reportAggregateLabel.setText("Select a policy to inspect min/max/mean/stdDev and individual repetitions.");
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
            reportAggregateLabel.setText(sel.getPolicyName() + " (" + sel.getRepetitionResults().size()
                    + " rep(s))  |  AvgWait: " + avg + "  |  P95Wait: " + p95 + "  |  Jain J: " + jain);
        }, () -> reportAggregateLabel.setText(sel.getPolicyName() + " — legacy v1 report (per-repetition aggregates unavailable)."));
    }

    private File chooseTargetFile(String title, String initialName, String extDesc, String extPattern) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.setInitialFileName(initialName);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(extDesc, extPattern));
        Window owner = reportsListView.getScene() != null ? reportsListView.getScene().getWindow() : null;
        return chooser.showSaveDialog(owner);
    }

    private static String sanitizeFilename(String raw) {
        String s = raw == null ? "experiment-report" : raw.toLowerCase().replaceAll("[^a-z0-9._-]+", "-");
        return s.isBlank() ? "experiment-report" : s;
    }

    private void notifyStatus(String message, boolean error) {
        if (statusNotifier != null) {
            statusNotifier.accept((error ? "ERROR|" : "OK|") + message);
        }
    }

    /**
     * Selects an existing report or inserts a transient drill-down report at the top of the list
     * and focuses it in the Experiment Reports workspace.
     */
    public void selectOrShowTransientReport(ExperimentReport report) {
        if (report == null) {
            return;
        }
        boolean exists = savedReports.stream()
                .anyMatch(r -> r.experimentId().equals(report.experimentId()));
        if (!exists) {
            savedReports.add(0, report);
        }
        ExperimentReport match = savedReports.stream()
                .filter(r -> r.experimentId().equals(report.experimentId()))
                .findFirst()
                .orElse(report);
        reportsListView.getSelectionModel().select(match);
        renderReport(match);
    }
}
