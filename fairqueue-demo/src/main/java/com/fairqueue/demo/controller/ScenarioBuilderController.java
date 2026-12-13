package com.fairqueue.demo.controller;

import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRequestSpec;
import com.fairqueue.core.integration.DomainUrgencyResult;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.simulation.CustomScenario;
import com.fairqueue.simulation.ScenarioRequestEntry;
import com.fairqueue.simulation.ScenarioResourceEntry;
import com.fairqueue.simulation.ScenarioValidationResult;
import com.fairqueue.simulation.ScenarioValidator;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Controller for the Custom Scenario Builder workspace.
 *
 * <p>Delegates urgency evaluation strictly to the target domain's {@code DomainAdapter}
 * and structural/compatibility checks to {@link ScenarioValidator}.
 */
public final class ScenarioBuilderController implements ApplicationSession.SessionObserver {

    private final ScenarioValidator validator = new ScenarioValidator();
    private final ObservableList<CustomScenario> savedScenarios = FXCollections.observableArrayList();
    private final ObservableList<ScenarioResourceEntry> resourceRows = FXCollections.observableArrayList();
    private final ObservableList<ScenarioRequestEntry> requestRows = FXCollections.observableArrayList();

    private ApplicationSession session;
    private Consumer<String> statusNotifier;
    private String editingScenarioId;
    private Instant editingCreatedAt = Instant.now();

    @FXML private ComboBox<DomainProfile> domainCombo;
    @FXML private ListView<CustomScenario> scenarioListView;
    @FXML private Button loadSelectedBtn;
    @FXML private Button duplicateScenarioBtn;
    @FXML private Button renameScenarioBtn;
    @FXML private Button deleteScenarioBtn;

    @FXML private TextField scenarioNameField;
    @FXML private TextField scenarioDescField;
    @FXML private Label validationBannerLabel;

    @FXML private TextField resIdField;
    @FXML private TextField resNameField;
    @FXML private TextField resTypeField;
    @FXML private TextField resCapsField;
    @FXML private TextField resNotesField;
    @FXML private CheckBox resAvailableCheck;
    @FXML private Button removeResourceBtn;
    @FXML private TableView<ScenarioResourceEntry> resourcesTable;
    @FXML private TableColumn<ScenarioResourceEntry, String> colResId;
    @FXML private TableColumn<ScenarioResourceEntry, String> colResName;
    @FXML private TableColumn<ScenarioResourceEntry, String> colResType;
    @FXML private TableColumn<ScenarioResourceEntry, String> colResCaps;
    @FXML private TableColumn<ScenarioResourceEntry, String> colResAvail;
    @FXML private TableColumn<ScenarioResourceEntry, String> colResNotes;

    @FXML private Label reqUrgencyPreviewLabel;
    @FXML private TextField reqIdField;
    @FXML private TextField reqLabelField;
    @FXML private ComboBox<String> reqTierCombo;
    @FXML private TextField reqCapsField;
    @FXML private TextField reqArrivalField;
    @FXML private TextField reqDurationField;
    @FXML private TextField reqMetadataField;
    @FXML private Button removeRequestBtn;
    @FXML private TableView<ScenarioRequestEntry> requestsTable;
    @FXML private TableColumn<ScenarioRequestEntry, String> colReqId;
    @FXML private TableColumn<ScenarioRequestEntry, String> colReqLabel;
    @FXML private TableColumn<ScenarioRequestEntry, String> colReqTier;
    @FXML private TableColumn<ScenarioRequestEntry, String> colReqUrgency;
    @FXML private TableColumn<ScenarioRequestEntry, String> colReqCaps;
    @FXML private TableColumn<ScenarioRequestEntry, String> colReqArrival;
    @FXML private TableColumn<ScenarioRequestEntry, String> colReqDuration;

    @FXML
    public void initialize() {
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
        domainCombo.setOnAction(e -> refreshDomainCategories());

        scenarioListView.setItems(savedScenarios);
        scenarioListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(CustomScenario item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item.name() + " (" + item.domainId() + " · "
                            + item.requests().size() + " req / " + item.resources().size() + " res)");
                }
            }
        });
        scenarioListView.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> updateScenarioButtons());

        reqTierCombo.setOnAction(e -> updateRequestUrgencyPreview());

        colResId.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().resourceId()));
        colResName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().displayName()));
        colResType.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().resourceType()));
        colResCaps.setCellValueFactory(d -> new SimpleStringProperty(String.join(", ", d.getValue().capabilities().stream().sorted().toList())));
        colResAvail.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().available() ? "Available" : "Unavailable"));
        colResNotes.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().notes()));
        resourcesTable.setItems(resourceRows);
        resourcesTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            removeResourceBtn.setDisable(n == null);
            if (n != null) {
                resIdField.setText(n.resourceId());
                resNameField.setText(n.displayName());
                resTypeField.setText(n.resourceType());
                resCapsField.setText(String.join(", ", n.capabilities().stream().sorted().toList()));
                resAvailableCheck.setSelected(n.available());
                resNotesField.setText(n.notes());
            }
        });

        colReqId.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().requestId()));
        colReqLabel.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().label()));
        colReqTier.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().priorityTier()));
        colReqUrgency.setCellValueFactory(d -> new SimpleStringProperty(evaluateRequestUrgencyText(d.getValue())));
        colReqCaps.setCellValueFactory(d -> new SimpleStringProperty(String.join(", ", d.getValue().requiredCapabilities().stream().sorted().toList())));
        colReqArrival.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().arrivalOffsetSeconds() + "s"));
        colReqDuration.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().serviceDurationSeconds() + "s"));
        requestsTable.setItems(requestRows);
        requestsTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            removeRequestBtn.setDisable(n == null);
            if (n != null) {
                reqIdField.setText(n.requestId());
                reqLabelField.setText(n.label());
                reqTierCombo.setValue(n.priorityTier());
                reqCapsField.setText(String.join(", ", n.requiredCapabilities().stream().sorted().toList()));
                reqArrivalField.setText(String.valueOf(n.arrivalOffsetSeconds()));
                reqDurationField.setText(String.valueOf(n.serviceDurationSeconds()));
                reqMetadataField.setText(n.metadata());
                updateRequestUrgencyPreview();
            }
        });
    }

    public void bind(ApplicationSession session, Consumer<String> statusNotifier) {
        this.session = session;
        this.statusNotifier = statusNotifier;
        this.session.addObserver(this);

        domainCombo.setItems(FXCollections.observableArrayList(session.listDomainProfiles()));
        if (!domainCombo.getItems().isEmpty()) {
            DomainProfile active = session.getActiveDomainProfile().orElse(domainCombo.getItems().getFirst());
            domainCombo.setValue(active);
        }
        savedScenarios.setAll(session.getSavedScenarios());
        handleResetToSample();
    }

    @Override
    public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
        // Scenario Builder operates on custom scenario drafts and saved scenarios.
    }

    @Override
    public void onScenariosChanged(List<CustomScenario> scenarios) {
        CustomScenario selected = scenarioListView.getSelectionModel().getSelectedItem();
        savedScenarios.setAll(scenarios);
        if (selected != null) {
            scenarios.stream()
                    .filter(s -> s.scenarioId().equals(selected.scenarioId()))
                    .findFirst()
                    .ifPresent(s -> scenarioListView.getSelectionModel().select(s));
        }
        updateScenarioButtons();
    }

    @FXML
    private void handleNewBlankScenario() {
        editingScenarioId = "scen-" + UUID.randomUUID().toString().substring(0, 8);
        editingCreatedAt = Instant.now();
        DomainProfile domain = domainCombo.getValue();
        scenarioNameField.setText((domain != null ? domain.getDomainName() : "Custom") + " Scenario");
        scenarioDescField.clear();
        resourceRows.clear();
        requestRows.clear();
        resIdField.setText("RES-01");
        reqIdField.setText("REQ-01");
        showValidationMessage(true, "Blank scenario draft created. Add resources and requests, then click Save Scenario.");
    }

    @FXML
    private void handleResetToSample() {
        DomainProfile domain = domainCombo.getValue();
        if (domain == null) {
            return;
        }
        editingScenarioId = "scen-" + domain.getDomainId() + "-" + UUID.randomUUID().toString().substring(0, 6);
        editingCreatedAt = Instant.now();
        CustomScenario sample = CustomScenario.fromDomainSample(
                editingScenarioId,
                domain.getDomainName() + " Sample",
                domain);
        loadDraftFromScenario(sample);
        validateCurrentDraft(domain);
    }

    @FXML
    private void handleLoadSelectedScenario() {
        CustomScenario selected = scenarioListView.getSelectionModel().getSelectedItem();
        if (selected == null || session == null) {
            return;
        }
        session.listDomainProfiles().stream()
                .filter(d -> d.getDomainId().equals(selected.domainId()))
                .findFirst()
                .ifPresent(domainCombo::setValue);
        loadDraftFromScenario(selected);
        DomainProfile domain = domainCombo.getValue();
        if (domain != null) {
            validateCurrentDraft(domain);
        }
        notifyStatus("Loaded scenario '" + selected.name() + "' into Scenario Builder.", false);
    }

    @FXML
    private void handleValidateScenario() {
        DomainProfile domain = domainCombo.getValue();
        if (domain == null) {
            return;
        }
        ScenarioValidationResult res = validateCurrentDraft(domain);
        if (res.valid()) {
            notifyStatus("Scenario '" + scenarioNameField.getText() + "' passed all validation checks.", false);
        } else {
            notifyStatus("Scenario has " + res.errors().size() + " validation error(s).", true);
        }
    }

    @FXML
    private void handleSaveScenario() {
        DomainProfile domain = domainCombo.getValue();
        if (session == null || domain == null) {
            return;
        }
        CustomScenario draft = buildDraftScenario(domain);
        ScenarioValidationResult result = validateCurrentDraft(domain);
        if (!result.valid()) {
            notifyStatus("Cannot save invalid scenario: " + result.errors().getFirst(), true);
            return;
        }
        session.saveScenario(draft);
        scenarioListView.getSelectionModel().select(draft);
        notifyStatus("Saved custom scenario '" + draft.name() + "' persistently.", false);
    }

    @FXML
    private void handleDuplicateScenario() {
        CustomScenario selected = scenarioListView.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        String copyId = "scen-" + UUID.randomUUID().toString().substring(0, 8);
        String copyName = selected.name() + " (Copy)";
        CustomScenario copy = session.duplicateScenario(selected, copyId, copyName);
        scenarioListView.getSelectionModel().select(copy);
        loadDraftFromScenario(copy);
        notifyStatus("Duplicated scenario as '" + copy.name() + "'.", false);
    }

    @FXML
    private void handleRenameScenario() {
        CustomScenario selected = scenarioListView.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        String newName = scenarioNameField.getText();
        if (newName == null || newName.isBlank()) {
            notifyStatus("Enter a new scenario name in the Scenario Name field before renaming.", true);
            return;
        }
        CustomScenario renamed = selected.renamed(selected.scenarioId(), newName.trim(), Instant.now());
        session.saveScenario(renamed);
        loadDraftFromScenario(renamed);
        notifyStatus("Renamed scenario to '" + renamed.name() + "'.", false);
    }

    @FXML
    private void handleDeleteScenario() {
        CustomScenario selected = scenarioListView.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        session.deleteScenario(selected.scenarioId());
        notifyStatus("Deleted scenario '" + selected.name() + "'.", false);
    }

    @FXML
    private void handleAddOrUpdateResource() {
        String id = resIdField.getText() == null ? "" : resIdField.getText().trim();
        String name = resNameField.getText() == null ? "" : resNameField.getText().trim();
        String type = resTypeField.getText() == null ? "" : resTypeField.getText().trim();
        Set<String> caps = ApplicationSession.parseCapabilities(resCapsField.getText());
        String notes = resNotesField.getText() == null ? "" : resNotesField.getText().trim();
        boolean available = resAvailableCheck.isSelected();

        if (id.isBlank() || name.isBlank() || caps.isEmpty()) {
            showValidationMessage(false, "Resource requires non-blank ID, Display Name, and at least one capability.");
            return;
        }
        ScenarioResourceEntry entry = new ScenarioResourceEntry(id, name, type, caps, available, notes);
        int existingIdx = -1;
        for (int i = 0; i < resourceRows.size(); i++) {
            if (resourceRows.get(i).resourceId().equals(id)) {
                existingIdx = i;
                break;
            }
        }
        if (existingIdx >= 0) {
            resourceRows.set(existingIdx, entry);
        } else {
            resourceRows.add(entry);
        }
        DomainProfile domain = domainCombo.getValue();
        if (domain != null) {
            validateCurrentDraft(domain);
        }
    }

    @FXML
    private void handleRemoveSelectedResource() {
        ScenarioResourceEntry selected = resourcesTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            resourceRows.remove(selected);
            DomainProfile domain = domainCombo.getValue();
            if (domain != null) {
                validateCurrentDraft(domain);
            }
        }
    }

    @FXML
    private void handleAddOrUpdateRequest() {
        try {
            String id = reqIdField.getText() == null ? "" : reqIdField.getText().trim();
            String label = reqLabelField.getText() == null ? "" : reqLabelField.getText().trim();
            String tier = reqTierCombo.getValue() == null ? "" : reqTierCombo.getValue().trim();
            Set<String> caps = ApplicationSession.parseCapabilities(reqCapsField.getText());
            long arrival = Long.parseLong(reqArrivalField.getText().trim());
            long duration = Long.parseLong(reqDurationField.getText().trim());
            String metadata = reqMetadataField.getText() == null ? "" : reqMetadataField.getText().trim();

            if (id.isBlank() || label.isBlank() || tier.isBlank() || caps.isEmpty()) {
                showValidationMessage(false, "Request requires ID, Label, Category/Urgency Tier, and Required Capabilities.");
                return;
            }
            ScenarioRequestEntry entry = new ScenarioRequestEntry(
                    id, label, tier, tier, caps, arrival, duration, metadata);
            int existingIdx = -1;
            for (int i = 0; i < requestRows.size(); i++) {
                if (requestRows.get(i).requestId().equals(id)) {
                    existingIdx = i;
                    break;
                }
            }
            if (existingIdx >= 0) {
                requestRows.set(existingIdx, entry);
            } else {
                requestRows.add(entry);
            }
            DomainProfile domain = domainCombo.getValue();
            if (domain != null) {
                validateCurrentDraft(domain);
            }
        } catch (NumberFormatException ex) {
            showValidationMessage(false, "Arrival offset and service duration must be valid integers.");
        }
    }

    @FXML
    private void handleRemoveSelectedRequest() {
        ScenarioRequestEntry selected = requestsTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            requestRows.remove(selected);
            DomainProfile domain = domainCombo.getValue();
            if (domain != null) {
                validateCurrentDraft(domain);
            }
        }
    }

    private void loadDraftFromScenario(CustomScenario scenario) {
        editingScenarioId = scenario.scenarioId();
        editingCreatedAt = scenario.createdAt();
        scenarioNameField.setText(scenario.name());
        scenarioDescField.setText(scenario.description());
        resourceRows.setAll(scenario.resources());
        requestRows.setAll(scenario.requests());
        refreshDomainCategories();
    }

    private CustomScenario buildDraftScenario(DomainProfile domain) {
        String id = (editingScenarioId == null || editingScenarioId.isBlank())
                ? "scen-" + UUID.randomUUID().toString().substring(0, 8)
                : editingScenarioId;
        String name = scenarioNameField.getText() == null ? "" : scenarioNameField.getText().trim();
        String desc = scenarioDescField.getText() == null ? "" : scenarioDescField.getText().trim();
        return new CustomScenario(
                id,
                name,
                desc,
                domain.getDomainId(),
                List.copyOf(resourceRows),
                List.copyOf(requestRows),
                editingCreatedAt,
                Instant.now());
    }

    private ScenarioValidationResult validateCurrentDraft(DomainProfile domain) {
        ScenarioValidationResult result = validator.validate(buildDraftScenario(domain), domain);
        if (result.valid()) {
            showValidationMessage(true, "Valid scenario for domain '" + domain.getDomainName()
                    + "' (" + resourceRows.size() + " resources, " + requestRows.size() + " requests; all servable).");
        } else {
            showValidationMessage(false, String.join(" | ", result.errors()));
        }
        return result;
    }

    private void showValidationMessage(boolean ok, String text) {
        validationBannerLabel.getStyleClass().removeAll("status-ok", "status-error");
        validationBannerLabel.getStyleClass().add(ok ? "status-ok" : "status-error");
        validationBannerLabel.setText(text);
    }

    private void refreshDomainCategories() {
        DomainProfile domain = domainCombo.getValue();
        if (domain == null) {
            reqTierCombo.getItems().clear();
            return;
        }
        reqTierCombo.setItems(FXCollections.observableArrayList(domain.getRequestCategories()));
        if (!reqTierCombo.getItems().isEmpty()) {
            reqTierCombo.setValue(reqTierCombo.getItems().getFirst());
        }
        updateRequestUrgencyPreview();
        requestsTable.refresh();
        if (session != null && (!resourceRows.isEmpty() || !requestRows.isEmpty())) {
            validateCurrentDraft(domain);
        }
    }

    private void updateRequestUrgencyPreview() {
        DomainProfile domain = domainCombo.getValue();
        String tier = reqTierCombo.getValue();
        if (domain == null || tier == null || tier.isBlank()) {
            reqUrgencyPreviewLabel.setText("Domain Urgency: —");
            return;
        }
        try {
            DomainUrgencyResult res = domain.getAdapter().evaluateUrgency(new DomainRequestSpec(
                    "PREVIEW", "Preview", tier, tier, Set.of("GENERAL"), 0, 60));
            reqUrgencyPreviewLabel.setText(String.format("Domain Urgency: %.2f (%s)",
                    res.getNormalizedUrgency(), tier));
        } catch (RuntimeException ex) {
            reqUrgencyPreviewLabel.setText("Domain Urgency: Invalid");
        }
    }

    private String evaluateRequestUrgencyText(ScenarioRequestEntry entry) {
        DomainProfile domain = domainCombo.getValue();
        if (domain == null) {
            return "—";
        }
        try {
            DomainUrgencyResult res = domain.getAdapter().evaluateUrgency(new DomainRequestSpec(
                    entry.requestId(),
                    entry.label(),
                    entry.serviceCategory(),
                    entry.priorityTier(),
                    entry.requiredCapabilities(),
                    entry.arrivalOffsetSeconds(),
                    entry.serviceDurationSeconds()));
            return String.format("%.2f — %s", res.getNormalizedUrgency(), res.getExplanation());
        } catch (RuntimeException ex) {
            return "Invalid: " + ex.getMessage();
        }
    }

    private void updateScenarioButtons() {
        boolean hasSelection = scenarioListView.getSelectionModel().getSelectedItem() != null;
        loadSelectedBtn.setDisable(!hasSelection);
        duplicateScenarioBtn.setDisable(!hasSelection);
        renameScenarioBtn.setDisable(!hasSelection);
        deleteScenarioBtn.setDisable(!hasSelection);
    }

    private void notifyStatus(String message, boolean error) {
        if (statusNotifier != null) {
            statusNotifier.accept((error ? "ERROR|" : "OK|") + message);
        }
    }
}
