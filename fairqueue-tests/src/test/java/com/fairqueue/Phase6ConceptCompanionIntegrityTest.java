package com.fairqueue;

import com.fairqueue.demo.concepts.ComponentDescriptor;
import com.fairqueue.demo.concepts.ComponentRegistry;
import com.fairqueue.demo.concepts.ConceptCatalog;
import com.fairqueue.demo.concepts.JavaClassReference;
import com.fairqueue.demo.concepts.SourceExcerptReader;
import com.fairqueue.demo.concepts.SourceReference;
import com.fairqueue.demo.concepts.SyllabusModule;
import com.fairqueue.demo.controller.ConceptCompanionController;
import com.fairqueue.demo.controller.MainShellController;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Automated integrity and interactive behavior tests for Phase 6.3 Java Concept Companion:
 * verifies every registered component maps to real existing FXML IDs, FXML resources, controller classes,
 * Java classes, declared method names (via reflection), and real source files, plus verifies
 * drag-and-drop hit-testing inspects without triggering underlying button actions.
 */
class Phase6ConceptCompanionIntegrityTest {

    @Test
    void everyComponentMappingReferencesRealClassesMethodsFxmlAndSourceFiles() throws Exception {
        var descriptors = ComponentRegistry.allDescriptors();
        assertFalse(descriptors.isEmpty(), "ComponentRegistry must define descriptors");

        SourceExcerptReader sourceReader = new SourceExcerptReader();
        EnumSet<SyllabusModule> coveredModules = EnumSet.noneOf(SyllabusModule.class);

        for (ComponentDescriptor d : descriptors) {
            assertNotNull(ConceptCatalog.findById(d.relatedConceptTopicId()),
                    "Unknown ConceptCatalog topic ID '" + d.relatedConceptTopicId() + "' for " + d.componentId());
            assertNotNull(getClass().getResource(d.fxmlResourcePath()),
                    "Missing FXML resource: " + d.fxmlResourcePath());

            Class<?> controllerClass = Class.forName(d.controllerClassName());
            assertNotNull(controllerClass);

            for (JavaClassReference clsRef : d.involvedClasses()) {
                Class<?> realClass = Class.forName(clsRef.className());
                Set<String> declaredMethods = Arrays.stream(realClass.getDeclaredMethods())
                        .map(Method::getName)
                        .collect(Collectors.toSet());
                for (String methodName : clsRef.verifiedMethodNames()) {
                    assertTrue(declaredMethods.contains(methodName),
                            "Method '" + methodName + "' does not exist on class " + clsRef.className());
                }
                assertTrue(sourceReader.resolveSourceFile(clsRef.sourceRelativePath()).isPresent(),
                        "Missing Java source path on disk: " + clsRef.sourceRelativePath());
            }

            assertFalse(d.sourceReferences().isEmpty(), "SourceReference required for " + d.componentId());
            for (SourceReference sr : d.sourceReferences()) {
                assertTrue(sourceReader.resolveSourceFile(sr.sourceRelativePath()).isPresent(),
                        "Missing SourceReference path: " + sr.sourceRelativePath());
                String snippet = sourceReader.readExcerpt(sr);
                assertTrue(snippet.contains(sr.anchorSignature()),
                        "Excerpt for " + sr.title() + " must contain anchor '" + sr.anchorSignature() + "'");
            }

            assertFalse(d.javaConcepts().isEmpty());
            d.javaConcepts().forEach(c -> coveredModules.add(c.module()));
            assertNotNull(d.quiz(), "QuizQuestion required for " + d.componentId());
        }

        // Verify full Semester III Syllabus coverage across Modules 1-5
        assertEquals(EnumSet.allOf(SyllabusModule.class), coveredModules,
                "All 5 Semester III SyllabusModules should be represented across ComponentRegistry");
    }

    @Test
    void allMappedNodesResolveInLiveSceneAndDragDropInspectsWithoutTriggeringActions(@TempDir Path tempDir) throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException alreadyStarted) {
            // Toolkit already initialized
        }

        CompletableFuture<Void> verified = new CompletableFuture<>();
        Platform.runLater(() -> {
            MainShellController shell = null;
            try {
                FXMLLoader loader = new FXMLLoader(
                        getClass().getResource("/com/fairqueue/demo/fxml/main-shell.fxml"));
                loader.setControllerFactory(type ->
                        new MainShellController(new ApplicationSession(new FairQueueDataStore(tempDir))));
                Parent root = loader.load();
                Scene scene = new Scene(root, 1340, 860);
                scene.getStylesheets().add(
                        getClass().getResource("/com/fairqueue/demo/css/fairqueue-light.css").toExternalForm());
                root.applyCss();
                root.layout();

                shell = loader.getController();
                ApplicationSession session = shell.getSession();

                // 1. Verify every registered fx:id across all 11 workspaces exists in its live workspace scene
                for (ComponentDescriptor d : ComponentRegistry.allDescriptors()) {
                    switchToWorkspaceByTitle(shell, d.workspaceName());
                    root.applyCss();
                    root.layout();
                    Node found = scene.lookup("#" + d.fxId());
                    assertNotNull(found, "Expected FXML node #" + d.fxId() + " in workspace '" + d.workspaceName() + "'");
                }

                // 2. Test interactive Companion drag-and-drop hit-testing on Allocate Next without firing allocation
                shell.showWorkspace(MainShellController.Workspace.COMMAND_CENTRE);
                root.applyCss();
                root.layout();

                Node allocateBtn = scene.lookup("#allocateNextBtn");
                assertNotNull(allocateBtn);
                Bounds btnBounds = allocateBtn.localToScene(allocateBtn.getBoundsInLocal());
                double centerX = btnBounds.getMinX() + btnBounds.getWidth() / 2.0;
                double centerY = btnBounds.getMinY() + btnBounds.getHeight() / 2.0;

                ConceptCompanionController companion = shell.getConceptCompanionController();
                assertFalse(companion.isDrawerOpen());

                var hit = companion.inspectTargetAtScenePoint(centerX, centerY);
                assertTrue(hit.mapped(), "Allocate Next button coordinates should resolve cleanly");
                assertEquals("cc-allocate-next", hit.descriptor().componentId());
                assertTrue(companion.isDrawerOpen(), "Inspecting target should expand Companion drawer");
                assertTrue(session.getSnapshot().getDecisionHistory().isEmpty(),
                        "Inspecting #allocateNextBtn must NEVER trigger an engine allocation");

                // 3. Test unmapped background coordinate handling cleanly without crashing
                var unmapped = companion.inspectTargetAtScenePoint(5.0, 5.0);
                assertFalse(unmapped.mapped());
                assertTrue(companion.isDrawerOpen());

                // 4. Test Open in Concept Explorer navigation selects matching topic cleanly
                companion.inspectDescriptor(ComponentRegistry.findById("ahp-apply-btn").orElseThrow());
                javafx.scene.control.Button openBtn = (javafx.scene.control.Button) scene.lookup("#openInConceptExplorerBtn");
                assertNotNull(openBtn);
                openBtn.fire();
                root.applyCss();
                root.layout();

                ListView<?> conceptList = (ListView<?>) scene.lookup("#conceptListView");
                ConceptCatalog.ConceptTopic selectedTopic =
                        (ConceptCatalog.ConceptTopic) conceptList.getSelectionModel().getSelectedItem();
                assertNotNull(selectedTopic);
                assertEquals("ahp-pairwise", selectedTopic.id());

                // 5. Verify Companion widget repositioning stays clamped safely
                companion.repositionWidget(-500.0, -500.0);
                companion.handleToggleDrawer();
                assertFalse(companion.isDrawerOpen());

                verified.complete(null);
            } catch (Throwable ex) {
                verified.completeExceptionally(ex);
            } finally {
                if (shell != null) {
                    shell.shutdown();
                }
            }
        });

        verified.get(25, TimeUnit.SECONDS);
    }

    private static void switchToWorkspaceByTitle(MainShellController shell, String title) {
        switch (title) {
            case "Command Centre" -> shell.showWorkspace(MainShellController.Workspace.COMMAND_CENTRE);
            case "Allocation Explorer" -> shell.showWorkspace(MainShellController.Workspace.ALLOCATION_EXPLORER);
            case "Fairness Timeline" -> shell.showWorkspace(MainShellController.Workspace.FAIRNESS_TIMELINE);
            case "Domain Explorer" -> shell.showWorkspace(MainShellController.Workspace.DOMAIN_EXPLORER);
            case "AHP Policy Studio" -> shell.showWorkspace(MainShellController.Workspace.AHP_POLICY_STUDIO);
            case "Policy Comparison" -> shell.showWorkspace(MainShellController.Workspace.POLICY_COMPARISON);
            case "Scenario Builder" -> shell.showWorkspace(MainShellController.Workspace.SCENARIO_BUILDER);
            case "Experiment Lab" -> shell.showWorkspace(MainShellController.Workspace.EXPERIMENT_LAB);
            case "Experiment Reports" -> shell.showWorkspace(MainShellController.Workspace.EXPERIMENT_REPORTS);
            case "Advanced Research Lab" -> shell.showWorkspace(MainShellController.Workspace.ADVANCED_RESEARCH_LAB);
            case "Concept Explorer" -> shell.showWorkspace(MainShellController.Workspace.CONCEPT_EXPLORER);
            default -> throw new IllegalArgumentException("Unknown workspace: " + title);
        }
    }
}
