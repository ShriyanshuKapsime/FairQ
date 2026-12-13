package com.fairqueue;

import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.demo.controller.MainShellController;
import com.fairqueue.demo.domain.DomainProfileCatalog;
import com.fairqueue.demo.domain.HospitalDomainAdapter;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URL;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that all Phase 3, Phase 4, and Phase 5 JavaFX workspaces load cleanly, update from
 * real {@code QueueEngine} and persistence operations, and execute end-to-end without leaking state.
 */
class JavaFxShellSmokeTest {

    @Test
    void allWorkspacesLoadAndExecuteEndToEnd(@TempDir Path tempDataDir) throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException alreadyStarted) {
            // JavaFX toolkit already initialized in this JVM
        }

        CompletableFuture<Void> verified = new CompletableFuture<>();
        Platform.runLater(() -> {
            AtomicReference<MainShellController> controllerRef = new AtomicReference<>();
            try {
                URL fxml = getClass().getResource("/com/fairqueue/demo/fxml/main-shell.fxml");
                URL css = getClass().getResource("/com/fairqueue/demo/css/fairqueue-light.css");
                assertNotNull(fxml, "main-shell.fxml resource must exist");
                assertNotNull(css, "fairqueue-light.css resource must exist");

                FXMLLoader loader = new FXMLLoader(fxml);
                loader.setControllerFactory(type ->
                        new MainShellController(new ApplicationSession(new FairQueueDataStore(tempDataDir))));
                Parent root = loader.load();
                Scene scene = new Scene(root, 1340, 840);
                scene.getStylesheets().add(css.toExternalForm());
                root.applyCss();
                root.layout();

                MainShellController controller = loader.getController();
                assertNotNull(controller);
                controllerRef.set(controller);

                var session = controller.getSession();

                // Phase 3 operational checks
                session.loadIllustrativeSample();
                var alloc = session.allocateNext();
                String selectedId = alloc.getDecisionRecord().orElseThrow().getSelectedRequestId();
                session.startService(selectedId);
                session.completeRequest(selectedId);

                // Phase 4 AHP studio checks
                controller.showWorkspace(MainShellController.Workspace.AHP_POLICY_STUDIO);
                var ahpController = controller.getAhpPolicyStudioController();
                ahpController.setComparisons(3.0, 5.0, 2.0);
                var computed = ahpController.getLatestComputedProfile();
                assertNotNull(computed);
                assertEquals(1.0,
                        computed.getUrgencyWeight() + computed.getAgingWeight() + computed.getFairnessDebtWeight(),
                        1e-6);

                // Phase 4 Policy Comparison checks
                controller.showWorkspace(MainShellController.Workspace.POLICY_COMPARISON);
                var cmpResults = controller.getPolicyComparisonController().runComparisonSynchronouslyForTest();
                assertEquals(5, cmpResults.size());

                // Phase 5 workspaces smoke checks
                controller.showWorkspace(MainShellController.Workspace.SCENARIO_BUILDER);
                root.applyCss();
                root.layout();
                TableView<?> scenarioReqTable = (TableView<?>) scene.lookup("#requestsTable");
                assertNotNull(scenarioReqTable);
                assertFalse(scenarioReqTable.getItems().isEmpty());

                controller.showWorkspace(MainShellController.Workspace.EXPERIMENT_LAB);
                root.applyCss();
                root.layout();
                assertNotNull(scene.lookup("#experimentProgressBar"));

                controller.showWorkspace(MainShellController.Workspace.EXPERIMENT_REPORTS);
                root.applyCss();
                root.layout();
                assertNotNull(scene.lookup("#exportCsvBtn"));
                assertNotNull(scene.lookup("#exportPdfBtn"));

                controller.showWorkspace(MainShellController.Workspace.ADVANCED_RESEARCH_LAB);
                root.applyCss();
                root.layout();
                assertNotNull(scene.lookup("#runSweepBtn"));
                assertNotNull(scene.lookup("#heatmapGrid"));
                assertNotNull(scene.lookup("#companionOverlayRoot"));

                controller.showWorkspace(MainShellController.Workspace.CONCEPT_EXPLORER);
                root.applyCss();
                root.layout();
                ListView<?> conceptList = (ListView<?>) scene.lookup("#conceptListView");
                assertNotNull(conceptList);
                assertEquals(13, conceptList.getItems().size());
                Label calcLabel = (Label) scene.lookup("#calcResultLabel");
                assertNotNull(calcLabel);
                assertTrue(calcLabel.getText().contains("Educational S(i) ="));

                // Phase 4 Domain switching checks
                controller.showWorkspace(MainShellController.Workspace.DOMAIN_EXPLORER);
                var hospital = DomainProfileCatalog.createDefaultRegistry()
                        .requireById(HospitalDomainAdapter.DOMAIN_ID);
                session.switchDomain(hospital, true);

                Platform.runLater(() -> {
                    try {
                        controller.showWorkspace(MainShellController.Workspace.COMMAND_CENTRE);
                        root.applyCss();
                        root.layout();

                        TableView<?> queueTable = (TableView<?>) scene.lookup("#queueTable");
                        assertNotNull(queueTable);
                        assertEquals(hospital.getIllustrativeSampleRequests().size(), queueTable.getItems().size());

                        // Verify old Phase 3 completed request did NOT leak across domain switch.
                        Label completedLabel = (Label) scene.lookup("#completedCountLabel");
                        assertNotNull(completedLabel);
                        assertEquals("0", completedLabel.getText());

                        var domainAlloc = session.allocateNext();
                        String patId = domainAlloc.getDecisionRecord().orElseThrow().getSelectedRequestId();
                        session.startService(patId);
                        session.completeRequest(patId);

                        Platform.runLater(() -> {
                            try {
                                controller.showWorkspace(MainShellController.Workspace.ALLOCATION_EXPLORER);
                                root.applyCss();
                                root.layout();
                                ListView<?> decisionList = (ListView<?>) scene.lookup("#decisionListView");
                                assertNotNull(decisionList);
                                assertEquals(1, decisionList.getItems().size());

                                controller.showWorkspace(MainShellController.Workspace.FAIRNESS_TIMELINE);
                                root.applyCss();
                                root.layout();
                                TableView<?> timelineTable = (TableView<?>) scene.lookup("#timelineTable");
                                assertNotNull(timelineTable);
                                assertFalse(timelineTable.getItems().isEmpty());

                                controller.showWorkspace(MainShellController.Workspace.POLICY_COMPARISON);
                                root.applyCss();
                                root.layout();
                                TableView<?> cmpTable = (TableView<?>) scene.lookup("#comparisonTable");
                                assertNotNull(cmpTable);
                                assertEquals(5, cmpTable.getItems().size());

                                assertTrue(session.getSnapshot().getRequests().stream()
                                        .anyMatch(r -> r.getRequestId().equals(patId)
                                                && r.getStatus() == RequestStatus.COMPLETED));
                                verified.complete(null);
                            } catch (Throwable inner2) {
                                verified.completeExceptionally(inner2);
                            } finally {
                                controller.shutdown();
                            }
                        });
                    } catch (Throwable inner) {
                        controller.shutdown();
                        verified.completeExceptionally(inner);
                    }
                });
            } catch (Throwable ex) {
                if (controllerRef.get() != null) {
                    controllerRef.get().shutdown();
                }
                verified.completeExceptionally(ex);
            }
        });

        verified.get(25, TimeUnit.SECONDS);
    }
}
