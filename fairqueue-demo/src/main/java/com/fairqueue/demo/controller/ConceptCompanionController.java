package com.fairqueue.demo.controller;

import com.fairqueue.demo.concepts.ComponentDescriptor;
import com.fairqueue.demo.concepts.ComponentRegistry;
import com.fairqueue.demo.concepts.JavaClassReference;
import com.fairqueue.demo.concepts.JavaConcept;
import com.fairqueue.demo.concepts.QuizQuestion;
import com.fairqueue.demo.concepts.SourceExcerptReader;
import com.fairqueue.demo.concepts.SourceReference;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Global floating, draggable, collapsible Java Concept Companion inspecting real UI controls across
 * all workspaces via non-invasive scene coordinate hit-testing and source-backed descriptors.
 */
public final class ConceptCompanionController {

    public record InspectionResolution(
            boolean mapped,
            ComponentDescriptor descriptor,
            Node matchedNode,
            String detailMessage) {
    }

    private final SourceExcerptReader sourceReader = new SourceExcerptReader();

    private String currentWorkspaceName = "Command Centre";
    private Node workspaceContentRoot;
    private Consumer<String> conceptTopicNavigator;
    private ComponentDescriptor activeDescriptor;
    private Node currentlyHighlightedNode;

    private double dragAnchorSceneX;
    private double dragAnchorSceneY;
    private double containerStartX;
    private double containerStartY;

    @FXML private Pane companionOverlayRoot;
    @FXML private VBox companionContainer;
    @FXML private VBox companionDrawer;
    @FXML private HBox drawerHeader;
    @FXML private HBox companionPill;
    @FXML private Label pillDragGrip;
    @FXML private Label inspectTargetHandle;
    @FXML private Button toggleDrawerBtn;
    @FXML private Button collapseDrawerBtn;

    @FXML private Label inspectedTitleLabel;
    @FXML private Label activeWorkspacePill;
    @FXML private ComboBox<ComponentDescriptor> workspaceComponentCombo;
    @FXML private Label unmappedNoticeLabel;
    @FXML private TabPane companionTabs;

    @FXML private Label whatItDoesLabel;
    @FXML private ListView<String> executionFlowListView;
    @FXML private ListView<String> classRefListView;
    @FXML private ListView<String> oopConceptsListView;
    @FXML private ComboBox<SourceReference> sourceRefCombo;
    @FXML private TextArea sourceExcerptArea;

    @FXML private Label quizQuestionLabel;
    @FXML private ComboBox<String> quizOptionsCombo;
    @FXML private Button checkQuizBtn;
    @FXML private Label quizFeedbackLabel;
    @FXML private Button openInConceptExplorerBtn;

    @FXML
    public void initialize() {
        configureCombos();
        installWidgetRepositionDrag(pillDragGrip);
        installWidgetRepositionDrag(drawerHeader);
        installInspectTargetDrag(inspectTargetHandle);

        companionOverlayRoot.widthProperty().addListener((obs, o, n) -> snapInitialOrClamp());
        companionOverlayRoot.heightProperty().addListener((obs, o, n) -> snapInitialOrClamp());
    }

    public void bind(Node workspaceContentRoot, Consumer<String> conceptTopicNavigator) {
        this.workspaceContentRoot = workspaceContentRoot;
        this.conceptTopicNavigator = conceptTopicNavigator;
        setActiveWorkspace("Command Centre");
    }

    public void setActiveWorkspace(String workspaceName) {
        this.currentWorkspaceName = workspaceName == null ? "Command Centre" : workspaceName;
        activeWorkspacePill.setText(this.currentWorkspaceName);

        List<ComponentDescriptor> list = ComponentRegistry.findByWorkspace(this.currentWorkspaceName);
        if (list.isEmpty()) {
            list = ComponentRegistry.allDescriptors();
        }
        workspaceComponentCombo.setItems(FXCollections.observableArrayList(list));
        if (!list.isEmpty()) {
            ComponentDescriptor first = list.getFirst();
            workspaceComponentCombo.setValue(first);
            renderDescriptor(first, null);
        }
    }

    @FXML
    public void handleToggleDrawer() {
        boolean nextVisible = !companionDrawer.isVisible();
        companionDrawer.setVisible(nextVisible);
        companionDrawer.setManaged(nextVisible);
        toggleDrawerBtn.setText(nextVisible ? "Hide" : "Open");
        clampContainerToOverlay();
    }

    @FXML
    private void handleComponentComboSelected() {
        ComponentDescriptor sel = workspaceComponentCombo.getValue();
        if (sel != null) {
            renderDescriptor(sel, null);
        }
    }

    @FXML
    private void handleSourceRefChanged() {
        SourceReference ref = sourceRefCombo.getValue();
        sourceExcerptArea.setText(sourceReader.readExcerpt(ref));
    }

    @FXML
    private void handleCheckQuiz() {
        if (activeDescriptor == null || activeDescriptor.quiz() == null) {
            return;
        }
        QuizQuestion q = activeDescriptor.quiz();
        int idx = quizOptionsCombo.getSelectionModel().getSelectedIndex();
        if (idx == q.correctIndex()) {
            quizFeedbackLabel.setText("Correct! " + q.explanation());
        } else {
            quizFeedbackLabel.setText("Try again. Correct option: '" + q.options().get(q.correctIndex())
                    + "' — " + q.explanation());
        }
    }

    @FXML
    private void handleOpenInConceptExplorer() {
        if (activeDescriptor != null && conceptTopicNavigator != null) {
            conceptTopicNavigator.accept(activeDescriptor.relatedConceptTopicId());
        }
    }

    /**
     * Resolves any mapped UI component at the given scene coordinates WITHOUT firing click events on
     * underlying controls, updates the drawer cleanly, and returns the structured resolution.
     */
    public InspectionResolution inspectTargetAtScenePoint(double sceneX, double sceneY) {
        clearDropHighlight();
        InspectionResolution resolution = resolveTargetAtScenePoint(sceneX, sceneY);
        ensureDrawerVisible();

        if (resolution.mapped()) {
            renderDescriptor(resolution.descriptor(), null);
            return resolution;
        }
        renderDescriptor(activeDescriptor, resolution.detailMessage());
        return resolution;
    }

    public void inspectDescriptor(ComponentDescriptor descriptor) {
        if (descriptor == null) {
            return;
        }
        ensureDrawerVisible();
        renderDescriptor(descriptor, null);
    }

    public void repositionWidget(double x, double y) {
        companionContainer.setLayoutX(x);
        companionContainer.setLayoutY(y);
        clampContainerToOverlay();
    }

    public boolean isDrawerOpen() {
        return companionDrawer.isVisible();
    }

    public ComponentDescriptor getActiveDescriptor() {
        return activeDescriptor;
    }

    public Label getInspectedTitleLabel() {
        return inspectedTitleLabel;
    }

    public InspectionResolution resolveTargetAtScenePoint(double sceneX, double sceneY) {
        if (workspaceContentRoot == null) {
            return new InspectionResolution(false, null, null, "Workspace host unavailable.");
        }
        List<ComponentDescriptor> candidates = ComponentRegistry.findByWorkspace(currentWorkspaceName);
        for (ComponentDescriptor d : candidates) {
            Node target = workspaceContentRoot.lookup("#" + d.fxId());
            if (target != null && isNodeHit(target, sceneX, sceneY)) {
                return new InspectionResolution(true, d, target, "Mapped component: " + d.displayTitle());
            }
        }
        Node leaf = findDeepestVisibleNode(workspaceContentRoot, sceneX, sceneY);
        String nodeDesc = leaf == null
                ? "Window background"
                : leaf.getClass().getSimpleName()
                + (leaf.getId() != null && !leaf.getId().isBlank() ? " (#" + leaf.getId() + ")" : "");
        return new InspectionResolution(
                false, null, leaf,
                "Dropped on unmapped layout/support node [" + nodeDesc + "] in '" + currentWorkspaceName
                        + "'. Choose an annotated control from the dropdown above or drop onto a highlighted button, table, or chart.");
    }

    private void renderDescriptor(ComponentDescriptor d, String unmappedNotice) {
        if (unmappedNotice != null && !unmappedNotice.isBlank()) {
            unmappedNoticeLabel.setText(unmappedNotice);
            unmappedNoticeLabel.setVisible(true);
            unmappedNoticeLabel.setManaged(true);
        } else {
            unmappedNoticeLabel.setVisible(false);
            unmappedNoticeLabel.setManaged(false);
        }

        this.activeDescriptor = d;
        if (d == null) {
            inspectedTitleLabel.setText("Unmapped Control in " + currentWorkspaceName);
            whatItDoesLabel.setText("No interactive architectural mapping selected.");
            executionFlowListView.setItems(FXCollections.observableArrayList());
            classRefListView.setItems(FXCollections.observableArrayList());
            oopConceptsListView.setItems(FXCollections.observableArrayList());
            sourceExcerptArea.clear();
            openInConceptExplorerBtn.setDisable(true);
            return;
        }

        if (unmappedNotice == null) {
            inspectedTitleLabel.setText(d.displayTitle());
        } else {
            inspectedTitleLabel.setText("Unmapped Target · Showing " + d.displayTitle());
        }
        workspaceComponentCombo.setValue(d);
        whatItDoesLabel.setText(d.whatItDoes());
        executionFlowListView.setItems(FXCollections.observableArrayList(d.executionFlowSteps()));

        List<String> classLines = d.involvedClasses().stream()
                .map(c -> simpleName(c.className()) + " [" + String.join(", ", c.verifiedMethodNames()) + "] — " + c.roleSummary())
                .toList();
        classRefListView.setItems(FXCollections.observableArrayList(classLines));

        List<String> conceptLines = new java.util.ArrayList<>();
        for (JavaConcept jc : d.javaConcepts()) {
            conceptLines.add("[" + jc.module().getTitle() + "] " + jc.conceptTitle()
                    + "\nUsed in FairQueue: " + jc.usedWhereInFairQueue() + " — " + jc.explanation());
            if (jc.hasSupplementaryExample()) {
                conceptLines.add("   -> " + jc.illustrativeExampleNote());
            }
        }
        oopConceptsListView.setItems(FXCollections.observableArrayList(conceptLines));

        sourceRefCombo.setItems(FXCollections.observableArrayList(d.sourceReferences()));
        if (!d.sourceReferences().isEmpty()) {
            SourceReference firstRef = d.sourceReferences().getFirst();
            sourceRefCombo.setValue(firstRef);
            sourceExcerptArea.setText(sourceReader.readExcerpt(firstRef));
        } else {
            sourceExcerptArea.setText("No source snippet attached.");
        }

        QuizQuestion q = d.quiz();
        if (q != null) {
            quizQuestionLabel.setText(q.question());
            quizOptionsCombo.setItems(FXCollections.observableArrayList(q.options()));
            quizOptionsCombo.getSelectionModel().selectFirst();
            checkQuizBtn.setDisable(false);
            quizFeedbackLabel.setText("Select an option and click Check Answer.");
        } else {
            quizQuestionLabel.setText("No quiz question defined for this component.");
            quizOptionsCombo.setItems(FXCollections.observableArrayList());
            checkQuizBtn.setDisable(true);
            quizFeedbackLabel.setText("—");
        }
        openInConceptExplorerBtn.setDisable(d.relatedConceptTopicId() == null);
    }

    private void installWidgetRepositionDrag(Node handle) {
        handle.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            dragAnchorSceneX = e.getSceneX();
            dragAnchorSceneY = e.getSceneY();
            containerStartX = companionContainer.getLayoutX();
            containerStartY = companionContainer.getLayoutY();
            e.consume();
        });
        handle.addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
            double dx = e.getSceneX() - dragAnchorSceneX;
            double dy = e.getSceneY() - dragAnchorSceneY;
            repositionWidget(containerStartX + dx, containerStartY + dy);
            e.consume();
        });
    }

    private void installInspectTargetDrag(Node handle) {
        handle.addEventHandler(MouseEvent.MOUSE_PRESSED, MouseEvent::consume);
        handle.addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
            clearDropHighlight();
            InspectionResolution hover = resolveTargetAtScenePoint(e.getSceneX(), e.getSceneY());
            if (hover.mapped() && hover.matchedNode() != null) {
                currentlyHighlightedNode = hover.matchedNode();
                if (!currentlyHighlightedNode.getStyleClass().contains("companion-drop-highlight")) {
                    currentlyHighlightedNode.getStyleClass().add("companion-drop-highlight");
                }
                inspectTargetHandle.setText("⌖ Drop: " + shorten(hover.descriptor().displayTitle()));
            } else {
                inspectTargetHandle.setText("⌖ Drop on Control...");
            }
            e.consume();
        });
        handle.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
            inspectTargetHandle.setText("⌖ Inspect Target");
            inspectTargetAtScenePoint(e.getSceneX(), e.getSceneY());
            e.consume();
        });
    }

    private void clearDropHighlight() {
        if (currentlyHighlightedNode != null) {
            currentlyHighlightedNode.getStyleClass().remove("companion-drop-highlight");
            currentlyHighlightedNode = null;
        }
    }

    private void ensureDrawerVisible() {
        if (!companionDrawer.isVisible()) {
            companionDrawer.setVisible(true);
            companionDrawer.setManaged(true);
            toggleDrawerBtn.setText("Hide");
            clampContainerToOverlay();
        }
    }

    private void snapInitialOrClamp() {
        double w = companionOverlayRoot.getWidth();
        double h = companionOverlayRoot.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (companionContainer.getLayoutX() == 0.0 && companionContainer.getLayoutY() == 0.0) {
            double pillW = Math.max(300, companionContainer.prefWidth(-1));
            double pillH = Math.max(46, companionContainer.prefHeight(-1));
            companionContainer.setLayoutX(Math.max(16, w - pillW - 26));
            companionContainer.setLayoutY(Math.max(16, h - pillH - 28));
        } else {
            clampContainerToOverlay();
        }
    }

    private void clampContainerToOverlay() {
        double maxW = companionOverlayRoot.getWidth();
        double maxH = companionOverlayRoot.getHeight();
        if (maxW <= 0 || maxH <= 0) {
            return;
        }
        double cw = Math.max(260, companionContainer.getWidth() > 0 ? companionContainer.getWidth() : companionContainer.prefWidth(-1));
        double ch = Math.max(44, companionContainer.getHeight() > 0 ? companionContainer.getHeight() : companionContainer.prefHeight(-1));
        double nx = Math.max(8, Math.min(maxW - cw - 8, companionContainer.getLayoutX()));
        double ny = Math.max(8, Math.min(maxH - ch - 8, companionContainer.getLayoutY()));
        companionContainer.setLayoutX(nx);
        companionContainer.setLayoutY(ny);
    }

    private static boolean isNodeHit(Node node, double sceneX, double sceneY) {
        if (!node.isVisible()) {
            return false;
        }
        Bounds boundsInScene = node.localToScene(node.getBoundsInLocal());
        return boundsInScene != null && boundsInScene.contains(sceneX, sceneY);
    }

    private static Node findDeepestVisibleNode(Node root, double sceneX, double sceneY) {
        if (!isNodeHit(root, sceneX, sceneY)) {
            return null;
        }
        if (root instanceof Parent parent) {
            List<Node> children = parent.getChildrenUnmodifiable();
            for (int i = children.size() - 1; i >= 0; i--) {
                Node hit = findDeepestVisibleNode(children.get(i), sceneX, sceneY);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return root;
    }

    private void configureCombos() {
        workspaceComponentCombo.setCellFactory(l -> new ListCell<>() {
            @Override
            protected void updateItem(ComponentDescriptor item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.displayTitle());
            }
        });
        workspaceComponentCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(ComponentDescriptor item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.displayTitle());
            }
        });

        sourceRefCombo.setCellFactory(l -> new ListCell<>() {
            @Override
            protected void updateItem(SourceReference item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.title());
            }
        });
        sourceRefCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(SourceReference item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.title());
            }
        });
    }

    private static String simpleName(String fqn) {
        int idx = fqn.lastIndexOf('.');
        return idx >= 0 ? fqn.substring(idx + 1) : fqn;
    }

    private static String shorten(String raw) {
        return raw.length() <= 20 ? raw : raw.substring(0, 17) + "...";
    }
}
