package com.fairqueue;

import com.fairqueue.demo.controller.AdvancedResearchLabController;
import com.fairqueue.demo.controller.MainShellController;
import com.fairqueue.demo.domain.HospitalDomainAdapter;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.simulation.ExperimentMode;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import com.fairqueue.simulation.sweep.ParameterSweepReport;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TableView;
import javafx.scene.layout.GridPane;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end JavaFX + Persistence workflow test for Phase 6.2 Advanced Research Lab:
 * validates combination preview, live background parameter sweep execution, interactive heatmap
 * rendering, Pareto frontier, drill-down to Experiment Reports, CSV/PDF exports, and restart persistence.
 */
class Phase6ResearchLabWorkflowTest {

    @Test
    void advancedResearchLabExecutesSavesDrillsDownExportsAndPersistsAcrossRestart(@TempDir Path tempDataDir) throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException alreadyStarted) {
            // JavaFX toolkit already running
        }

        CompletableFuture<ParameterSweepReport> executedFuture = new CompletableFuture<>();

        Platform.runLater(() -> {
            MainShellController shell = null;
            try {
                FXMLLoader loader = new FXMLLoader(
                        getClass().getResource("/com/fairqueue/demo/fxml/main-shell.fxml"));
                loader.setControllerFactory(type ->
                        new MainShellController(new ApplicationSession(new FairQueueDataStore(tempDataDir))));
                Parent root = loader.load();
                Scene scene = new Scene(root, 1340, 860);
                scene.getStylesheets().add(
                        getClass().getResource("/com/fairqueue/demo/css/fairqueue-light.css").toExternalForm());
                root.applyCss();
                root.layout();

                shell = loader.getController();
                ApplicationSession session = shell.getSession();

                // Select Hospital domain cleanly
                var hospital = session.listDomainProfiles().stream()
                        .filter(d -> d.getDomainId().equals(HospitalDomainAdapter.DOMAIN_ID))
                        .findFirst().orElseThrow();
                session.switchDomain(hospital, false);

                shell.showWorkspace(MainShellController.Workspace.ADVANCED_RESEARCH_LAB);
                root.applyCss();
                root.layout();

                AdvancedResearchLabController arl = shell.getAdvancedResearchLabController();
                var validation = arl.handlePreviewSweep();
                assertTrue(validation.valid(), "Default sweep preview should be valid");
                assertEquals(5, validation.combinations().size()); // 0.10, 0.30, 0.50, 0.70, 0.90

                // Observe research sweep save workflow
                arl.handleRunSweep();

                // Poll completion gently via FX pulse Wait on worker thread outside runLater
                final MainShellController finalShell = shell;
                new Thread(() -> {
                    try {
                        long deadline = System.currentTimeMillis() + 20_000L;
                        while (System.currentTimeMillis() < deadline) {
                            ParameterSweepReport rep = arl.getDisplayedReport();
                            if (rep != null && rep.combinationResults().size() == 5) {
                                Platform.runLater(() -> {
                                    try {
                                        arl.handleSaveSweep();
                                        root.applyCss();
                                        root.layout();

                                        GridPane heatmap = (GridPane) scene.lookup("#heatmapGrid");
                                        assertNotNull(heatmap);
                                        assertFalse(heatmap.getChildren().isEmpty(), "Heatmap grid should populate cells");

                                        TableView<?> paretoTable = (TableView<?>) scene.lookup("#paretoTable");
                                        assertNotNull(paretoTable);
                                        assertEquals(15, paretoTable.getItems().size()); // 5 combos x 3 default policies

                                        // Click drill-down button -> navigates to Experiment Reports showing combination report
                                        Button openComboBtn = (Button) scene.lookup("#openCombinationReportBtn");
                                        assertNotNull(openComboBtn);
                                        assertFalse(openComboBtn.isDisabled());
                                        openComboBtn.fire();
                                        root.applyCss();
                                        root.layout();

                                        TableView<?> reportPoliciesTable = (TableView<?>) scene.lookup("#reportPoliciesTable");
                                        assertNotNull(reportPoliciesTable);
                                        assertEquals(3, reportPoliciesTable.getItems().size());

                                        finalShell.shutdown();
                                        executedFuture.complete(rep);
                                    } catch (Throwable inner) {
                                        finalShell.shutdown();
                                        executedFuture.completeExceptionally(inner);
                                    }
                                });
                                return;
                            }
                            Thread.sleep(60);
                        }
                        Platform.runLater(finalShell::shutdown);
                        executedFuture.completeExceptionally(new AssertionError("Timed out waiting for Research Sweep completion"));
                    } catch (Throwable t) {
                        executedFuture.completeExceptionally(t);
                    }
                }, "sweep-waiter").start();
            } catch (Throwable ex) {
                if (shell != null) {
                    shell.shutdown();
                }
                executedFuture.completeExceptionally(ex);
            }
        });

        ParameterSweepReport completed = executedFuture.get(30, TimeUnit.SECONDS);
        assertEquals(5, completed.combinationResults().size());
        assertEquals(ExperimentMode.DETERMINISTIC, completed.config().mode());

        // Verify persistence across simulated restart with fresh ApplicationSession
        ApplicationSession restarted = new ApplicationSession(new FairQueueDataStore(tempDataDir));
        try {
            assertEquals(1, restarted.getSavedResearchSweeps().size());
            ParameterSweepReport restored = restarted.getSavedResearchSweeps().getFirst();
            assertEquals(completed.sweepId(), restored.sweepId());
            assertEquals(5, restored.combinationResults().size());

            // Verify CSV and PDF exports from restarted session
            Path csvOut = tempDataDir.resolve("exports/sweep.csv");
            Path pdfOut = tempDataDir.resolve("exports/sweep.pdf");
            restarted.exportResearchCsv(restored, csvOut);
            restarted.exportResearchPdf(restored, pdfOut);
            assertTrue(Files.readString(csvOut, StandardCharsets.UTF_8).contains("ParetoEfficient,DominanceSummary"));
            String pdf = new String(Files.readAllBytes(pdfOut), StandardCharsets.ISO_8859_1);
            assertTrue(pdf.startsWith("%PDF-1.4") && pdf.contains("%%EOF"));
        } finally {
            restarted.shutdown();
        }
    }
}
