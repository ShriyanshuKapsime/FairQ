package com.fairqueue.demo.controller;

import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.simulation.ExperimentReport;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

import java.io.IOException;
import java.util.Objects;

/**
 * Top-level application shell managing persistent sidebar navigation, global operational header,
 * and shared {@link ApplicationSession} across all Phase 3 and Phase 4 workspaces.
 */
public final class MainShellController implements ApplicationSession.SessionObserver {

    public enum Workspace {
        COMMAND_CENTRE,
        ALLOCATION_EXPLORER,
        FAIRNESS_TIMELINE,
        DOMAIN_EXPLORER,
        AHP_POLICY_STUDIO,
        POLICY_COMPARISON,
        SCENARIO_BUILDER,
        EXPERIMENT_LAB,
        EXPERIMENT_REPORTS,
        ADVANCED_RESEARCH_LAB,
        CONCEPT_EXPLORER
    }

    private final ApplicationSession session;

    @FXML private Button navCommandCentreBtn;
    @FXML private Button navAllocationExplorerBtn;
    @FXML private Button navFairnessTimelineBtn;
    @FXML private Button navDomainExplorerBtn;
    @FXML private Button navAhpPolicyStudioBtn;
    @FXML private Button navPolicyComparisonBtn;
    @FXML private Button navScenarioBuilderBtn;
    @FXML private Button navExperimentLabBtn;
    @FXML private Button navExperimentReportsBtn;
    @FXML private Button navAdvancedResearchLabBtn;
    @FXML private Button navConceptExplorerBtn;

    @FXML private StackPane shellRootStack;
    @FXML private Label activePolicyLabel;
    @FXML private Label activeResourcePolicyLabel;
    @FXML private Label activeProfileLabel;
    @FXML private Label statusBannerLabel;
    @FXML private StackPane workspaceHost;

    private Node commandCentreView;
    private Node allocationExplorerView;
    private Node fairnessTimelineView;
    private Node domainExplorerView;
    private Node ahpPolicyStudioView;
    private Node policyComparisonView;
    private Node scenarioBuilderView;
    private Node experimentLabView;
    private Node experimentReportsView;
    private Node advancedResearchLabView;
    private Node conceptExplorerView;
    private Node conceptCompanionOverlayView;

    private CommandCentreController commandCentreController;
    private AllocationExplorerController allocationExplorerController;
    private FairnessTimelineController fairnessTimelineController;
    private DomainExplorerController domainExplorerController;
    private AhpPolicyStudioController ahpPolicyStudioController;
    private PolicyComparisonController policyComparisonController;
    private ScenarioBuilderController scenarioBuilderController;
    private ExperimentLabController experimentLabController;
    private ExperimentReportsController experimentReportsController;
    private AdvancedResearchLabController advancedResearchLabController;
    private ConceptExplorerController conceptExplorerController;
    private ConceptCompanionController conceptCompanionController;

    public MainShellController() {
        this(new ApplicationSession());
    }

    public MainShellController(ApplicationSession session) {
        this.session = Objects.requireNonNull(session, "session must not be null");
    }

    @FXML
    public void initialize() throws IOException {
        session.addObserver(this);

        loadWorkspaces();
        showWorkspace(Workspace.COMMAND_CENTRE);

        QueueSnapshot snapshot = session.getSnapshot();
        onSnapshotUpdated(snapshot, session.calculateMetrics(snapshot));
    }

    private void loadWorkspaces() throws IOException {
        FXMLLoader ccLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/command-centre.fxml")));
        commandCentreView = ccLoader.load();
        commandCentreController = ccLoader.getController();
        commandCentreController.bind(session, this::handleStatusMessage, this::openTimelineForRequest);

        FXMLLoader aeLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/allocation-explorer.fxml")));
        allocationExplorerView = aeLoader.load();
        allocationExplorerController = aeLoader.getController();
        allocationExplorerController.bind(session);

        FXMLLoader ftLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/fairness-timeline.fxml")));
        fairnessTimelineView = ftLoader.load();
        fairnessTimelineController = ftLoader.getController();
        fairnessTimelineController.bind(session);

        FXMLLoader deLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/domain-explorer.fxml")));
        domainExplorerView = deLoader.load();
        domainExplorerController = deLoader.getController();
        domainExplorerController.bind(session, this::handleStatusMessage, () -> showWorkspace(Workspace.COMMAND_CENTRE));

        FXMLLoader ahpLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/ahp-policy-studio.fxml")));
        ahpPolicyStudioView = ahpLoader.load();
        ahpPolicyStudioController = ahpLoader.getController();
        ahpPolicyStudioController.bind(session, this::handleStatusMessage);

        FXMLLoader pcLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/policy-comparison.fxml")));
        policyComparisonView = pcLoader.load();
        policyComparisonController = pcLoader.getController();
        policyComparisonController.bind(session, this::handleStatusMessage);

        FXMLLoader sbLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/scenario-builder.fxml")));
        scenarioBuilderView = sbLoader.load();
        scenarioBuilderController = sbLoader.getController();
        scenarioBuilderController.bind(session, this::handleStatusMessage);

        FXMLLoader elLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/experiment-lab.fxml")));
        experimentLabView = elLoader.load();
        experimentLabController = elLoader.getController();
        experimentLabController.bind(session, this::handleStatusMessage);

        FXMLLoader erLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/experiment-reports.fxml")));
        experimentReportsView = erLoader.load();
        experimentReportsController = erLoader.getController();
        experimentReportsController.bind(session, this::handleStatusMessage);

        FXMLLoader arLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/advanced-research-lab.fxml")));
        advancedResearchLabView = arLoader.load();
        advancedResearchLabController = arLoader.getController();
        advancedResearchLabController.bind(session, this::handleStatusMessage, this::openCombinationReportInViewer);

        FXMLLoader ceLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/concept-explorer.fxml")));
        conceptExplorerView = ceLoader.load();
        conceptExplorerController = ceLoader.getController();
        conceptExplorerController.bind(session, this::navigateByTitle);

        workspaceHost.getChildren().setAll(
                commandCentreView,
                allocationExplorerView,
                fairnessTimelineView,
                domainExplorerView,
                ahpPolicyStudioView,
                policyComparisonView,
                scenarioBuilderView,
                experimentLabView,
                experimentReportsView,
                advancedResearchLabView,
                conceptExplorerView);

        FXMLLoader compLoader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/com/fairqueue/demo/fxml/concept-companion.fxml")));
        conceptCompanionOverlayView = compLoader.load();
        conceptCompanionController = compLoader.getController();
        conceptCompanionController.bind(workspaceHost, this::openConceptTopicFromCompanion);
        if (shellRootStack != null && !shellRootStack.getChildren().contains(conceptCompanionOverlayView)) {
            shellRootStack.getChildren().add(conceptCompanionOverlayView);
        }
    }

    @FXML
    private void handleShowCommandCentre() {
        showWorkspace(Workspace.COMMAND_CENTRE);
    }

    @FXML
    private void handleShowAllocationExplorer() {
        showWorkspace(Workspace.ALLOCATION_EXPLORER);
    }

    @FXML
    private void handleShowFairnessTimeline() {
        showWorkspace(Workspace.FAIRNESS_TIMELINE);
    }

    @FXML
    private void handleShowDomainExplorer() {
        showWorkspace(Workspace.DOMAIN_EXPLORER);
    }

    @FXML
    private void handleShowAhpPolicyStudio() {
        showWorkspace(Workspace.AHP_POLICY_STUDIO);
    }

    @FXML
    private void handleShowPolicyComparison() {
        showWorkspace(Workspace.POLICY_COMPARISON);
    }

    @FXML
    private void handleShowScenarioBuilder() {
        showWorkspace(Workspace.SCENARIO_BUILDER);
    }

    @FXML
    private void handleShowExperimentLab() {
        showWorkspace(Workspace.EXPERIMENT_LAB);
    }

    @FXML
    private void handleShowExperimentReports() {
        showWorkspace(Workspace.EXPERIMENT_REPORTS);
    }

    @FXML
    private void handleShowAdvancedResearchLab() {
        showWorkspace(Workspace.ADVANCED_RESEARCH_LAB);
    }

    @FXML
    private void handleShowConceptExplorer() {
        showWorkspace(Workspace.CONCEPT_EXPLORER);
    }

    public void showWorkspace(Workspace workspace) {
        setVisible(commandCentreView, workspace == Workspace.COMMAND_CENTRE);
        setVisible(allocationExplorerView, workspace == Workspace.ALLOCATION_EXPLORER);
        setVisible(fairnessTimelineView, workspace == Workspace.FAIRNESS_TIMELINE);
        setVisible(domainExplorerView, workspace == Workspace.DOMAIN_EXPLORER);
        setVisible(ahpPolicyStudioView, workspace == Workspace.AHP_POLICY_STUDIO);
        setVisible(policyComparisonView, workspace == Workspace.POLICY_COMPARISON);
        setVisible(scenarioBuilderView, workspace == Workspace.SCENARIO_BUILDER);
        setVisible(experimentLabView, workspace == Workspace.EXPERIMENT_LAB);
        setVisible(experimentReportsView, workspace == Workspace.EXPERIMENT_REPORTS);
        setVisible(advancedResearchLabView, workspace == Workspace.ADVANCED_RESEARCH_LAB);
        setVisible(conceptExplorerView, workspace == Workspace.CONCEPT_EXPLORER);

        setNavActive(navCommandCentreBtn, workspace == Workspace.COMMAND_CENTRE);
        setNavActive(navAllocationExplorerBtn, workspace == Workspace.ALLOCATION_EXPLORER);
        setNavActive(navFairnessTimelineBtn, workspace == Workspace.FAIRNESS_TIMELINE);
        setNavActive(navDomainExplorerBtn, workspace == Workspace.DOMAIN_EXPLORER);
        setNavActive(navAhpPolicyStudioBtn, workspace == Workspace.AHP_POLICY_STUDIO);
        setNavActive(navPolicyComparisonBtn, workspace == Workspace.POLICY_COMPARISON);
        setNavActive(navScenarioBuilderBtn, workspace == Workspace.SCENARIO_BUILDER);
        setNavActive(navExperimentLabBtn, workspace == Workspace.EXPERIMENT_LAB);
        setNavActive(navExperimentReportsBtn, workspace == Workspace.EXPERIMENT_REPORTS);
        setNavActive(navAdvancedResearchLabBtn, workspace == Workspace.ADVANCED_RESEARCH_LAB);
        setNavActive(navConceptExplorerBtn, workspace == Workspace.CONCEPT_EXPLORER);

        if (conceptCompanionController != null) {
            conceptCompanionController.setActiveWorkspace(titleForWorkspace(workspace));
        }
    }

    public DomainExplorerController getDomainExplorerController() {
        return domainExplorerController;
    }

    public ScenarioBuilderController getScenarioBuilderController() {
        return scenarioBuilderController;
    }

    public ExperimentLabController getExperimentLabController() {
        return experimentLabController;
    }

    public ExperimentReportsController getExperimentReportsController() {
        return experimentReportsController;
    }

    public AdvancedResearchLabController getAdvancedResearchLabController() {
        return advancedResearchLabController;
    }

    public ConceptExplorerController getConceptExplorerController() {
        return conceptExplorerController;
    }

    public ConceptCompanionController getConceptCompanionController() {
        return conceptCompanionController;
    }

    private void navigateByTitle(String title) {
        if (title == null) {
            return;
        }
        switch (title) {
            case "Command Centre" -> showWorkspace(Workspace.COMMAND_CENTRE);
            case "Allocation Explorer" -> showWorkspace(Workspace.ALLOCATION_EXPLORER);
            case "Fairness Timeline" -> showWorkspace(Workspace.FAIRNESS_TIMELINE);
            case "Domain Explorer" -> showWorkspace(Workspace.DOMAIN_EXPLORER);
            case "AHP Policy Studio" -> showWorkspace(Workspace.AHP_POLICY_STUDIO);
            case "Policy Comparison" -> showWorkspace(Workspace.POLICY_COMPARISON);
            case "Scenario Builder" -> showWorkspace(Workspace.SCENARIO_BUILDER);
            case "Experiment Lab" -> showWorkspace(Workspace.EXPERIMENT_LAB);
            case "Experiment Reports" -> showWorkspace(Workspace.EXPERIMENT_REPORTS);
            case "Advanced Research Lab" -> showWorkspace(Workspace.ADVANCED_RESEARCH_LAB);
            case "Concept Explorer" -> showWorkspace(Workspace.CONCEPT_EXPLORER);
            default -> { }
        }
    }

    private static String titleForWorkspace(Workspace workspace) {
        return switch (workspace) {
            case COMMAND_CENTRE -> "Command Centre";
            case ALLOCATION_EXPLORER -> "Allocation Explorer";
            case FAIRNESS_TIMELINE -> "Fairness Timeline";
            case DOMAIN_EXPLORER -> "Domain Explorer";
            case AHP_POLICY_STUDIO -> "AHP Policy Studio";
            case POLICY_COMPARISON -> "Policy Comparison";
            case SCENARIO_BUILDER -> "Scenario Builder";
            case EXPERIMENT_LAB -> "Experiment Lab";
            case EXPERIMENT_REPORTS -> "Experiment Reports";
            case ADVANCED_RESEARCH_LAB -> "Advanced Research Lab";
            case CONCEPT_EXPLORER -> "Concept Explorer";
        };
    }

    private void openCombinationReportInViewer(ExperimentReport report) {
        if (report == null) {
            return;
        }
        showWorkspace(Workspace.EXPERIMENT_REPORTS);
        experimentReportsController.selectOrShowTransientReport(report);
        handleStatusMessage("OK|Opened combination report '" + report.experimentName() + "' in Experiment Reports.");
    }

    private void openConceptTopicFromCompanion(String topicId) {
        showWorkspace(Workspace.CONCEPT_EXPLORER);
        conceptExplorerController.selectConceptById(topicId);
    }

    public ApplicationSession getSession() {
        return session;
    }

    public AhpPolicyStudioController getAhpPolicyStudioController() {
        return ahpPolicyStudioController;
    }

    public PolicyComparisonController getPolicyComparisonController() {
        return policyComparisonController;
    }

    public void shutdown() {
        session.shutdown();
    }

    @Override
    public void onSnapshotUpdated(QueueSnapshot snapshot, OperationalMetrics metrics) {
        activePolicyLabel.setText("Policy: " + snapshot.getSchedulingPolicyName());
        activeResourcePolicyLabel.setText("Resource Strategy: " + snapshot.getResourceSelectionPolicyName());
        var profile = session.getProfile();
        var weights = profile.getWeightProfile();
        String suffix = profile.isIllustrativeDefault() ? " [Illustrative]" : "";
        activeProfileLabel.setText(String.format("Domain: %s%s (wU=%.2f, wA=%.2f, wF=%.2f)",
                profile.getDomainName(),
                suffix,
                weights.getUrgencyWeight(),
                weights.getAgingWeight(),
                weights.getFairnessDebtWeight()));
    }

    @Override
    public void onDomainChanged(DomainProfile activeDomain) {
        QueueSnapshot snapshot = session.getSnapshot();
        onSnapshotUpdated(snapshot, session.calculateMetrics(snapshot));
    }

    private void openTimelineForRequest(String requestId) {
        fairnessTimelineController.selectRequestById(requestId);
        showWorkspace(Workspace.FAIRNESS_TIMELINE);
    }

    private void handleStatusMessage(String payload) {
        boolean error = payload.startsWith("ERROR|");
        String message = payload.substring(payload.indexOf('|') + 1);
        statusBannerLabel.setText(message);
        statusBannerLabel.getStyleClass().removeAll("status-ok", "status-error");
        statusBannerLabel.getStyleClass().add(error ? "status-error" : "status-ok");
    }

    private static void setVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static void setNavActive(Button button, boolean active) {
        button.getStyleClass().remove("nav-item-active");
        if (active) {
            button.getStyleClass().add("nav-item-active");
        }
    }
}
