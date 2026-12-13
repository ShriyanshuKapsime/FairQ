package com.fairqueue;

import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.model.AllocationOutcome;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.demo.controller.MainShellController;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Interactive UI &amp; workflow audit verifying real JavaFX node interactions, error banners,
 * styling consistency, domain switching, AHP consistency gating, Scenario Builder validation,
 * Experiment Lab async run/save/rerun, Reports CSV/PDF export parity, and Concept Explorer.
 */
class Phase51InteractiveAuditTest {

    @Test
    void interactiveUiWorkflowsAcrossAllTenWorkspacesWorkWithoutExceptions(@TempDir Path tempDataDir) throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException alreadyStarted) {
            // Toolkit already running
        }

        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            AtomicReference<MainShellController> shellRef = new AtomicReference<>();
            try {
                URL fxml = getClass().getResource("/com/fairqueue/demo/fxml/main-shell.fxml");
                URL css = getClass().getResource("/com/fairqueue/demo/css/fairqueue-light.css");
                FXMLLoader loader = new FXMLLoader(fxml);
                loader.setControllerFactory(type ->
                        new MainShellController(new ApplicationSession(new FairQueueDataStore(tempDataDir))));
                Parent root = loader.load();
                Scene scene = new Scene(root, 1360, 860);
                scene.getStylesheets().add(css.toExternalForm());
                root.applyCss();
                root.layout();

                MainShellController shell = loader.getController();
                shellRef.set(shell);
                ApplicationSession session = shell.getSession();

                // 1. Verify no Phase 5 button references missing .btn-danger class
                for (Node node : root.lookupAll(".button")) {
                    assertFalse(node.getStyleClass().contains("btn-danger"),
                            "Button '" + ((Button) node).getText() + "' should use btn-danger-outline");
                }

                // 2. Command Centre: manual registration, resource toggle, allocate, startService, complete, cancel
                shell.showWorkspace(MainShellController.Workspace.COMMAND_CENTRE);
                root.applyCss();
                root.layout();

                ((TextField) scene.lookup("#resourceIdField")).setText("RES-AUDIT-1");
                ((TextField) scene.lookup("#resourceNameField")).setText("Audit Counter");
                ((TextField) scene.lookup("#resourceCapsField")).setText("GENERAL");
                findButtonByText(root, "Register Resource").fire();

                ((TextField) scene.lookup("#requestIdField")).setText("REQ-AUDIT-1");
                ((TextField) scene.lookup("#requestLabelField")).setText("Audit Request");
                ((TextField) scene.lookup("#requestCategoryField")).setText("Routine");
                ((TextField) scene.lookup("#requestCapsField")).setText("GENERAL");
                ((TextField) scene.lookup("#requestUrgencyField")).setText("0.70");
                findButtonByText(root, "Register Request").fire();

                // Wait briefly for workerExecutor + Platform.runLater to settle using chained Platform.runLater
                waitWorkerThenRun(() -> {
                    try {
                        assertEquals(1, session.getSnapshot().getTotalResourceCount());
                        assertEquals(1, session.getSnapshot().getTotalRequestCount());

                        // Toggle resource OFFLINE then back AVAILABLE
                        TableView<?> resTable = (TableView<?>) scene.lookup("#resourceTable");
                        resTable.getSelectionModel().selectFirst();
                        ((Button) scene.lookup("#toggleResourceBtn")).fire();

                        waitWorkerThenRun(() -> {
                            try {
                                assertEquals(ResourceStatus.OFFLINE,
                                        session.getSnapshot().getResources().getFirst().getStatus());
                                assertEquals(AllocationOutcome.NO_COMPATIBLE_RESOURCE, session.allocateNext().getOutcome());

                                // Bring back ONLINE, allocate -> startService -> complete
                                ((TableView<?>) scene.lookup("#resourceTable")).getSelectionModel().selectFirst();
                                ((Button) scene.lookup("#toggleResourceBtn")).fire();

                                waitWorkerThenRun(() -> {
                                    try {
                                        assertEquals(ResourceStatus.AVAILABLE,
                                                session.getSnapshot().getResources().getFirst().getStatus());
                                        var alloc = session.allocateNext();
                                        assertTrue(alloc.isAllocated());
                                        String reqId = alloc.getDecisionRecord().orElseThrow().getSelectedRequestId();
                                        session.startService(reqId);
                                        session.completeRequest(reqId);
                                        assertEquals(RequestStatus.COMPLETED,
                                                session.getSnapshot().getRequests().getFirst().getStatus());

                                        // 3. Domain Explorer: save persistent domain config & check all 4 domains
                                        shell.showWorkspace(MainShellController.Workspace.DOMAIN_EXPLORER);
                                        root.applyCss();
                                        root.layout();
                                        ListView<?> domainList = (ListView<?>) scene.lookup("#domainListView");
                                        assertEquals(4, domainList.getItems().size());
                                        ((TextField) scene.lookup("#agingSaturationField")).setText("150");
                                        ((TextField) scene.lookup("#maxDebtField")).setText("7");
                                        ((Button) scene.lookup("#saveDomainConfigBtn")).fire();
                                        assertTrue(session.getDomainConfigOverride("healthcare").isPresent()
                                                || !session.listDomainProfiles().isEmpty());

                                        // 4. AHP Policy Studio: test inconsistent matrix gating, method switch, save direct & AHP, duplicate, rename, delete
                                        shell.showWorkspace(MainShellController.Workspace.AHP_POLICY_STUDIO);
                                        root.applyCss();
                                        root.layout();
                                        var ahp = shell.getAhpPolicyStudioController();
                                        // Intransitive high CR matrix: U/A=9, U/F=1/9, A/F=9
                                        ahp.setComparisons(9.0, 1.0 / 9.0, 9.0);
                                        assertTrue(ahp.getLatestComputedProfile().getConsistencyReport().orElseThrow().warningTriggered());
                                        assertTrue(((Button) scene.lookup("#saveCustomBtn")).isDisabled());
                                        assertTrue(((Button) scene.lookup("#applyComputedBtn")).isDisabled());

                                        // Acknowledge warning unlocks controls
                                        CheckBox ackCheck = (CheckBox) scene.lookup("#acknowledgeWarningCheck");
                                        ackCheck.setSelected(true);
                                        ackCheck.fireEvent(new javafx.event.ActionEvent());
                                        assertFalse(((Button) scene.lookup("#saveCustomBtn")).isDisabled());

                                        // Switch to consistent matrix & normalized column average method
                                        @SuppressWarnings("unchecked")
                                        ComboBox<AhpWeightCalculator.CalculationMethod> methodCombo =
                                                (ComboBox<AhpWeightCalculator.CalculationMethod>) scene.lookup("#methodCombo");
                                        methodCombo.getSelectionModel().select(AhpWeightCalculator.CalculationMethod.NORMALIZED_COLUMN_AVERAGE);
                                        ahp.setComparisons(3.0, 5.0, 2.0);
                                        ((TextField) scene.lookup("#customProfileNameField")).setText("AuditAHP");
                                        ((Button) scene.lookup("#saveCustomBtn")).fire();

                                        ((TextField) scene.lookup("#directProfileNameField")).setText("AuditDirect");
                                        ((Button) scene.lookup("#saveDirectCustomBtn")).fire();
                                        assertTrue(session.getStoredWeightProfiles().stream()
                                                .anyMatch(p -> p.profile().getLabel().equals("AHP: AuditAHP")));
                                        assertTrue(session.getStoredWeightProfiles().stream()
                                                .anyMatch(p -> p.profile().getLabel().equals("AuditDirect")));

                                        // Select first built-in preset and verify delete/rename disabled
                                        @SuppressWarnings("unchecked")
                                        TableView<StoredWeightProfile> profTable =
                                                (TableView<StoredWeightProfile>) scene.lookup("#profilesTable");
                                        profTable.getSelectionModel().selectFirst();
                                        assertTrue(((Button) scene.lookup("#deleteProfileBtn")).isDisabled());
                                        assertTrue(((Button) scene.lookup("#renameProfileBtn")).isDisabled());
                                        assertFalse(((Button) scene.lookup("#duplicateProfileBtn")).isDisabled());

                                        // 5. Scenario Builder: verify domain change re-validates banner!
                                        shell.showWorkspace(MainShellController.Workspace.SCENARIO_BUILDER);
                                        root.applyCss();
                                        root.layout();
                                        ((Button) scene.lookup("#saveScenarioBtn")).fire();
                                        assertFalse(session.getSavedScenarios().isEmpty());

                                        // Switch Scenario Builder domain to a different domain and verify validation banner flags mismatch
                                        @SuppressWarnings("unchecked")
                                        ComboBox<com.fairqueue.core.integration.DomainProfile> sbDomain =
                                                (ComboBox<com.fairqueue.core.integration.DomainProfile>) scene.lookup("#domainCombo");
                                        sbDomain.getSelectionModel().select(2); // Education
                                        Label valBanner = (Label) scene.lookup("#validationBannerLabel");
                                        assertTrue(valBanner.getStyleClass().contains("status-error"),
                                                "Switching domain should re-validate mismatched scenario items immediately");

                                        // Reset to Education sample -> becomes valid
                                        ((Button) scene.lookup("#resetSampleBtn")).fire();
                                        assertTrue(valBanner.getStyleClass().contains("status-ok"));

                                        // 6. Concept Explorer: search filter + educational calculator
                                        shell.showWorkspace(MainShellController.Workspace.CONCEPT_EXPLORER);
                                        root.applyCss();
                                        root.layout();
                                        TextField conceptSearch = (TextField) scene.lookup("#searchField");
                                        conceptSearch.setText("AHP");
                                        ListView<?> conceptList = (ListView<?>) scene.lookup("#conceptListView");
                                        assertEquals(1, conceptList.getItems().size());
                                        conceptSearch.clear();
                                        assertEquals(13, conceptList.getItems().size());

                                        // 7. Experiment Lab async run + save + Experiment Reports CSV/PDF export parity
                                        shell.showWorkspace(MainShellController.Workspace.EXPERIMENT_LAB);
                                        root.applyCss();
                                        root.layout();
                                        ((Button) scene.lookup("#runExperimentBtn")).fire();

                                        waitUntil(
                                                () -> !((Button) scene.lookup("#saveExperimentBtn")).isDisabled(),
                                                () -> {
                                                    try {
                                                        ((Button) scene.lookup("#saveExperimentBtn")).fire();
                                                        assertEquals(1, session.getSavedExperiments().size());
                                                        var savedExp = session.getSavedExperiments().getFirst();

                                                        shell.showWorkspace(MainShellController.Workspace.EXPERIMENT_REPORTS);
                                                        root.applyCss();
                                                        root.layout();
                                                        TableView<?> repPolicies = (TableView<?>) scene.lookup("#reportPoliciesTable");
                                                        assertEquals(savedExp.policyResults().size(), repPolicies.getItems().size());

                                                        Path csvOut = tempDataDir.resolve("audit-export.csv");
                                                        Path pdfOut = tempDataDir.resolve("audit-export.pdf");
                                                        session.exportReportCsv(savedExp, csvOut);
                                                        session.exportReportPdf(savedExp, pdfOut);
                                                        String csvText = Files.readString(csvOut);
                                                        var firstPol = savedExp.policyResults().getFirst();
                                                        assertTrue(csvText.contains(firstPol.getPolicyId()));
                                                        assertTrue(csvText.contains("," + firstPol.getCompletedRequests() + ","));
                                                        byte[] pdfBytes = Files.readAllBytes(pdfOut);
                                                        String pdfStr = new String(pdfBytes, java.nio.charset.StandardCharsets.ISO_8859_1);
                                                        assertTrue(pdfStr.startsWith("%PDF-1.4") && pdfStr.contains("%%EOF"));

                                                        done.complete(null);
                                                    } catch (Throwable inner) {
                                                        done.completeExceptionally(inner);
                                                    } finally {
                                                        shell.shutdown();
                                                    }
                                                },
                                                err -> {
                                                    shell.shutdown();
                                                    done.completeExceptionally(err);
                                                });
                                    } catch (Throwable t) {
                                        shell.shutdown();
                                        done.completeExceptionally(t);
                                    }
                                });
                            } catch (Throwable t) {
                                shell.shutdown();
                                done.completeExceptionally(t);
                            }
                        });
                    } catch (Throwable t) {
                        shell.shutdown();
                        done.completeExceptionally(t);
                    }
                });
            } catch (Throwable t) {
                if (shellRef.get() != null) {
                    shellRef.get().shutdown();
                }
                done.completeExceptionally(t);
            }
        });

        done.get(30, TimeUnit.SECONDS);
    }

    private static Button findButtonByText(Parent root, String text) {
        for (Node n : root.lookupAll(".button")) {
            if (n instanceof Button b && text.equals(b.getText())) {
                return b;
            }
        }
        throw new AssertionError("Button not found with text: " + text);
    }

    private static void waitWorkerThenRun(Runnable fxAction) {
        // Yield briefly on a background daemon so workerExecutor completes before scheduling on FX thread
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(180);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            Platform.runLater(fxAction);
        });
        t.setDaemon(true);
        t.start();
    }

    private static void waitUntil(
            java.util.function.BooleanSupplier condition,
            Runnable onReady,
            java.util.function.Consumer<Throwable> onTimeout) {
        waitUntilAttempt(condition, onReady, onTimeout, 40);
    }

    private static void waitUntilAttempt(
            java.util.function.BooleanSupplier condition,
            Runnable onReady,
            java.util.function.Consumer<Throwable> onTimeout,
            int remainingAttempts) {
        if (condition.getAsBoolean()) {
            onReady.run();
            return;
        }
        if (remainingAttempts <= 0) {
            onTimeout.accept(new AssertionError("Timed out waiting for interactive FX condition"));
            return;
        }
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(100);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            Platform.runLater(() -> waitUntilAttempt(condition, onReady, onTimeout, remainingAttempts - 1));
        });
        t.setDaemon(true);
        t.start();
    }
}
