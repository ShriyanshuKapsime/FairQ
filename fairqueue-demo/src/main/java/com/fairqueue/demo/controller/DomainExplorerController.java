package com.fairqueue.demo.controller;

import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRequestSpec;
import com.fairqueue.core.integration.DomainResourceSpec;
import com.fairqueue.core.integration.DomainUrgencyResult;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.demo.state.PolicyCatalog;
import com.fairqueue.demo.view.FormattingHelper;
import com.fairqueue.simulation.PolicyComparisonMetrics;
import com.fairqueue.simulation.PolicyComparisonTarget;
import com.fairqueue.simulation.SimulationWorkload;
import com.fairqueue.simulation.persistence.DomainConfigRecord;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Controller for the Domain Explorer workspace enabling safe domain switching, inspection
 * of domain urgency rules/capabilities, loading domain sample scenarios, running quick simulations,
 * and configuring persistent domain parameters.
 */
public final class DomainExplorerController implements ApplicationSession.SessionObserver {

    private ApplicationSession session;
    private Consumer<String> statusNotifier;
    private Runnable openCommandCentreAction;
    private Predicate<DomainProfile> resetConfirmationHandler = DomainExplorerController::confirmResetViaDialog;

    private final ObservableList<DomainProfile> domainProfiles = FXCollections.observableArrayList();
    private final ObservableList<UrgencyRow> urgencyRows = FXCollections.observableArrayList();
    private final ObservableList<DomainResourceSpec> resourceRows = FXCollections.observableArrayList();
    private final ObservableList<DomainRequestSpec> sampleRows = FXCollections.observableArrayList();
    private final ObservableList<PolicyComparisonMetrics> quickSimRows = FXCollections.observableArrayList();

    @FXML private ListView<DomainProfile> domainListView;
    @FXML private Label domainTitleLabel;
    @FXML private Label domainDescriptionLabel;
    @FXML private Label domainDisclaimerLabel;
    @FXML private Label domainDefaultsLabel;

    @FXML private TextField agingSaturationField;
    @FXML private TextField maxDebtField;
    @FXML private TextField debtStepField;
    @FXML private ComboBox<PolicyCatalog.SchedulingPolicyOption> defaultPolicyCombo;
    @FXML private ComboBox<PolicyCatalog.ResourcePolicyOption> defaultResourceCombo;
    @FXML private ComboBox<StoredWeightProfile> domainWeightCombo;
    @FXML private Button resetDomainConfigBtn;
    @FXML private Button saveDomainConfigBtn;

    @FXML private TableView<UrgencyRow> urgencyTable;
    @FXML private TableColumn<UrgencyRow, String> urgTierCol;
    @FXML private TableColumn<UrgencyRow, String> urgScoreCol;

    @FXML private TableView<DomainResourceSpec> resourceSpecTable;
    @FXML private TableColumn<DomainResourceSpec, String> resIdCol;
    @FXML private TableColumn<DomainResourceSpec, String> resNameCol;
    @FXML private TableColumn<DomainResourceSpec, String> resCapsCol;
    @FXML private TableColumn<DomainResourceSpec, String> resRoleCol;

    @FXML private TableView<DomainRequestSpec> sampleRequestTable;
    @FXML private TableColumn<DomainRequestSpec, String> smpIdCol;
    @FXML private TableColumn<DomainRequestSpec, String> smpLabelCol;
    @FXML private TableColumn<DomainRequestSpec, String> smpTierCol;
    @FXML private TableColumn<DomainRequestSpec, String> smpCapsCol;
    @FXML private TableColumn<DomainRequestSpec, String> smpUrgencyExplainCol;

    @FXML private TableView<PolicyComparisonMetrics> quickSimTable;
    @FXML private TableColumn<PolicyComparisonMetrics, String> simPolicyCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> simCompletedCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> simAvgWaitCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> simMaxWaitCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> simBypassesCol;
    @FXML private TableColumn<PolicyComparisonMetrics, String> simUtilCol;

    public record UrgencyRow(String category, String normalizedScore) {
    }

    @FXML
    public void initialize() {
        domainListView.setItems(domainProfiles);
        domainListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(DomainProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getDomainName());
            }
        });
        domainListView.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldVal, newVal) -> renderDomain(newVal));

        urgTierCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().category()));
        urgScoreCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().normalizedScore()));
        urgencyTable.setItems(urgencyRows);

        resIdCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().resourceId()));
        resNameCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().displayName()));
        resCapsCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.join(", ", d.getValue().capabilities().stream().sorted().toList())));
        resRoleCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().roleDescription()));
        resourceSpecTable.setItems(resourceRows);

        smpIdCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().requestId()));
        smpLabelCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().label()));
        smpTierCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().priorityTier()));
        smpCapsCol.setCellValueFactory(d -> new SimpleStringProperty(
                String.join(", ", d.getValue().requiredCapabilities().stream().sorted().toList())));
        smpUrgencyExplainCol.setCellValueFactory(d -> {
            DomainProfile selected = domainListView.getSelectionModel().getSelectedItem();
            if (selected == null) {
                return new SimpleStringProperty("—");
            }
            DomainUrgencyResult res = selected.getAdapter().evaluateUrgency(d.getValue());
            return new SimpleStringProperty(String.format("%.2f — %s", res.getNormalizedUrgency(), res.getExplanation()));
        });
        sampleRequestTable.setItems(sampleRows);

        simPolicyCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getTargetName()));
        simCompletedCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getRequestsCompleted() + " / " + d.getValue().getTotalRequests()));
        simAvgWaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getAverageWaitingDuration().map(FormattingHelper::formatDuration).orElse("—")));
        simMaxWaitCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getMaxWaitingDuration().map(FormattingHelper::formatDuration).orElse("—")));
        simBypassesCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getTotalBypasses())));
        simUtilCol.setCellValueFactory(d -> new SimpleStringProperty(
                FormattingHelper.formatUtilization(d.getValue().getResourceUtilizationRatio())));
        quickSimTable.setItems(quickSimRows);

        defaultPolicyCombo.setItems(FXCollections.observableArrayList(PolicyCatalog.SchedulingPolicyOption.values()));
        defaultResourceCombo.setItems(FXCollections.observableArrayList(PolicyCatalog.ResourcePolicyOption.values()));
        domainWeightCombo.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(StoredWeightProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.profile().getLabel());
            }
        });
        domainWeightCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(StoredWeightProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.profile().getLabel());
            }
        });
    }

    public void bind(
            ApplicationSession session,
            Consumer<String> statusNotifier,
            Runnable openCommandCentreAction) {
        this.session = session;
        this.statusNotifier = statusNotifier;
        this.openCommandCentreAction = openCommandCentreAction;
        this.session.addObserver(this);

        domainWeightCombo.setItems(FXCollections.observableArrayList(session.getStoredWeightProfiles()));
        domainProfiles.setAll(session.listDomainProfiles());
        if (!domainProfiles.isEmpty()) {
            domainListView.getSelectionModel().selectFirst();
        }
    }

    @Override
    public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
        // Domain Explorer responds to profile & domain selection changes.
    }

    @Override
    public void onStoredProfilesChanged(List<StoredWeightProfile> profiles) {
        StoredWeightProfile selected = domainWeightCombo.getValue();
        domainWeightCombo.setItems(FXCollections.observableArrayList(profiles));
        if (selected != null) {
            profiles.stream()
                    .filter(p -> p.profile().getProfileId().equals(selected.profile().getProfileId()))
                    .findFirst()
                    .ifPresent(domainWeightCombo::setValue);
        }
    }

    @FXML
    private void handleSaveDomainConfig() {
        DomainProfile profile = domainListView.getSelectionModel().getSelectedItem();
        if (session == null || profile == null) {
            return;
        }
        try {
            long agingSec = Long.parseLong(agingSaturationField.getText().trim());
            int maxDebt = Integer.parseInt(maxDebtField.getText().trim());
            int debtStep = Integer.parseInt(debtStepField.getText().trim());
            PolicyCatalog.SchedulingPolicyOption schedOpt = defaultPolicyCombo.getValue();
            PolicyCatalog.ResourcePolicyOption resOpt = defaultResourceCombo.getValue();
            StoredWeightProfile weightOpt = domainWeightCombo.getValue();
            if (schedOpt == null || resOpt == null || weightOpt == null) {
                notifyStatus("Select scheduling policy, resource strategy, and weight profile.", true);
                return;
            }
            DomainConfigRecord record = new DomainConfigRecord(
                    profile.getDomainId(),
                    agingSec,
                    maxDebt,
                    debtStep,
                    schedOpt.createPolicy().getName(),
                    resOpt.createPolicy().getName(),
                    weightOpt.profile().getProfileId());
            session.saveDomainConfiguration(record);
            renderDomain(profile);
            notifyStatus("Saved persistent configuration for '" + profile.getDomainName() + "'.", false);
        } catch (RuntimeException ex) {
            notifyStatus("Invalid domain configuration: " + ex.getMessage(), true);
        }
    }

    @FXML
    private void handleResetDomainConfig() {
        DomainProfile profile = domainListView.getSelectionModel().getSelectedItem();
        if (session == null || profile == null) {
            return;
        }
        if (session.getDomainConfigOverride(profile.getDomainId()).isEmpty()) {
            notifyStatus("Domain '" + profile.getDomainName() + "' is already using built-in defaults.", false);
            return;
        }
        if (!resetConfirmationHandler.test(profile)) {
            notifyStatus("Reset cancelled; persistent configuration kept for '" + profile.getDomainName() + "'.", false);
            return;
        }
        session.resetDomainConfiguration(profile.getDomainId());
        renderDomain(profile);
        notifyStatus("Reset '" + profile.getDomainName() + "' to built-in default configuration.", false);
    }

    public void setResetConfirmationHandlerForTest(Predicate<DomainProfile> handler) {
        this.resetConfirmationHandler = handler == null
                ? DomainExplorerController::confirmResetViaDialog
                : handler;
    }

    private static boolean confirmResetViaDialog(DomainProfile profile) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Reset Domain Configuration");
        confirm.setHeaderText("Reset '" + profile.getDomainName() + "' to Built-in Defaults?");
        confirm.setContentText("This deletes only the saved override for '" + profile.getDomainId()
                + "'. Built-in presets and unrelated saved data will not be modified.");
        return confirm.showAndWait().filter(btn -> btn == ButtonType.OK).isPresent();
    }

    @FXML
    private void handleLoadProfileOnly() {
        applySelectedDomain(false);
    }

    @FXML
    private void handleLoadSampleScenario() {
        applySelectedDomain(true);
        if (openCommandCentreAction != null) {
            openCommandCentreAction.run();
        }
    }

    @FXML
    private void handleRunDomainSimulation() {
        DomainProfile profile = domainListView.getSelectionModel().getSelectedItem();
        if (profile == null || session == null) {
            return;
        }
        SimulationWorkload workload = SimulationWorkload.fromDomainProfile(profile);
        List<PolicyComparisonTarget> targets = List.of(
                new PolicyComparisonTarget("FCFS", new FcfsPolicy()),
                new PolicyComparisonTarget("Static Priority", new StaticPriorityPolicy()),
                new PolicyComparisonTarget("FairQueue AFAS", new FairQueuePolicy())
        );

        session.runAsync(
                () -> session.runPolicyComparison(workload, targets),
                results -> {
                    quickSimRows.setAll(results);
                    notifyStatus("Executed deterministic simulation on '" + profile.getDomainName()
                            + "' illustrative workload across FCFS, Static Priority, and FairQueue AFAS.", false);
                },
                err -> notifyStatus("Simulation failed: " + err.getMessage(), true)
        );
    }

    private void applySelectedDomain(boolean loadSample) {
        DomainProfile profile = domainListView.getSelectionModel().getSelectedItem();
        if (profile == null || session == null) {
            return;
        }
        session.runAsync(
                () -> {
                    session.switchDomain(profile, loadSample);
                    return profile;
                },
                switched -> notifyStatus("Switched domain to '" + switched.getDomainName()
                        + "' (previous state cleared" + (loadSample ? ", illustrative sample loaded" : "") + ").", false),
                err -> notifyStatus("Domain switch failed: " + err.getMessage(), true)
        );
    }

    private void renderDomain(DomainProfile profile) {
        quickSimRows.clear();
        if (profile == null) {
            domainTitleLabel.setText("Select a Domain");
            domainDescriptionLabel.setText("—");
            domainDisclaimerLabel.setText("—");
            domainDefaultsLabel.setText("—");
            resetDomainConfigBtn.setDisable(true);
            urgencyRows.clear();
            resourceRows.clear();
            sampleRows.clear();
            return;
        }

        domainTitleLabel.setText(profile.getDomainName());
        domainDescriptionLabel.setText(profile.getDescription());
        domainDisclaimerLabel.setText(profile.getDisclaimerNote());

        var qp = session != null ? session.resolveEffectiveQueueProfile(profile) : profile.getQueueProfile();
        var wp = qp.getWeightProfile();
        Optional<DomainConfigRecord> override = session != null
                ? session.getDomainConfigOverride(profile.getDomainId())
                : Optional.empty();
        resetDomainConfigBtn.setDisable(override.isEmpty());
        String policyName = override.map(DomainConfigRecord::defaultSchedulingPolicyId)
                .orElse(profile.getDefaultSchedulingPolicy().getName());

        domainDefaultsLabel.setText(String.format(
                "%sPolicy: %s  |  Resource Strategy: %s  |  Weights (%s): wU=%.2f, wA=%.2f, wF=%.2f  |  Aging Saturation: %s  |  Dmax: %d",
                override.isPresent() ? "[Saved Config] " : "[Built-in Default] ",
                policyName,
                qp.getResourceSelectionPolicy().getName(),
                wp.getLabel(),
                wp.getUrgencyWeight(),
                wp.getAgingWeight(),
                wp.getFairnessDebtWeight(),
                FormattingHelper.formatDuration(qp.getAgingPolicyConfig().getAgingSaturationTime()),
                qp.getFairnessPolicyConfig().getMaxDebt()));

        agingSaturationField.setText(String.valueOf(qp.getAgingPolicyConfig().getAgingSaturationTime().toSeconds()));
        maxDebtField.setText(String.valueOf(qp.getFairnessPolicyConfig().getMaxDebt()));
        debtStepField.setText(String.valueOf(qp.getFairnessPolicyConfig().getIncrementStep()));
        PolicyCatalog.SchedulingPolicyOption.fromPolicyName(policyName).ifPresent(defaultPolicyCombo::setValue);
        PolicyCatalog.ResourcePolicyOption.fromPolicyName(qp.getResourceSelectionPolicy().getName()).ifPresent(defaultResourceCombo::setValue);
        if (session != null) {
            session.getStoredWeightProfiles().stream()
                    .filter(s -> s.profile().getProfileId().equals(wp.getProfileId()))
                    .findFirst()
                    .ifPresent(domainWeightCombo::setValue);
        }

        List<UrgencyRow> rows = new ArrayList<>();
        for (String cat : profile.getRequestCategories()) {
            Double score = profile.getUrgencyCategoryScores().get(cat);
            rows.add(new UrgencyRow(cat, score == null ? "—" : String.format("%.2f", score)));
        }
        urgencyRows.setAll(rows);
        resourceRows.setAll(profile.getDefaultResources());
        sampleRows.setAll(profile.getIllustrativeSampleRequests());
    }

    private void notifyStatus(String message, boolean error) {
        if (statusNotifier != null) {
            statusNotifier.accept((error ? "ERROR|" : "OK|") + message);
        }
    }
}
