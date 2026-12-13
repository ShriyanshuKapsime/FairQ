package com.fairqueue.demo.controller;

import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.exception.FairQueueException;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.demo.state.PolicyCatalog;
import com.fairqueue.demo.view.FormattingHelper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Controller for the Command Centre operational workspace.
 */
public final class CommandCentreController implements ApplicationSession.SessionObserver {

    public enum SortOption {
        ARRIVAL_ASC("Arrival (Oldest First)"),
        ARRIVAL_DESC("Arrival (Newest First)"),
        URGENCY_DESC("Urgency (High → Low)"),
        WAIT_DESC("Waiting Duration (Long → Short)"),
        DEBT_DESC("Fairness Debt (High → Low)");

        private final String label;

        SortOption(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private ApplicationSession session;
    private Consumer<String> statusNotifier;
    private Consumer<String> inspectTimelineAction;
    private boolean updatingPolicySelectors = false;
    private QueueSnapshot latestSnapshot;

    private final ObservableList<QueueRequest> filteredRequestRows = FXCollections.observableArrayList();
    private final ObservableList<ServiceResource> resourceRows = FXCollections.observableArrayList();
    private final ObservableList<String> activityEntries = FXCollections.observableArrayList();

    // Policy controls
    @FXML private ComboBox<PolicyCatalog.SchedulingPolicyOption> policySelector;
    @FXML private ComboBox<PolicyCatalog.ResourcePolicyOption> resourcePolicySelector;

    // Operational metrics labels
    @FXML private Label totalRequestsLabel;
    @FXML private Label waitingCountLabel;
    @FXML private Label assignedCountLabel;
    @FXML private Label servingCountLabel;
    @FXML private Label completedCountLabel;
    @FXML private Label cancelledExpiredLabel;
    @FXML private Label totalResourcesLabel;
    @FXML private Label resourcesAvailabilityLabel;
    @FXML private Label avgWaitLabel;
    @FXML private Label maxWaitLabel;
    @FXML private Label utilizationLabel;

    // Request registration
    @FXML private TextField requestIdField;
    @FXML private TextField requestLabelField;
    @FXML private TextField requestCategoryField;
    @FXML private TextField requestCapsField;
    @FXML private TextField requestUrgencyField;

    // Resource registration
    @FXML private TextField resourceIdField;
    @FXML private TextField resourceNameField;
    @FXML private TextField resourceCapsField;

    // Search / Filter / Sort
    @FXML private TextField searchRequestField;
    @FXML private ComboBox<String> statusFilterCombo;
    @FXML private ComboBox<SortOption> sortOrderCombo;

    // Queue table & lifecycle controls
    @FXML private TableView<QueueRequest> queueTable;
    @FXML private TableColumn<QueueRequest, String> reqIdCol;
    @FXML private TableColumn<QueueRequest, String> reqLabelCol;
    @FXML private TableColumn<QueueRequest, String> reqCategoryCol;
    @FXML private TableColumn<QueueRequest, String> reqCapsCol;
    @FXML private TableColumn<QueueRequest, String> reqUrgencyCol;
    @FXML private TableColumn<QueueRequest, String> reqArrivalCol;
    @FXML private TableColumn<QueueRequest, String> reqStatusCol;
    @FXML private TableColumn<QueueRequest, String> reqWaitCol;
    @FXML private TableColumn<QueueRequest, String> reqAgingCol;
    @FXML private TableColumn<QueueRequest, String> reqDebtCol;
    @FXML private TableColumn<QueueRequest, String> reqResourceCol;

    @FXML private Button startServiceBtn;
    @FXML private Button completeRequestBtn;
    @FXML private Button cancelRequestBtn;
    @FXML private Button expireRequestBtn;
    @FXML private Button inspectTimelineBtn;

    // Resource table & log
    @FXML private TableView<ServiceResource> resourceTable;
    @FXML private TableColumn<ServiceResource, String> resIdCol;
    @FXML private TableColumn<ServiceResource, String> resNameCol;
    @FXML private TableColumn<ServiceResource, String> resCapsCol;
    @FXML private TableColumn<ServiceResource, String> resStatusCol;
    @FXML private TableColumn<ServiceResource, String> resCurrentReqCol;
    @FXML private TableColumn<ServiceResource, String> resCompletedCol;
    @FXML private TableColumn<ServiceResource, String> resBusyCol;
    @FXML private Button toggleResourceBtn;

    @FXML private ListView<String> activityLogList;

    @FXML
    public void initialize() {
        configureSelectors();
        configureQueueTable();
        configureResourceTable();
        activityLogList.setItems(activityEntries);

        searchRequestField.textProperty().addListener((obs, o, n) -> applyQueueFilterAndSort());
        statusFilterCombo.valueProperty().addListener((obs, o, n) -> applyQueueFilterAndSort());
        sortOrderCombo.valueProperty().addListener((obs, o, n) -> applyQueueFilterAndSort());

        queueTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> updateActionStates());
        resourceTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> updateActionStates());
    }

    public void bind(
            ApplicationSession session,
            Consumer<String> statusNotifier,
            Consumer<String> inspectTimelineAction) {
        this.session = session;
        this.statusNotifier = statusNotifier;
        this.inspectTimelineAction = inspectTimelineAction;
        this.session.addObserver(this);

        prefillNextRequestFields();
        prefillNextResourceFields();
        activityEntries.setAll(session.getActivityLog());

        QueueSnapshot snapshot = session.getSnapshot();
        onSnapshotUpdated(snapshot, session.calculateMetrics(snapshot));
    }

    @Override
    public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
        this.latestSnapshot = snapshot;
        syncPolicySelectors(snapshot);
        renderMetrics(metrics);
        applyQueueFilterAndSort();
        renderResources(snapshot);
        updateActionStates();
    }

    @Override
    public void onActivityEvent(String formattedMessage) {
        activityEntries.add(0, formattedMessage);
    }

    @Override
    public void onDomainChanged(DomainProfile activeDomain) {
        if (activeDomain == null) {
            return;
        }
        requestIdField.setText(session.nextSuggestedRequestId());
        resourceIdField.setText(session.nextSuggestedResourceId());
        if (!activeDomain.getRequestCategories().isEmpty()) {
            String firstCategory = activeDomain.getRequestCategories().getFirst();
            requestCategoryField.setText(firstCategory);
            requestLabelField.setText(firstCategory);
            Double mappedScore = activeDomain.getUrgencyCategoryScores().get(firstCategory);
            if (mappedScore != null) {
                requestUrgencyField.setText(String.format("%.2f", mappedScore));
            }
        }
        if (!activeDomain.getDefaultResources().isEmpty()) {
            var firstRes = activeDomain.getDefaultResources().getFirst();
            String firstCap = firstRes.capabilities().stream().sorted().findFirst().orElse("GENERAL");
            requestCapsField.setText(firstCap);
            resourceCapsField.setText(firstCap);
            resourceNameField.setText(firstRes.displayName());
        }
    }

    private void configureSelectors() {
        policySelector.setItems(FXCollections.observableArrayList(PolicyCatalog.SchedulingPolicyOption.values()));
        resourcePolicySelector.setItems(FXCollections.observableArrayList(PolicyCatalog.ResourcePolicyOption.values()));

        List<String> statusFilters = new ArrayList<>();
        statusFilters.add("ALL");
        for (RequestStatus status : RequestStatus.values()) {
            statusFilters.add(status.name());
        }
        statusFilterCombo.setItems(FXCollections.observableArrayList(statusFilters));
        statusFilterCombo.setValue("ALL");

        sortOrderCombo.setItems(FXCollections.observableArrayList(SortOption.values()));
        sortOrderCombo.setValue(SortOption.ARRIVAL_ASC);
    }

    private void configureQueueTable() {
        reqIdCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getRequestId()));
        reqLabelCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getLabel()));
        reqCategoryCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getServiceCategory()));
        reqCapsCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getRequiredCapabilities().stream().sorted().collect(Collectors.joining(", "))));
        reqUrgencyCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.format("%.2f", d.getValue().getNormalizedUrgency())));
        reqArrivalCol.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatTime(d.getValue().getArrivalTimestamp())));
        reqStatusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getStatus().name()));
        reqStatusCol.setCellFactory(col -> statusBadgeCell());
        reqWaitCol.setCellValueFactory(d -> {
            if (latestSnapshot == null) {
                return new SimpleStringProperty("—");
            }
            return new SimpleStringProperty(
                    FormattingHelper.formatDuration(d.getValue().getWaitingDuration(latestSnapshot.getCapturedAt())));
        });
        reqAgingCol.setCellValueFactory(d -> {
            if (session == null || latestSnapshot == null) {
                return new SimpleStringProperty("0.00");
            }
            double aging = session.calculateAgingPreview(d.getValue(), latestSnapshot);
            return new SimpleStringProperty(String.format("%.2f", aging));
        });
        reqDebtCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getFairnessDebt())));
        reqResourceCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getAssignedResourceId().orElse("—")));
        queueTable.setItems(filteredRequestRows);
    }

    private void configureResourceTable() {
        resIdCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getResourceId()));
        resNameCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDisplayName()));
        resCapsCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getCapabilities().stream().sorted().collect(Collectors.joining(", "))));
        resStatusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getStatus().name()));
        resStatusCol.setCellFactory(col -> statusBadgeCell());
        resCurrentReqCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getCurrentRequestId().orElse("—")));
        resCompletedCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.valueOf(d.getValue().getCompletedCount())));
        resBusyCol.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatBusyMillis(d.getValue().getTotalBusyMillis())));
        resourceTable.setItems(resourceRows);
    }

    private static <T> TableCell<T, String> statusBadgeCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll(
                        "badge-waiting", "badge-assigned", "badge-serving",
                        "badge-completed", "badge-cancelled", "badge-available", "badge-busy", "badge-offline");
                if (empty || item == null) {
                    setText(null);
                    return;
                }
                setText(item);
                switch (item) {
                    case "WAITING" -> getStyleClass().add("badge-waiting");
                    case "ASSIGNED" -> getStyleClass().add("badge-assigned");
                    case "SERVING" -> getStyleClass().add("badge-serving");
                    case "COMPLETED" -> getStyleClass().add("badge-completed");
                    case "CANCELLED", "EXPIRED" -> getStyleClass().add("badge-cancelled");
                    case "AVAILABLE" -> getStyleClass().add("badge-available");
                    case "BUSY" -> getStyleClass().add("badge-busy");
                    case "OFFLINE" -> getStyleClass().add("badge-offline");
                    default -> { }
                }
            }
        };
    }

    @FXML
    private void handlePolicyChanged() {
        if (session == null || updatingPolicySelectors) {
            return;
        }
        PolicyCatalog.SchedulingPolicyOption selected = policySelector.getValue();
        if (selected == null) {
            return;
        }
        session.runAsync(
                () -> {
                    session.setSchedulingPolicy(selected);
                    return selected;
                },
                opt -> notifyStatus("Active scheduling policy switched to " + opt.getDisplayName() + ".", false),
                this::handleAsyncError
        );
    }

    @FXML
    private void handleResourcePolicyChanged() {
        if (session == null || updatingPolicySelectors) {
            return;
        }
        PolicyCatalog.ResourcePolicyOption selected = resourcePolicySelector.getValue();
        if (selected == null) {
            return;
        }
        session.runAsync(
                () -> {
                    session.setResourceSelectionPolicy(selected);
                    return selected;
                },
                opt -> notifyStatus("Resource selection strategy switched to " + opt.getDisplayName() + ".", false),
                this::handleAsyncError
        );
    }

    @FXML
    private void handleRegisterRequest() {
        if (session == null) {
            return;
        }
        double urgency;
        try {
            urgency = Double.parseDouble(requestUrgencyField.getText().trim());
        } catch (NumberFormatException ex) {
            notifyStatus("Urgency must be a numeric value between 0.0 and 1.0.", true);
            return;
        }
        String id = requestIdField.getText();
        String category = requestCategoryField.getText();
        String label = requestLabelField.getText();
        String caps = requestCapsField.getText();

        session.runAsync(
                () -> session.registerRequest(id, category, label, caps, urgency),
                created -> {
                    notifyStatus("Registered request " + created.getRequestId() + ".", false);
                    prefillNextRequestFields();
                },
                this::handleAsyncError
        );
    }

    @FXML
    private void handleRegisterResource() {
        if (session == null) {
            return;
        }
        String id = resourceIdField.getText();
        String name = resourceNameField.getText();
        String caps = resourceCapsField.getText();
        session.runAsync(
                () -> session.registerResource(id, name, caps),
                created -> {
                    notifyStatus("Registered resource " + created.getResourceId() + ".", false);
                    prefillNextResourceFields();
                },
                this::handleAsyncError
        );
    }

    @FXML
    private void handleAllocateNext() {
        if (session == null) {
            return;
        }
        session.runAsync(
                session::allocateNext,
                (AllocationResult result) -> notifyStatus(result.getExplanation(), !result.isAllocated()),
                this::handleAsyncError
        );
    }

    @FXML
    private void handleStartService() {
        QueueRequest selected = queueTable.getSelectionModel().getSelectedItem();
        if (selected == null || session == null) {
            notifyStatus("Select an ASSIGNED request first.", true);
            return;
        }
        String requestId = selected.getRequestId();
        session.runAsync(
                () -> session.startService(requestId),
                updated -> notifyStatus("Started service for " + updated.getRequestId() + " (debt cleared).", false),
                this::handleAsyncError
        );
    }

    @FXML
    private void handleCompleteRequest() {
        QueueRequest selected = queueTable.getSelectionModel().getSelectedItem();
        if (selected == null || session == null) {
            notifyStatus("Select a SERVING request first.", true);
            return;
        }
        String requestId = selected.getRequestId();
        session.runAsync(
                () -> session.completeRequest(requestId),
                updated -> notifyStatus("Completed " + updated.getRequestId() + " and released resource.", false),
                this::handleAsyncError
        );
    }

    @FXML
    private void handleCancelRequest() {
        QueueRequest selected = queueTable.getSelectionModel().getSelectedItem();
        if (selected == null || session == null) {
            notifyStatus("Select a request to cancel.", true);
            return;
        }
        String requestId = selected.getRequestId();
        session.runAsync(
                () -> session.cancelRequest(requestId),
                updated -> notifyStatus("Cancelled request " + updated.getRequestId() + ".", false),
                this::handleAsyncError
        );
    }

    @FXML
    private void handleExpireRequest() {
        QueueRequest selected = queueTable.getSelectionModel().getSelectedItem();
        if (selected == null || session == null) {
            notifyStatus("Select a WAITING request to expire.", true);
            return;
        }
        String requestId = selected.getRequestId();
        session.runAsync(
                () -> session.expireRequest(requestId),
                updated -> notifyStatus("Expired waiting request " + updated.getRequestId() + ".", false),
                this::handleAsyncError
        );
    }

    @FXML
    private void handleInspectSelectedTimeline() {
        QueueRequest selected = queueTable.getSelectionModel().getSelectedItem();
        if (selected != null && inspectTimelineAction != null) {
            inspectTimelineAction.accept(selected.getRequestId());
        }
    }

    @FXML
    private void handleToggleResourceStatus() {
        ServiceResource selected = resourceTable.getSelectionModel().getSelectedItem();
        if (selected == null || session == null) {
            notifyStatus("Select an AVAILABLE or OFFLINE resource first.", true);
            return;
        }
        ResourceStatus target = selected.getStatus() == ResourceStatus.OFFLINE
                ? ResourceStatus.AVAILABLE
                : ResourceStatus.OFFLINE;
        String resourceId = selected.getResourceId();
        session.runAsync(
                () -> session.setResourceStatus(resourceId, target),
                updated -> notifyStatus("Resource " + updated.getResourceId() + " -> " + updated.getStatus(), false),
                this::handleAsyncError
        );
    }

    @FXML
    private void handleLoadIllustrativeSample() {
        if (session == null) {
            return;
        }
        session.runAsync(
                () -> {
                    session.loadIllustrativeSample();
                    return null;
                },
                ignored -> {
                    prefillNextRequestFields();
                    prefillNextResourceFields();
                    notifyStatus("Loaded illustrative multi-capability sample data via QueueEngine.", false);
                },
                this::handleAsyncError
        );
    }

    @FXML
    private void handleResetState() {
        if (session == null) {
            return;
        }
        session.runAsync(
                () -> {
                    session.resetSession();
                    return null;
                },
                ignored -> {
                    prefillNextRequestFields();
                    prefillNextResourceFields();
                    notifyStatus("Queue, resources, decisions, and timeline reset.", false);
                },
                this::handleAsyncError
        );
    }

    @FXML
    private void handleRefreshClockMetrics() {
        if (session == null) {
            return;
        }
        QueueSnapshot snapshot = session.getSnapshot();
        onSnapshotUpdated(snapshot, session.calculateMetrics(snapshot));
        notifyStatus("Refreshed live waiting durations and aging values from engine clock.", false);
    }

    private void syncPolicySelectors(QueueSnapshot snapshot) {
        updatingPolicySelectors = true;
        try {
            PolicyCatalog.SchedulingPolicyOption.fromPolicyName(snapshot.getSchedulingPolicyName())
                    .ifPresent(policySelector::setValue);
            PolicyCatalog.ResourcePolicyOption.fromPolicyName(snapshot.getResourceSelectionPolicyName())
                    .ifPresent(resourcePolicySelector::setValue);
        } finally {
            updatingPolicySelectors = false;
        }
    }

    private void renderMetrics(OperationalMetrics metrics) {
        totalRequestsLabel.setText(String.valueOf(metrics.getTotalRequests()));
        waitingCountLabel.setText(String.valueOf(metrics.getWaitingRequests()));
        assignedCountLabel.setText(String.valueOf(metrics.getAssignedRequests()));
        servingCountLabel.setText(String.valueOf(metrics.getServingRequests()));
        completedCountLabel.setText(String.valueOf(metrics.getCompletedRequests()));
        cancelledExpiredLabel.setText(
                metrics.getCancelledRequests() + " / " + metrics.getExpiredRequests());
        totalResourcesLabel.setText(String.valueOf(metrics.getTotalResources()));
        resourcesAvailabilityLabel.setText(
                metrics.getAvailableResources() + " Avail / "
                        + metrics.getBusyResources() + " Busy / "
                        + metrics.getOfflineResources() + " Off");
        avgWaitLabel.setText(metrics.getAverageWaitingDuration()
                .map(FormattingHelper::formatDuration)
                .orElse("—"));
        maxWaitLabel.setText(metrics.getMaxWaitingDuration()
                .map(FormattingHelper::formatDuration)
                .orElse("—"));
        if (metrics.getOfflineResources() > 0 && metrics.getAvailableCapacityUtilizationRatio().isPresent()) {
            utilizationLabel.setText("Avail: "
                    + FormattingHelper.formatUtilization(metrics.getAvailableCapacityUtilizationRatio())
                    + " | Fleet: "
                    + FormattingHelper.formatUtilization(metrics.getResourceUtilizationRatio()));
        } else {
            utilizationLabel.setText(FormattingHelper.formatUtilization(metrics.getResourceUtilizationRatio()));
        }
    }

    private void applyQueueFilterAndSort() {
        if (latestSnapshot == null) {
            filteredRequestRows.clear();
            return;
        }
        String selectedReqId = queueTable.getSelectionModel().getSelectedItem() != null
                ? queueTable.getSelectionModel().getSelectedItem().getRequestId()
                : null;

        String query = searchRequestField.getText() == null
                ? ""
                : searchRequestField.getText().trim().toLowerCase(Locale.ROOT);
        String statusFilter = statusFilterCombo.getValue();

        List<QueueRequest> matches = new ArrayList<>();
        for (QueueRequest request : latestSnapshot.getRequests()) {
            boolean statusOk = statusFilter == null || "ALL".equals(statusFilter)
                    || request.getStatus().name().equals(statusFilter);
            boolean queryOk = query.isEmpty()
                    || request.getRequestId().toLowerCase(Locale.ROOT).contains(query)
                    || request.getLabel().toLowerCase(Locale.ROOT).contains(query)
                    || request.getServiceCategory().toLowerCase(Locale.ROOT).contains(query);
            if (statusOk && queryOk) {
                matches.add(request);
            }
        }

        SortOption sortOption = sortOrderCombo.getValue() != null
                ? sortOrderCombo.getValue()
                : SortOption.ARRIVAL_ASC;
        Comparator<QueueRequest> comparator = switch (sortOption) {
            case ARRIVAL_ASC -> Comparator.comparing(QueueRequest::getArrivalTimestamp)
                    .thenComparing(QueueRequest::getRequestId);
            case ARRIVAL_DESC -> Comparator.comparing(QueueRequest::getArrivalTimestamp).reversed()
                    .thenComparing(QueueRequest::getRequestId);
            case URGENCY_DESC -> Comparator.comparingDouble(QueueRequest::getNormalizedUrgency).reversed()
                    .thenComparing(QueueRequest::getArrivalTimestamp);
            case WAIT_DESC -> Comparator.comparing(
                    (QueueRequest r) -> r.getWaitingDuration(latestSnapshot.getCapturedAt())).reversed()
                    .thenComparing(QueueRequest::getRequestId);
            case DEBT_DESC -> Comparator.comparingInt(QueueRequest::getFairnessDebt).reversed()
                    .thenComparing(QueueRequest::getArrivalTimestamp);
        };
        matches.sort(comparator);

        filteredRequestRows.setAll(matches);
        if (selectedReqId != null) {
            filteredRequestRows.stream()
                    .filter(r -> r.getRequestId().equals(selectedReqId))
                    .findFirst()
                    .ifPresent(r -> queueTable.getSelectionModel().select(r));
        }
        updateActionStates();
    }

    private void renderResources(QueueSnapshot snapshot) {
        String selectedResId = resourceTable.getSelectionModel().getSelectedItem() != null
                ? resourceTable.getSelectionModel().getSelectedItem().getResourceId()
                : null;
        resourceRows.setAll(snapshot.getResources());
        if (selectedResId != null) {
            resourceRows.stream()
                    .filter(r -> r.getResourceId().equals(selectedResId))
                    .findFirst()
                    .ifPresent(r -> resourceTable.getSelectionModel().select(r));
        }
    }

    private void updateActionStates() {
        QueueRequest selectedReq = queueTable.getSelectionModel().getSelectedItem();
        if (selectedReq == null) {
            startServiceBtn.setDisable(true);
            completeRequestBtn.setDisable(true);
            cancelRequestBtn.setDisable(true);
            expireRequestBtn.setDisable(true);
            inspectTimelineBtn.setDisable(true);
        } else {
            startServiceBtn.setDisable(selectedReq.getStatus() != RequestStatus.ASSIGNED);
            completeRequestBtn.setDisable(selectedReq.getStatus() != RequestStatus.SERVING);
            cancelRequestBtn.setDisable(selectedReq.getStatus().isTerminal());
            expireRequestBtn.setDisable(selectedReq.getStatus() != RequestStatus.WAITING);
            inspectTimelineBtn.setDisable(false);
        }

        ServiceResource selectedRes = resourceTable.getSelectionModel().getSelectedItem();
        toggleResourceBtn.setDisable(selectedRes == null || selectedRes.getStatus() == ResourceStatus.BUSY);
    }

    private void prefillNextRequestFields() {
        requestIdField.setText(session.nextSuggestedRequestId());
        if (requestLabelField.getText() == null || requestLabelField.getText().isBlank()) {
            requestLabelField.setText("Standard Service Request");
        }
        if (requestCategoryField.getText() == null || requestCategoryField.getText().isBlank()) {
            requestCategoryField.setText("General");
        }
        if (requestCapsField.getText() == null || requestCapsField.getText().isBlank()) {
            requestCapsField.setText("GENERAL");
        }
        if (requestUrgencyField.getText() == null || requestUrgencyField.getText().isBlank()) {
            requestUrgencyField.setText("0.50");
        }
    }

    private void prefillNextResourceFields() {
        resourceIdField.setText(session.nextSuggestedResourceId());
        if (resourceNameField.getText() == null || resourceNameField.getText().isBlank()) {
            resourceNameField.setText("Service Counter");
        }
        if (resourceCapsField.getText() == null || resourceCapsField.getText().isBlank()) {
            resourceCapsField.setText("GENERAL");
        }
    }

    private void notifyStatus(String message, boolean error) {
        if (statusNotifier != null) {
            statusNotifier.accept((error ? "ERROR|" : "OK|") + message);
        }
    }

    private void handleAsyncError(Throwable error) {
        if (error instanceof FairQueueException fqEx) {
            notifyStatus(fqEx.getMessage(), true);
        } else {
            notifyStatus("Operation failed: " + error.getMessage(), true);
        }
    }
}
