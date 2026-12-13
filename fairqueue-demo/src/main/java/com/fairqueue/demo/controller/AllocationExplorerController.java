package com.fairqueue.demo.controller;

import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.model.AllocationDecisionRecord;
import com.fairqueue.core.model.BypassedDebtUpdate;
import com.fairqueue.core.model.CandidateScoreBreakdown;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.demo.view.FormattingHelper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Controller for the Allocation Explorer workspace.
 *
 * <p>Displays immutable decision-time data recorded in {@link AllocationDecisionRecord} without
 * reconstructing historical scores from current mutable queue state.
 */
public final class AllocationExplorerController implements ApplicationSession.SessionObserver {

    private final ObservableList<AllocationDecisionRecord> decisionItems = FXCollections.observableArrayList();
    private final ObservableList<CandidateScoreBreakdown> candidateRows = FXCollections.observableArrayList();
    private final ObservableList<String> fairnessLines = FXCollections.observableArrayList();

    @FXML private ListView<AllocationDecisionRecord> decisionListView;
    @FXML private Label emptyStateLabel;

    // Decision Summary
    @FXML private Label summaryOppLabel;
    @FXML private Label summaryTimestampLabel;
    @FXML private Label summaryWinnerLabel;
    @FXML private Label summaryResourceLabel;
    @FXML private Label summaryPolicyLabel;
    @FXML private Label summaryReasonLabel;

    // Candidate Breakdown Table
    @FXML private TableView<CandidateScoreBreakdown> candidateTable;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candRankCol;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candIdCol;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candOutcomeCol;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candUrgencyCol;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candWuCol;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candAgingCol;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candWaCol;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candFairnessCol;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candWfCol;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candScoreCol;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candDebtCol;
    @FXML private TableColumn<CandidateScoreBreakdown, String> candCompatCol;
    @FXML private Label formulaExplanationLabel;

    // Compatibility & Fairness panels
    @FXML private Label compatAvailableLabel;
    @FXML private Label compatMatchedLabel;
    @FXML private Label compatSelectedLabel;
    @FXML private Label compatStrategyLabel;
    @FXML private ListView<String> fairnessExplanationList;

    @FXML
    public void initialize() {
        configureDecisionList();
        configureCandidateTable();
        fairnessExplanationList.setItems(fairnessLines);

        decisionListView.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldVal, newVal) -> renderDecision(newVal));
        candidateTable.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldVal, newVal) -> updateFormulaExplanation(newVal));
    }

    public void bind(ApplicationSession session) {
        session.addObserver(this);
        QueueSnapshot snapshot = session.getSnapshot();
        onSnapshotUpdated(snapshot, session.calculateMetrics(snapshot));
    }

    @Override
    public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
        Long selectedOpp = decisionListView.getSelectionModel().getSelectedItem() != null
                ? decisionListView.getSelectionModel().getSelectedItem().getOpportunityNumber()
                : null;

        List<AllocationDecisionRecord> reversed = new ArrayList<>(snapshot.getDecisionHistory());
        Collections.reverse(reversed);
        decisionItems.setAll(reversed);

        boolean empty = reversed.isEmpty();
        emptyStateLabel.setVisible(empty);
        emptyStateLabel.setManaged(empty);

        if (empty) {
            renderDecision(null);
            return;
        }

        if (selectedOpp != null) {
            reversed.stream()
                    .filter(r -> r.getOpportunityNumber() == selectedOpp)
                    .findFirst()
                    .ifPresentOrElse(
                            r -> decisionListView.getSelectionModel().select(r),
                            () -> decisionListView.getSelectionModel().selectFirst());
        } else {
            decisionListView.getSelectionModel().selectFirst();
        }
    }

    private void configureDecisionList() {
        decisionListView.setItems(decisionItems);
        decisionListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(AllocationDecisionRecord item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(String.format("#%d  [%s]  %s → %s",
                            item.getOpportunityNumber(),
                            FormattingHelper.formatTime(item.getTimestamp()),
                            item.getSelectedRequestId(),
                            item.getSelectedResourceId()));
                }
            }
        });
    }

    private void configureCandidateTable() {
        candRankCol.setCellValueFactory(d -> new SimpleStringProperty("#" + d.getValue().getRank()));
        candIdCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getRequestId()));
        candOutcomeCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().isSelected() ? "SELECTED" : "BYPASSED"));
        candUrgencyCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.format("%.3f", d.getValue().getUrgencyValue())));
        candWuCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.format("%.3f", d.getValue().getUrgencyWeight())));
        candAgingCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.format("%.3f", d.getValue().getAgingValue())));
        candWaCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.format("%.3f", d.getValue().getAgingWeight())));
        candFairnessCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.format("%.3f", d.getValue().getFairnessDebtValue())));
        candWfCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.format("%.3f", d.getValue().getFairnessWeight())));
        candScoreCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.format("%.4f", d.getValue().getFinalScore())));
        candDebtCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.valueOf(d.getValue().getRawDebtAtDecision())));
        candCompatCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.join(", ", d.getValue().getCompatibleResourceIds())));
        candidateTable.setItems(candidateRows);
    }

    private void renderDecision(AllocationDecisionRecord record) {
        if (record == null) {
            summaryOppLabel.setText("—");
            summaryTimestampLabel.setText("—");
            summaryWinnerLabel.setText("—");
            summaryResourceLabel.setText("—");
            summaryPolicyLabel.setText("—");
            summaryReasonLabel.setText("No allocation selected.");
            candidateRows.clear();
            formulaExplanationLabel.setText("Select an allocation opportunity to inspect its decision-time scoring.");
            compatAvailableLabel.setText("—");
            compatMatchedLabel.setText("—");
            compatSelectedLabel.setText("—");
            compatStrategyLabel.setText("—");
            fairnessLines.clear();
            return;
        }

        summaryOppLabel.setText("#" + record.getOpportunityNumber());
        summaryTimestampLabel.setText(FormattingHelper.formatTime(record.getTimestamp()));
        summaryWinnerLabel.setText(record.getSelectedRequestId());
        summaryResourceLabel.setText(record.getSelectedResourceId());
        summaryPolicyLabel.setText(record.getSchedulingPolicyName());
        summaryReasonLabel.setText(record.getReason());

        candidateRows.setAll(record.getCandidateBreakdowns());
        if (!candidateRows.isEmpty()) {
            candidateTable.getSelectionModel().selectFirst();
            updateFormulaExplanation(candidateRows.getFirst());
        } else {
            formulaExplanationLabel.setText("No candidate breakdowns recorded.");
        }

        compatAvailableLabel.setText(record.getAvailableResourceIds().isEmpty()
                ? "None"
                : String.join(", ", record.getAvailableResourceIds()));
        compatMatchedLabel.setText(record.getCompatibleResourceIds().isEmpty()
                ? "None"
                : String.join(", ", record.getCompatibleResourceIds()));
        compatSelectedLabel.setText(record.getSelectedResourceId());
        compatStrategyLabel.setText(record.getResourceSelectionPolicyName());

        List<String> lines = new ArrayList<>();
        if (record.getBypassedDebtUpdates().isEmpty()) {
            lines.add("No other eligible waiting requests were bypassed at this opportunity.");
        } else {
            for (BypassedDebtUpdate update : record.getBypassedDebtUpdates()) {
                lines.add(String.format("BYPASSED %s: eligible at #%d → fairness debt %d → %d",
                        update.getRequestId(),
                        record.getOpportunityNumber(),
                        update.getDebtBefore(),
                        update.getDebtAfter()));
            }
        }
        if (record.getIneligibleReasons().isEmpty()) {
            lines.add("No ineligible waiting requests at this opportunity.");
        } else {
            for (Map.Entry<String, String> entry : record.getIneligibleReasons().entrySet()) {
                lines.add("INELIGIBLE " + entry.getKey() + ": " + entry.getValue());
            }
        }
        fairnessLines.setAll(lines);
    }

    private void updateFormulaExplanation(CandidateScoreBreakdown breakdown) {
        AllocationDecisionRecord record = decisionListView.getSelectionModel().getSelectedItem();
        if (breakdown == null || record == null) {
            return;
        }
        formulaExplanationLabel.setText(
                FormattingHelper.explainCandidateBreakdown(breakdown, record.getSchedulingPolicyName()));
    }
}
