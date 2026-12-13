package com.fairqueue;

import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.ahp.PairwiseComparisonMatrix;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.demo.controller.MainShellController;
import com.fairqueue.demo.domain.BankingDomainAdapter;
import com.fairqueue.demo.domain.HospitalDomainAdapter;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.demo.state.PolicyCatalog;
import com.fairqueue.simulation.ExperimentMode;
import com.fairqueue.simulation.persistence.AppSettingsRecord;
import com.fairqueue.simulation.persistence.DomainConfigRecord;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import com.fairqueue.simulation.persistence.WeightProfileOrigin;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URL;
import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies Phase 5.2 startup state restoration, invalid-profile recovery fallback,
 * Domain Explorer reset-to-defaults confirmation behavior, and stochastic Experiment Lab UI.
 */
class Phase52PersistenceResetAndUiTest {

    @Test
    void startupRestoresActiveDomainWeightProfileOverridesAndFallsBackSafely(@TempDir Path tempDir) throws Exception {
        FairQueueDataStore store = new FairQueueDataStore(tempDir);

        // Session 1: save custom AHP profile, domain override for Banking, and switch to Banking with sample data.
        ApplicationSession s1 = new ApplicationSession(store);
        try {
            PairwiseComparisonMatrix m = PairwiseComparisonMatrix.forThreeCriteria(1.0 / 3.0, 1.0 / 5.0, 1.0 / 2.0);
            WeightProfile custom = new AhpWeightCalculator().buildThreeCriterionProfile(
                    "ahp-restore-test", "1.0", "AHP Restore Target",
                    m, AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR, Instant.now(), false);
            s1.saveStoredWeightProfile(new StoredWeightProfile(custom, WeightProfileOrigin.AHP_GENERATED));

            var banking = s1.listDomainProfiles().stream()
                    .filter(d -> d.getDomainId().equals(BankingDomainAdapter.DOMAIN_ID))
                    .findFirst().orElseThrow();
            s1.saveDomainConfiguration(new DomainConfigRecord(
                    banking.getDomainId(),
                    240L,
                    12,
                    2,
                    PolicyCatalog.SchedulingPolicyOption.AGING_DEBT.createPolicy().getName(),
                    PolicyCatalog.ResourcePolicyOption.LEAST_UTILIZED.createPolicy().getName(),
                    custom.getProfileId()));
            // Load Banking sample requests in session 1 to confirm restart NEVER reloads old requests.
            s1.switchDomain(banking, true);
            assertTrue(s1.getSnapshot().getTotalRequestCount() > 0);
        } finally {
            s1.shutdown();
        }

        // Session 2: restart -> must restore Banking, 240s/Dmax=12/ahp-restore-test, with 0 stale requests/resources.
        ApplicationSession s2 = new ApplicationSession(new FairQueueDataStore(tempDir));
        try {
            assertEquals(BankingDomainAdapter.DOMAIN_ID,
                    s2.getActiveDomainProfile().orElseThrow().getDomainId());
            assertEquals("ahp-restore-test", s2.getProfile().getWeightProfile().getProfileId());
            assertEquals(240L, s2.getProfile().getAgingPolicyConfig().getAgingSaturationTime().toSeconds());
            assertEquals(12, s2.getProfile().getFairnessPolicyConfig().getMaxDebt());
            assertEquals("Aging + Fairness Debt", s2.getActivePolicyName());
            assertEquals(0, s2.getSnapshot().getTotalRequestCount());
            assertEquals(0, s2.getSnapshot().getTotalResourceCount());
            assertTrue(s2.getRecoveryWarnings().isEmpty());
        } finally {
            s2.shutdown();
        }

        // Now corrupt settings / delete saved weight file -> must fall back safely with explicit recovery warnings.
        store.profiles().deleteWeightProfile("ahp-restore-test");
        store.settings().save(new AppSettingsRecord("nonexistent-domain", "deleted-weight-id", 600L, 10));

        ApplicationSession s3 = new ApplicationSession(new FairQueueDataStore(tempDir));
        try {
            assertTrue(s3.getActiveDomainProfile().isPresent());
            assertEquals(HospitalDomainAdapter.DOMAIN_ID, s3.getActiveDomainProfile().orElseThrow().getDomainId());
            assertFalse(s3.getRecoveryWarnings().isEmpty(), "Recovery warnings must be recorded on missing fallback");
            assertEquals(0, s3.getSnapshot().getTotalRequestCount());
        } finally {
            s3.shutdown();
        }
    }

    @Test
    void domainResetConfirmationAndStochasticExperimentLabUiWorkEndToEnd(@TempDir Path tempDataDir) throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException alreadyStarted) {
            // Toolkit already started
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

                // 1. Domain Explorer: save override for Healthcare, verify Cancel preserves override, Confirm removes ONLY that override
                shell.showWorkspace(MainShellController.Workspace.DOMAIN_EXPLORER);
                root.applyCss();
                root.layout();

                var deController = shell.getDomainExplorerController();
                ((TextField) scene.lookup("#agingSaturationField")).setText("222");
                ((TextField) scene.lookup("#maxDebtField")).setText("11");
                ((Button) scene.lookup("#saveDomainConfigBtn")).fire();
                assertTrue(session.getDomainConfigOverride("healthcare").isPresent());
                assertFalse(((Button) scene.lookup("#resetDomainConfigBtn")).isDisabled());

                // Cancel reset -> override stays
                deController.setResetConfirmationHandlerForTest(p -> false);
                ((Button) scene.lookup("#resetDomainConfigBtn")).fire();
                assertTrue(session.getDomainConfigOverride("healthcare").isPresent());

                // Confirm reset -> override deleted, active engine restored to Healthcare built-in defaults (480s, Dmax=6)
                AtomicBoolean confirmed = new AtomicBoolean(false);
                deController.setResetConfirmationHandlerForTest(p -> {
                    confirmed.set(true);
                    return true;
                });
                ((Button) scene.lookup("#resetDomainConfigBtn")).fire();
                assertTrue(confirmed.get());
                assertTrue(session.getDomainConfigOverride("healthcare").isEmpty());
                assertEquals("480", ((TextField) scene.lookup("#agingSaturationField")).getText());
                assertEquals("6", ((TextField) scene.lookup("#maxDebtField")).getText());
                assertTrue(((Button) scene.lookup("#resetDomainConfigBtn")).isDisabled());

                // 2. Experiment Lab: Seeded Stochastic mode with 3 repetitions & threshold inputs
                shell.showWorkspace(MainShellController.Workspace.EXPERIMENT_LAB);
                root.applyCss();
                root.layout();

                @SuppressWarnings("unchecked")
                ComboBox<ExperimentMode> modeCombo = (ComboBox<ExperimentMode>) scene.lookup("#modeCombo");
                modeCombo.setValue(ExperimentMode.SEEDED_STOCHASTIC);
                modeCombo.fireEvent(new javafx.event.ActionEvent());
                ((TextField) scene.lookup("#repetitionsField")).setText("3");
                ((TextField) scene.lookup("#seedField")).setText("777");
                ((TextField) scene.lookup("#urgentThresholdField")).setText("0.75");
                ((TextField) scene.lookup("#starvationThresholdField")).setText("120");

                ((Button) scene.lookup("#runExperimentBtn")).fire();

                waitUntil(
                        () -> !((Button) scene.lookup("#saveExperimentBtn")).isDisabled(),
                        () -> {
                            try {
                                TableView<?> opTable = (TableView<?>) scene.lookup("#opMetricsTable");
                                assertEquals(4, opTable.getItems().size());
                                TableView<?> repTable = (TableView<?>) scene.lookup("#repetitionTable");
                                assertEquals(3, repTable.getItems().size());

                                ((Button) scene.lookup("#saveExperimentBtn")).fire();
                                shell.showWorkspace(MainShellController.Workspace.EXPERIMENT_REPORTS);
                                root.applyCss();
                                root.layout();
                                ListView<?> repsList = (ListView<?>) scene.lookup("#reportsListView");
                                assertEquals(1, repsList.getItems().size());
                                TableView<?> reportReps = (TableView<?>) scene.lookup("#reportRepetitionsTable");
                                assertEquals(3, reportReps.getItems().size());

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
            } catch (Throwable ex) {
                if (shellRef.get() != null) {
                    shellRef.get().shutdown();
                }
                done.completeExceptionally(ex);
            }
        });

        done.get(30, TimeUnit.SECONDS);
    }

    private static void waitUntil(
            java.util.function.BooleanSupplier condition,
            Runnable onReady,
            java.util.function.Consumer<Throwable> onTimeout) {
        waitAttempt(condition, onReady, onTimeout, 40);
    }

    private static void waitAttempt(
            java.util.function.BooleanSupplier condition,
            Runnable onReady,
            java.util.function.Consumer<Throwable> onTimeout,
            int remaining) {
        if (condition.getAsBoolean()) {
            onReady.run();
            return;
        }
        if (remaining <= 0) {
            onTimeout.accept(new AssertionError("Timed out waiting for stochastic experiment completion"));
            return;
        }
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(100);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            Platform.runLater(() -> waitAttempt(condition, onReady, onTimeout, remaining - 1));
        });
        t.setDaemon(true);
        t.start();
    }
}
