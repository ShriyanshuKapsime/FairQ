package com.fairqueue.demo.controller;

import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.ahp.ConsistencyAnalyzer;
import com.fairqueue.core.ahp.PairwiseComparisonMatrix;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import com.fairqueue.simulation.persistence.WeightProfileOrigin;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Controller for the AHP Policy Studio workspace.
 *
 * <p>Delegates all pairwise matrix validation, eigenvector/column-average weight calculation,
 * and consistency analysis to {@link AhpWeightCalculator} in {@code fairqueue-core}.
 */
public final class AhpPolicyStudioController implements ApplicationSession.SessionObserver {

    public record SaatyChoice(double ratio, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    private final AhpWeightCalculator ahpCalculator = new AhpWeightCalculator();
    private ApplicationSession session;
    private Consumer<String> statusNotifier;
    private WeightProfile latestComputedProfile;
    private int customCounter = 1;

    private final ObservableList<StoredWeightProfile> savedProfiles = FXCollections.observableArrayList();

    // Comparison selectors
    @FXML private ComboBox<SaatyChoice> uVsACombo;
    @FXML private ComboBox<SaatyChoice> uVsFCombo;
    @FXML private ComboBox<SaatyChoice> aVsFCombo;
    @FXML private ComboBox<AhpWeightCalculator.CalculationMethod> methodCombo;

    // 3x3 reciprocal matrix display
    @FXML private Label mUA;
    @FXML private Label mUF;
    @FXML private Label mAU;
    @FXML private Label mAF;
    @FXML private Label mFU;
    @FXML private Label mFA;

    // Derived weights & bars
    @FXML private Label wULabel;
    @FXML private Label wALabel;
    @FXML private Label wFLabel;
    @FXML private Label wSumLabel;
    @FXML private ProgressBar wUBar;
    @FXML private ProgressBar wABar;
    @FXML private ProgressBar wFBar;

    // Consistency display
    @FXML private Label lambdaMaxLabel;
    @FXML private Label ciLabel;
    @FXML private Label riLabel;
    @FXML private Label crLabel;
    @FXML private Label consistencyStatusLabel;
    @FXML private CheckBox acknowledgeWarningCheck;

    // Save / apply / manage controls
    @FXML private TextField customProfileNameField;
    @FXML private Button saveCustomBtn;
    @FXML private Button applyComputedBtn;

    // Direct user custom profile fields
    @FXML private TextField directProfileNameField;
    @FXML private TextField directWuField;
    @FXML private TextField directWaField;
    @FXML private TextField directWfField;
    @FXML private Button saveDirectCustomBtn;

    // Presets & saved profiles table + CRUD + Comparison
    @FXML private TextField profileManageNameField;
    @FXML private Button duplicateProfileBtn;
    @FXML private Button renameProfileBtn;
    @FXML private Button deleteProfileBtn;
    @FXML private TableView<StoredWeightProfile> profilesTable;
    @FXML private TableColumn<StoredWeightProfile, String> profLabelCol;
    @FXML private TableColumn<StoredWeightProfile, String> profOriginCol;
    @FXML private TableColumn<StoredWeightProfile, String> profWuCol;
    @FXML private TableColumn<StoredWeightProfile, String> profWaCol;
    @FXML private TableColumn<StoredWeightProfile, String> profWfCol;
    @FXML private TableColumn<StoredWeightProfile, String> profCrCol;
    @FXML private Button applySelectedProfileBtn;
    @FXML private ComboBox<StoredWeightProfile> compareLeftCombo;
    @FXML private ComboBox<StoredWeightProfile> compareRightCombo;
    @FXML private Label comparisonSummaryLabel;

    @FXML
    public void initialize() {
        configureComparisonChoices(uVsACombo, "Urgency", "Aging");
        configureComparisonChoices(uVsFCombo, "Urgency", "Fairness Debt");
        configureComparisonChoices(aVsFCombo, "Aging", "Fairness Debt");

        methodCombo.setItems(FXCollections.observableArrayList(AhpWeightCalculator.CalculationMethod.values()));
        methodCombo.setValue(AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR);

        uVsACombo.setOnAction(e -> recalculateAhp());
        uVsFCombo.setOnAction(e -> recalculateAhp());
        aVsFCombo.setOnAction(e -> recalculateAhp());
        methodCombo.setOnAction(e -> recalculateAhp());
        acknowledgeWarningCheck.setOnAction(e -> updateActionButtons());

        configureProfilesTable();
        configureComparisonSelectors();
        recalculateAhp();
    }

    public void bind(ApplicationSession session, Consumer<String> statusNotifier) {
        this.session = session;
        this.statusNotifier = statusNotifier;
        this.session.addObserver(this);
        refreshStoredProfiles(session.getStoredWeightProfiles());
        if (!savedProfiles.isEmpty()) {
            profilesTable.getSelectionModel().selectFirst();
        }
    }

    @Override
    public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
        // Studio reacts primarily to saved weight profile changes and direct actions.
    }

    @Override
    public void onStoredProfilesChanged(List<StoredWeightProfile> profiles) {
        refreshStoredProfiles(profiles);
    }

    @FXML
    private void handleRecalculate() {
        recalculateAhp();
    }

    @FXML
    private void handleSaveAhpProfile() {
        if (session == null || latestComputedProfile == null) {
            return;
        }
        String rawName = customProfileNameField.getText();
        String name = (rawName == null || rawName.isBlank())
                ? "Custom AHP #" + customCounter++
                : rawName.trim();
        String id = "custom-ahp-" + slug(name) + "-" + UUID.randomUUID().toString().substring(0, 6);
        WeightProfile named = ahpCalculator.buildThreeCriterionProfile(
                id,
                "1.0-ahp",
                "AHP: " + name,
                latestComputedProfile.getSourceMatrix().orElseThrow(),
                methodCombo.getValue(),
                Instant.now(),
                false);
        StoredWeightProfile stored = new StoredWeightProfile(named, WeightProfileOrigin.AHP_GENERATED);
        session.saveStoredWeightProfile(stored);
        profilesTable.getSelectionModel().select(stored);
        customProfileNameField.clear();
        notifyStatus("Saved persistent AHP-generated weight profile '" + named.getLabel() + "'.", false);
    }

    @FXML
    private void handleSaveDirectCustomProfile() {
        if (session == null) {
            return;
        }
        try {
            double wU = Double.parseDouble(directWuField.getText().trim());
            double wA = Double.parseDouble(directWaField.getText().trim());
            double wF = Double.parseDouble(directWfField.getText().trim());
            String rawName = directProfileNameField.getText();
            String label = (rawName == null || rawName.isBlank())
                    ? "User Custom #" + customCounter++
                    : rawName.trim();
            String id = "user-custom-" + slug(label) + "-" + UUID.randomUUID().toString().substring(0, 6);
            WeightProfile profile = WeightProfile.of(
                    id, "1.0-custom", label, wU, wA, wF, Instant.now(), false);
            StoredWeightProfile stored = new StoredWeightProfile(profile, WeightProfileOrigin.USER_CUSTOM);
            session.saveStoredWeightProfile(stored);
            profilesTable.getSelectionModel().select(stored);
            directProfileNameField.clear();
            notifyStatus("Saved persistent User Custom profile '" + profile.getLabel() + "'.", false);
        } catch (RuntimeException ex) {
            notifyStatus("Invalid custom weights: " + ex.getMessage(), true);
        }
    }

    @FXML
    private void handleDuplicateSelectedProfile() {
        StoredWeightProfile selected = profilesTable.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        String rawName = profileManageNameField.getText();
        String copyLabel = (rawName == null || rawName.isBlank())
                ? selected.profile().getLabel() + " (Copy)"
                : rawName.trim();
        String copyId = "copy-" + slug(copyLabel) + "-" + UUID.randomUUID().toString().substring(0, 6);
        StoredWeightProfile copy = session.duplicateWeightProfile(selected, copyId, copyLabel);
        profilesTable.getSelectionModel().select(copy);
        profileManageNameField.clear();
        notifyStatus("Duplicated profile as '" + copy.profile().getLabel() + "'.", false);
    }

    @FXML
    private void handleRenameSelectedProfile() {
        StoredWeightProfile selected = profilesTable.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        String rawName = profileManageNameField.getText();
        if (rawName == null || rawName.isBlank()) {
            notifyStatus("Enter a new profile name in the Rename/Duplicate box first.", true);
            return;
        }
        try {
            String newLabel = rawName.trim();
            String newId = slug(newLabel) + "-" + UUID.randomUUID().toString().substring(0, 6);
            StoredWeightProfile updated = session.renameWeightProfile(selected, newId, newLabel);
            profilesTable.getSelectionModel().select(updated);
            profileManageNameField.clear();
            notifyStatus("Renamed profile to '" + updated.profile().getLabel() + "'.", false);
        } catch (RuntimeException ex) {
            notifyStatus(ex.getMessage(), true);
        }
    }

    @FXML
    private void handleDeleteSelectedProfile() {
        StoredWeightProfile selected = profilesTable.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        try {
            session.deleteWeightProfile(selected.profile().getProfileId());
            notifyStatus("Deleted profile '" + selected.profile().getLabel() + "'.", false);
        } catch (RuntimeException ex) {
            notifyStatus(ex.getMessage(), true);
        }
    }

    @FXML
    private void handleApplyComputedToEngine() {
        if (session == null || latestComputedProfile == null) {
            return;
        }
        WeightProfile toApply = latestComputedProfile;
        session.runAsync(
                () -> {
                    session.applyWeightProfile(toApply, true);
                    return toApply;
                },
                applied -> notifyStatus(String.format(
                        "Applied AHP weights (wU=%.3f, wA=%.3f, wF=%.3f) to FairQueue AFAS.",
                        applied.getUrgencyWeight(), applied.getAgingWeight(), applied.getFairnessDebtWeight()),
                        false),
                err -> notifyStatus("Failed to apply AHP profile: " + err.getMessage(), true)
        );
    }

    @FXML
    private void handleApplySelectedSavedProfile() {
        StoredWeightProfile selected = profilesTable.getSelectionModel().getSelectedItem();
        if (session == null || selected == null) {
            return;
        }
        WeightProfile profile = selected.profile();
        session.runAsync(
                () -> {
                    session.applyWeightProfile(profile, true);
                    return profile;
                },
                applied -> notifyStatus("Applied profile '" + applied.getLabel() + "' (" + formatOrigin(selected.origin()) + ") to FairQueue AFAS.", false),
                err -> notifyStatus("Failed to apply selected profile: " + err.getMessage(), true)
        );
    }

    public void setComparisons(double uVsA, double uVsF, double aVsF) {
        selectClosestChoice(uVsACombo, uVsA);
        selectClosestChoice(uVsFCombo, uVsF);
        selectClosestChoice(aVsFCombo, aVsF);
        recalculateAhp();
    }

    public WeightProfile getLatestComputedProfile() {
        return latestComputedProfile;
    }

    private void recalculateAhp() {
        SaatyChoice ua = uVsACombo.getValue();
        SaatyChoice uf = uVsFCombo.getValue();
        SaatyChoice af = aVsFCombo.getValue();
        AhpWeightCalculator.CalculationMethod method = methodCombo.getValue();
        if (ua == null || uf == null || af == null || method == null) {
            return;
        }

        PairwiseComparisonMatrix matrix = PairwiseComparisonMatrix.forThreeCriteria(
                ua.ratio(), uf.ratio(), af.ratio());
        latestComputedProfile = ahpCalculator.buildThreeCriterionProfile(
                "ahp-studio-preview",
                "1.0-ahp",
                "AHP Studio Calculation",
                matrix,
                method,
                Instant.now(),
                false);

        mUA.setText(formatMatrixRatio(matrix.getEntry(0, 1)));
        mUF.setText(formatMatrixRatio(matrix.getEntry(0, 2)));
        mAU.setText(formatMatrixRatio(matrix.getEntry(1, 0)));
        mAF.setText(formatMatrixRatio(matrix.getEntry(1, 2)));
        mFU.setText(formatMatrixRatio(matrix.getEntry(2, 0)));
        mFA.setText(formatMatrixRatio(matrix.getEntry(2, 1)));

        double wU = latestComputedProfile.getUrgencyWeight();
        double wA = latestComputedProfile.getAgingWeight();
        double wF = latestComputedProfile.getFairnessDebtWeight();
        wULabel.setText(String.format("%.4f (%.1f%%)", wU, wU * 100.0));
        wALabel.setText(String.format("%.4f (%.1f%%)", wA, wA * 100.0));
        wFLabel.setText(String.format("%.4f (%.1f%%)", wF, wF * 100.0));
        wSumLabel.setText(String.format("Sum wU + wA + wF = %.4f", wU + wA + wF));
        wUBar.setProgress(wU);
        wABar.setProgress(wA);
        wFBar.setProgress(wF);

        ConsistencyAnalyzer.ConsistencyReport report =
                latestComputedProfile.getConsistencyReport().orElseThrow();
        lambdaMaxLabel.setText(String.format("%.4f", report.lambdaMax()));
        ciLabel.setText(String.format("%.4f", report.consistencyIndex()));
        riLabel.setText(String.format("%.2f (n=3)", report.randomIndex()));
        crLabel.setText(String.format("%.4f", report.consistencyRatio()));

        consistencyStatusLabel.getStyleClass().removeAll("status-ok", "status-error");
        if (report.warningTriggered()) {
            consistencyStatusLabel.getStyleClass().add("status-error");
            consistencyStatusLabel.setText(report.message());
            acknowledgeWarningCheck.setDisable(false);
        } else {
            consistencyStatusLabel.getStyleClass().add("status-ok");
            consistencyStatusLabel.setText(report.message());
            acknowledgeWarningCheck.setSelected(false);
            acknowledgeWarningCheck.setDisable(true);
        }
        updateActionButtons();
    }

    private void updateActionButtons() {
        boolean blockedByInconsistency = latestComputedProfile != null
                && latestComputedProfile.getConsistencyReport().map(ConsistencyAnalyzer.ConsistencyReport::warningTriggered).orElse(false)
                && !acknowledgeWarningCheck.isSelected();
        saveCustomBtn.setDisable(blockedByInconsistency);
        applyComputedBtn.setDisable(blockedByInconsistency);
        StoredWeightProfile selected = profilesTable.getSelectionModel().getSelectedItem();
        boolean noneSelected = selected == null;
        boolean builtIn = selected != null && selected.origin() == WeightProfileOrigin.BUILTIN_PRESET;
        applySelectedProfileBtn.setDisable(noneSelected);
        duplicateProfileBtn.setDisable(noneSelected);
        renameProfileBtn.setDisable(noneSelected || builtIn);
        deleteProfileBtn.setDisable(noneSelected || builtIn);
    }

    private void configureComparisonChoices(ComboBox<SaatyChoice> combo, String left, String right) {
        List<SaatyChoice> choices = new ArrayList<>();
        for (int s = 9; s >= 2; s--) {
            choices.add(new SaatyChoice(s, String.format("%d : 1 — %s preferred (%s)", s, left, saatyDescription(s))));
        }
        choices.add(new SaatyChoice(1.0, String.format("1 : 1 — Equal importance (%s = %s)", left, right)));
        for (int s = 2; s <= 9; s++) {
            choices.add(new SaatyChoice(1.0 / s, String.format("1/%d — %s preferred (%s)", s, right, saatyDescription(s))));
        }
        combo.setItems(FXCollections.observableArrayList(choices));
        // Default illustrative comparison: 3:1 for Urgency vs Aging, 5:1 for Urgency vs Debt, 2:1 for Aging vs Debt.
        if ("Urgency".equals(left) && "Aging".equals(right)) {
            selectClosestChoice(combo, 3.0);
        } else if ("Urgency".equals(left) && "Fairness Debt".equals(right)) {
            selectClosestChoice(combo, 5.0);
        } else {
            selectClosestChoice(combo, 2.0);
        }
    }

    private void configureProfilesTable() {
        profLabelCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().profile().getLabel()));
        profOriginCol.setCellValueFactory(d -> new SimpleStringProperty(formatOrigin(d.getValue().origin())));
        profWuCol.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.3f", d.getValue().profile().getUrgencyWeight())));
        profWaCol.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.3f", d.getValue().profile().getAgingWeight())));
        profWfCol.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.3f", d.getValue().profile().getFairnessDebtWeight())));
        profCrCol.setCellValueFactory(d -> {
            WeightProfile p = d.getValue().profile();
            String crText = p.getConsistencyReport()
                    .map(r -> String.format("CR=%.4f%s", r.consistencyRatio(), r.warningTriggered() ? " (!)" : ""))
                    .orElse("Direct");
            String methodText = p.getCalculationMethod()
                    .map(m -> " [" + (m == AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR ? "Eigenvector" : "Norm-Col") + "]")
                    .orElse("");
            return new SimpleStringProperty(crText + methodText);
        });
        profilesTable.setItems(savedProfiles);
        profilesTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            if (n != null) {
                profileManageNameField.setText(n.profile().getLabel());
            }
            updateActionButtons();
        });
    }

    private void configureComparisonSelectors() {
        configureComboRenderer(compareLeftCombo);
        configureComboRenderer(compareRightCombo);
        compareLeftCombo.setItems(savedProfiles);
        compareRightCombo.setItems(savedProfiles);
        compareLeftCombo.setOnAction(e -> updateProfileComparison());
        compareRightCombo.setOnAction(e -> updateProfileComparison());
    }

    private void configureComboRenderer(ComboBox<StoredWeightProfile> combo) {
        combo.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(StoredWeightProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.profile().getLabel() + " [" + formatOrigin(item.origin()) + "]");
            }
        });
        combo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(StoredWeightProfile item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.profile().getLabel());
            }
        });
    }

    private void refreshStoredProfiles(List<StoredWeightProfile> profiles) {
        StoredWeightProfile prevLeft = compareLeftCombo.getValue();
        StoredWeightProfile prevRight = compareRightCombo.getValue();
        savedProfiles.setAll(profiles);
        if (!savedProfiles.isEmpty()) {
            if (prevLeft == null || !savedProfiles.contains(prevLeft)) {
                compareLeftCombo.setValue(savedProfiles.getFirst());
            }
            if (prevRight == null || !savedProfiles.contains(prevRight)) {
                compareRightCombo.setValue(savedProfiles.get(Math.min(1, savedProfiles.size() - 1)));
            }
        }
        updateProfileComparison();
        updateActionButtons();
    }

    private void updateProfileComparison() {
        StoredWeightProfile left = compareLeftCombo.getValue();
        StoredWeightProfile right = compareRightCombo.getValue();
        if (left == null || right == null) {
            comparisonSummaryLabel.setText("Select two profiles to compare wU, wA, wF weights and AHP consistency.");
            return;
        }
        WeightProfile a = left.profile();
        WeightProfile b = right.profile();
        double dU = b.getUrgencyWeight() - a.getUrgencyWeight();
        double dA = b.getAgingWeight() - a.getAgingWeight();
        double dF = b.getFairnessDebtWeight() - a.getFairnessDebtWeight();
        String crA = a.getConsistencyReport().map(r -> String.format("%.4f", r.consistencyRatio())).orElse("N/A");
        String crB = b.getConsistencyReport().map(r -> String.format("%.4f", r.consistencyRatio())).orElse("N/A");
        comparisonSummaryLabel.setText(String.format(
                "A: %s (%s) [wU=%.3f, wA=%.3f, wF=%.3f, CR=%s]  |  B: %s (%s) [wU=%.3f, wA=%.3f, wF=%.3f, CR=%s]  |  Delta (B - A): dwU=%+.3f, dwA=%+.3f, dwF=%+.3f",
                a.getLabel(), formatOrigin(left.origin()), a.getUrgencyWeight(), a.getAgingWeight(), a.getFairnessDebtWeight(), crA,
                b.getLabel(), formatOrigin(right.origin()), b.getUrgencyWeight(), b.getAgingWeight(), b.getFairnessDebtWeight(), crB,
                dU, dA, dF));
    }

    private static String formatOrigin(WeightProfileOrigin origin) {
        return switch (origin) {
            case BUILTIN_PRESET -> "Built-in Preset";
            case AHP_GENERATED -> "AHP Generated";
            case USER_CUSTOM -> "User Custom";
        };
    }

    private static String slug(String text) {
        String s = text.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return s.isBlank() ? "profile" : s;
    }

    private static void selectClosestChoice(ComboBox<SaatyChoice> combo, double targetRatio) {
        SaatyChoice best = null;
        double bestDiff = Double.MAX_VALUE;
        for (SaatyChoice choice : combo.getItems()) {
            double diff = Math.abs(choice.ratio() - targetRatio);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = choice;
            }
        }
        if (best != null) {
            combo.setValue(best);
        }
    }

    private static String saatyDescription(int s) {
        return switch (s) {
            case 2 -> "Weak";
            case 3 -> "Moderate";
            case 4 -> "Moderate+";
            case 5 -> "Strong";
            case 6 -> "Strong+";
            case 7 -> "Very Strong";
            case 8 -> "Very Strong+";
            case 9 -> "Extreme";
            default -> "Equal";
        };
    }

    private static String formatMatrixRatio(double value) {
        if (Math.abs(value - Math.round(value)) < 1e-6) {
            return String.format("%.0f.00", value);
        }
        double inv = 1.0 / value;
        if (Math.abs(inv - Math.round(inv)) < 1e-6) {
            return String.format("%.3f (1/%d)", value, Math.round(inv));
        }
        return String.format("%.3f", value);
    }

    private void notifyStatus(String message, boolean error) {
        if (statusNotifier != null) {
            statusNotifier.accept((error ? "ERROR|" : "OK|") + message);
        }
    }
}
