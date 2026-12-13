package com.fairqueue.demo.controller;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.AgingDebtPolicy;
import com.fairqueue.core.algorithm.AgingOnlyPolicy;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.demo.view.FormattingHelper;
import com.fairqueue.simulation.PolicyComparisonMetrics;
import com.fairqueue.simulation.PolicyComparisonTarget;
import com.fairqueue.simulation.SimulationWorkload;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Controller for the Policy Comparison workspace executing identical workloads deterministically
 * across multiple scheduling policies and weight profiles.
 */
public final class PolicyComparisonController implements ApplicationSession.SessionObserver {

    public record WorkloadChoice(String label, SimulationWorkload workload) {
        @Override
        public String toString() {
            return label;
        }
    }

    private ApplicationSession session;
    private Consumer<String> statusNotifier;

    private final ObservableList<WorkloadChoice> workloadChoices = FXCollections.observableArrayList();
    private final ObservableList<WeightProfile> extraWeightProfiles = FXCollections.observableArrayList();
    private final ObservableList<PolicyComparisonMetrics> comparisonRows = FXCollections.observableArrayList();

    @FXML private ComboBox<WorkloadChoice> workloadCombo;
    @FXML private ComboBox<WeightProfile> extraWeightCombo;

    @FXML private CheckBox fcfsCheck;
    @FXML private CheckBox staticCheck;
    @FXML private CheckBox agingOnlyCheck;
    @FXML private CheckBox agingDebtCheck;
    @FXML private CheckBox afasCheck;
    @FXML private CheckBox extraAfasCheck;

    @FXML private TableView<PolicyComparisonMetrics> comparisonTable;
    @FXML private TableColumn<PolicyComparisonMetrics, String> cmpNameCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> cmpWeightsCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> cmpCompletedCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> cmpWaitingCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> cmpAvgWaitCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> cmpMaxWaitCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> cmpUtilCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> cmpBypassesCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> cmpDebtAccruedCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> cmpMaxDebtCol;

    @FXML private BarChart<String, Number> waitingChart;
    @FXML private BarChart<String, Number> fairnessChart;
    @FXML private Label distributionDetailLabel;

    @FXML
    public void initialize() {
        cmpNameCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getTargetName()));
        cmpWeightsCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getWeightSummary()));
        cmpCompletedCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getRequestsCompleted() + " / " + d.getValue().getTotalRequests()));
        cmpWaitingCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.valueOf(d.getValue().getRequestsWaiting())));
        cmpAvgWaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getAverageWaitingDuration().map(FormattingHelper::formatDuration).orElse("—")));
        cmpMaxWaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMaxWaitingDuration().map(FormattingHelper::formatDuration).orElse("—")));
        cmpUtilCol.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatUtilization(d.getValue().getResourceUtilizationRatio())));
        cmpBypassesCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.valueOf(d.getValue().getTotalBypasses())));
        cmpDebtAccruedCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.valueOf(d.getValue().getTotalDebtAccrued())));
        cmpMaxDebtCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.valueOf(d.getValue().getMaxFairnessDebtObserved())));
        comparisonTable.setItems(comparisonRows);

        comparisonTable.getSelectionModel().selectedItemProperty()
                .addListener((obs, o, n) -> renderDistributionDetails(n));

        extraWeightCombo.setItems(extraWeightProfiles);
        extraWeightCombo.setCellFactory(list -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(WeightProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getLabel());
            }
        });
        extraWeightCombo.setButtonCell(new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(WeightProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getLabel());
            }
        });
    }

    public void bind(ApplicationSession session, Consumer<String> statusNotifier) {
        this.session = session;
        this.statusNotifier = statusNotifier;
        this.session.addObserver(this);

        List<WorkloadChoice> choices = new ArrayList<>();
        choices.add(new WorkloadChoice(
                "Contention Stress Workload (10 Requests, Shared Resources — Illustrative)",
                buildContentionWorkload()));
        for (DomainProfile domain : session.listDomainProfiles()) {
            choices.add(new WorkloadChoice(
                    domain.getDomainName() + " — Illustrative Workload",
                    SimulationWorkload.fromDomainProfile(domain)));
        }
        workloadChoices.setAll(choices);
        workloadCombo.setItems(workloadChoices);
        workloadCombo.getSelectionModel().selectFirst();

        extraWeightProfiles.setAll(session.getSavedWeightProfiles());
        if (!extraWeightProfiles.isEmpty()) {
            extraWeightCombo.getSelectionModel().selectFirst();
        }
    }

    @Override
    public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
        // Policy comparison runs on isolated deterministic workloads.
    }

    @Override
    public void onWeightProfilesChanged(List<WeightProfile> profiles) {
        WeightProfile selected = extraWeightCombo.getValue();
        extraWeightProfiles.setAll(profiles);
        if (selected != null && profiles.contains(selected)) {
            extraWeightCombo.setValue(selected);
        } else if (!profiles.isEmpty()) {
            extraWeightCombo.getSelectionModel().selectFirst();
        }
    }

    @FXML
    private void handleRunComparison() {
        if (session == null || workloadCombo.getValue() == null) {
            return;
        }
        List<PolicyComparisonTarget> targets = buildSelectedTargets();
        if (targets.isEmpty()) {
            notifyStatus("Select at least one scheduling policy to compare.", true);
            return;
        }
        SimulationWorkload workload = workloadCombo.getValue().workload();
        session.runAsync(
                () -> session.runPolicyComparison(workload, targets),
                results -> {
                    comparisonRows.setAll(results);
                    renderCharts(results);
                    if (!results.isEmpty()) {
                        comparisonTable.getSelectionModel().selectFirst();
                    }
                    notifyStatus("Compared " + results.size() + " policies on identical workload '"
                            + workload.getTitle() + "'.", false);
                },
                err -> notifyStatus("Comparison failed: " + err.getMessage(), true)
        );
    }

    public List<PolicyComparisonMetrics> runComparisonSynchronouslyForTest() {
        SimulationWorkload workload = workloadCombo.getValue().workload();
        List<PolicyComparisonMetrics> results = session.runPolicyComparison(workload, buildSelectedTargets());
        comparisonRows.setAll(results);
        renderCharts(results);
        return results;
    }

    private List<PolicyComparisonTarget> buildSelectedTargets() {
        List<PolicyComparisonTarget> targets = new ArrayList<>();
        if (fcfsCheck.isSelected()) {
            targets.add(new PolicyComparisonTarget("FCFS", new FcfsPolicy()));
        }
        if (staticCheck.isSelected()) {
            targets.add(new PolicyComparisonTarget("Static Priority", new StaticPriorityPolicy()));
        }
        if (agingOnlyCheck.isSelected()) {
            targets.add(new PolicyComparisonTarget("Aging Only", new AgingOnlyPolicy()));
        }
        if (agingDebtCheck.isSelected()) {
            targets.add(new PolicyComparisonTarget("Aging + Debt", new AgingDebtPolicy()));
        }
        if (afasCheck.isSelected()) {
            WeightProfile activeWeights = session.getProfile().getWeightProfile();
            targets.add(new PolicyComparisonTarget("FairQueue AFAS (Active)", new FairQueuePolicy(), activeWeights));
        }
        if (extraAfasCheck.isSelected() && extraWeightCombo.getValue() != null) {
            WeightProfile extra = extraWeightCombo.getValue();
            targets.add(new PolicyComparisonTarget("AFAS: " + extra.getLabel(), new FairQueuePolicy(), extra));
        }
        return targets;
    }

    private void renderCharts(List<PolicyComparisonMetrics> results) {
        waitingChart.getData().clear();
        XYChart.Series<String, Number> avgSeries = new XYChart.Series<>();
        avgSeries.setName("Avg Wait (s)");
        XYChart.Series<String, Number> maxSeries = new XYChart.Series<>();
        maxSeries.setName("Max Wait (s)");

        fairnessChart.getData().clear();
        XYChart.Series<String, Number> bypassSeries = new XYChart.Series<>();
        bypassSeries.setName("Total Bypasses");
        XYChart.Series<String, Number> debtSeries = new XYChart.Series<>();
        debtSeries.setName("Total Debt Accrued");

        for (PolicyComparisonMetrics m : results) {
            double avgSec = m.getAverageWaitingDuration().map(d -> d.toMillis() / 1000.0).orElse(0.0);
            double maxSec = m.getMaxWaitingDuration().map(d -> d.toMillis() / 1000.0).orElse(0.0);
            avgSeries.getData().add(new XYChart.Data<>(m.getTargetName(), avgSec));
            maxSeries.getData().add(new XYChart.Data<>(m.getTargetName(), maxSec));

            bypassSeries.getData().add(new XYChart.Data<>(m.getTargetName(), m.getTotalBypasses()));
            debtSeries.getData().add(new XYChart.Data<>(m.getTargetName(), m.getTotalDebtAccrued()));
        }

        waitingChart.getData().add(avgSeries);
        waitingChart.getData().add(maxSeries);
        fairnessChart.getData().add(bypassSeries);
        fairnessChart.getData().add(debtSeries);
    }

    private void renderDistributionDetails(PolicyComparisonMetrics m) {
        if (m == null) {
            distributionDetailLabel.setText("Run a comparison and select a policy row to inspect allocation distribution.");
            return;
        }
        String catDist = formatMap(m.getAllocationDistributionByCategory());
        String resDist = formatMap(m.getAllocationDistributionByResource());
        distributionDetailLabel.setText(String.format(
                "%s (%s) — Requests w/ Debt: %d/%d  |  Span: %s  |  By Category: %s  |  By Resource: %s",
                m.getTargetName(),
                m.getPolicyName(),
                m.getRequestsWithDebtCount(),
                m.getTotalRequests(),
                FormattingHelper.formatDuration(m.getTotalSimulationSpan()),
                catDist,
                resDist));
    }

    private static String formatMap(Map<String, Long> map) {
        if (map.isEmpty()) {
            return "None";
        }
        return map.entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining(", "));
    }

    private static SimulationWorkload buildContentionWorkload() {
        return com.fairqueue.app.service.FairQueueApplicationService.createContentionStressWorkload();
    }

    private void notifyStatus(String message, boolean error) {
        if (statusNotifier != null) {
            statusNotifier.accept((error ? "ERROR|" : "OK|") + message);
        }
    }
}
