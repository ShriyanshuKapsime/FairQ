package com.fairqueue.demo.controller;

import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.QueueTimelineEvent;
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
import javafx.scene.control.TextField;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Controller for the Fairness Timeline workspace displaying engine-recorded lifecycle
 * and fairness-debt events for any selected request.
 */
public final class FairnessTimelineController implements ApplicationSession.SessionObserver {

    private QueueSnapshot latestSnapshot;
    private final ObservableList<QueueRequest> requestItems = FXCollections.observableArrayList();
    private final ObservableList<QueueTimelineEvent> timelineRows = FXCollections.observableArrayList();

    @FXML private TextField filterField;
    @FXML private ListView<QueueRequest> requestListView;
    @FXML private Label emptyStateLabel;

    // Selected request summary
    @FXML private Label selectedReqHeaderLabel;
    @FXML private Label selectedReqMetaLabel;
    @FXML private Label selectedReqDebtLabel;

    // Timeline table
    @FXML private TableView<QueueTimelineEvent> timelineTable;
    @FXML private TableColumn<QueueTimelineEvent, String> evSeqCol;
    @FXML private TableColumn<QueueTimelineEvent, String> evTimeCol;
    @FXML private TableColumn<QueueTimelineEvent, String> evTypeCol;
    @FXML private TableColumn<QueueTimelineEvent, String> evResourceCol;
    @FXML private TableColumn<QueueTimelineEvent, String> evDebtCol;
    @FXML private TableColumn<QueueTimelineEvent, String> evOppCol;
    @FXML private TableColumn<QueueTimelineEvent, String> evDetailCol;

    @FXML
    public void initialize() {
        configureRequestList();
        configureTimelineTable();

        filterField.textProperty().addListener((obs, o, n) -> applyFilter());
        requestListView.getSelectionModel().selectedItemProperty()
                .addListener((obs, o, n) -> renderTimelineFor(n));
    }

    public void bind(ApplicationSession session) {
        session.addObserver(this);
        QueueSnapshot snapshot = session.getSnapshot();
        onSnapshotUpdated(snapshot, session.calculateMetrics(snapshot));
    }

    public void selectRequestById(String requestId) {
        if (requestId == null) {
            return;
        }
        filterField.clear();
        requestItems.stream()
                .filter(r -> r.getRequestId().equals(requestId))
                .findFirst()
                .ifPresent(r -> requestListView.getSelectionModel().select(r));
    }

    @Override
    public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
        this.latestSnapshot = snapshot;
        applyFilter();
    }

    private void configureRequestList() {
        requestListView.setItems(requestItems);
        requestListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(QueueRequest item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(String.format("%s — %s [%s, debt=%d]",
                            item.getRequestId(),
                            item.getLabel(),
                            item.getStatus().name(),
                            item.getFairnessDebt()));
                }
            }
        });
    }

    private void configureTimelineTable() {
        evSeqCol.setCellValueFactory(d -> new SimpleStringProperty("#" + d.getValue().getSequenceNumber()));
        evTimeCol.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatTime(d.getValue().getTimestamp())));
        evTypeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getEventType().name()));
        evResourceCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getResourceId().orElse("—")));
        evDebtCol.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatDebtTransition(d.getValue())));
        evOppCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getOpportunityNumber().map(n -> "#" + n).orElse("—")));
        evDetailCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getExplanation()));
        timelineTable.setItems(timelineRows);
    }

    private void applyFilter() {
        if (latestSnapshot == null) {
            requestItems.clear();
            renderTimelineFor(null);
            return;
        }
        String selectedId = requestListView.getSelectionModel().getSelectedItem() != null
                ? requestListView.getSelectionModel().getSelectedItem().getRequestId()
                : null;
        String query = filterField.getText() == null
                ? ""
                : filterField.getText().trim().toLowerCase(Locale.ROOT);

        List<QueueRequest> filtered = new ArrayList<>();
        for (QueueRequest r : latestSnapshot.getRequests()) {
            if (query.isEmpty()
                    || r.getRequestId().toLowerCase(Locale.ROOT).contains(query)
                    || r.getLabel().toLowerCase(Locale.ROOT).contains(query)
                    || r.getStatus().name().toLowerCase(Locale.ROOT).contains(query)) {
                filtered.add(r);
            }
        }
        requestItems.setAll(filtered);

        boolean empty = filtered.isEmpty();
        emptyStateLabel.setVisible(empty);
        emptyStateLabel.setManaged(empty);

        if (empty) {
            renderTimelineFor(null);
            return;
        }

        if (selectedId != null) {
            filtered.stream()
                    .filter(r -> r.getRequestId().equals(selectedId))
                    .findFirst()
                    .ifPresentOrElse(
                            r -> requestListView.getSelectionModel().select(r),
                            () -> requestListView.getSelectionModel().selectFirst());
        } else {
            requestListView.getSelectionModel().selectFirst();
        }
    }

    private void renderTimelineFor(QueueRequest request) {
        if (request == null || latestSnapshot == null) {
            selectedReqHeaderLabel.setText("No request selected");
            selectedReqMetaLabel.setText("Register a request in Command Centre to inspect its recorded lifecycle.");
            selectedReqDebtLabel.setText("Current Debt: —");
            timelineRows.clear();
            return;
        }

        selectedReqHeaderLabel.setText(request.getRequestId() + " — " + request.getLabel());
        selectedReqMetaLabel.setText(String.format(
                "Category: %s  |  Urgency: %.2f  |  Required: %s  |  Status: %s  |  Resource: %s",
                request.getServiceCategory(),
                request.getNormalizedUrgency(),
                request.getRequiredCapabilities(),
                request.getStatus().name(),
                request.getAssignedResourceId().orElse("—")));
        selectedReqDebtLabel.setText("Current Debt: " + request.getFairnessDebt());

        timelineRows.setAll(latestSnapshot.getTimelineEventsForRequest(request.getRequestId()));
    }
}
