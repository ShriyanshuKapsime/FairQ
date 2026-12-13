package com.fairqueue.demo.controller;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.PriorityCalculator;
import com.fairqueue.demo.concepts.ComponentDescriptor;
import com.fairqueue.demo.concepts.ComponentRegistry;
import com.fairqueue.demo.concepts.ConceptCatalog;
import com.fairqueue.demo.concepts.JavaConcept;
import com.fairqueue.demo.concepts.QuizQuestion;
import com.fairqueue.demo.concepts.SourceExcerptReader;
import com.fairqueue.demo.concepts.SyllabusModule;
import com.fairqueue.demo.state.ApplicationSession;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Controller for the interactive Concept Explorer &amp; Educational AFAS Calculator workspace.
 */
public final class ConceptExplorerController {

    private final PriorityCalculator calculator = new PriorityCalculator();
    private final SourceExcerptReader sourceReader = new SourceExcerptReader();
    private final List<ConceptCatalog.ConceptTopic> allTopics = ConceptCatalog.allConcepts();
    private final ObservableList<ConceptCatalog.ConceptTopic> filteredTopics = FXCollections.observableArrayList();
    private final ObservableList<ComponentDescriptor> filteredComponents = FXCollections.observableArrayList();

    private ApplicationSession session;
    private Consumer<String> workspaceNavigator;

    @FXML private TextField searchField;
    @FXML private ListView<ConceptCatalog.ConceptTopic> conceptListView;

    @FXML private Label conceptCategoryLabel;
    @FXML private Label conceptTitleLabel;
    @FXML private Label conceptSummaryLabel;
    @FXML private Label conceptFormulaLabel;
    @FXML private Label conceptExampleLabel;
    @FXML private Label conceptImplementationLabel;
    @FXML private Button openRelatedWorkspaceBtn;

    @FXML private TextField calcUField;
    @FXML private TextField calcAField;
    @FXML private TextField calcFField;
    @FXML private TextField calcWuField;
    @FXML private TextField calcWaField;
    @FXML private TextField calcWfField;
    @FXML private Label calcResultLabel;

    @FXML private ComboBox<String> syllabusModuleCombo;
    @FXML private ListView<ComponentDescriptor> componentDescriptorListView;
    @FXML private Label compDetailTitleLabel;
    @FXML private Label compConceptSummaryLabel;
    @FXML private TextArea compSourcePreviewArea;
    @FXML private Label explorerQuizQuestionLabel;
    @FXML private ComboBox<String> explorerQuizOptionsCombo;
    @FXML private Button explorerCheckQuizBtn;
    @FXML private Label explorerQuizFeedbackLabel;

    @FXML
    public void initialize() {
        filteredTopics.setAll(allTopics);
        conceptListView.setItems(filteredTopics);
        conceptListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(ConceptCatalog.ConceptTopic item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.title());
            }
        });
        conceptListView.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> renderTopic(n));

        searchField.textProperty().addListener((obs, o, n) -> filterTopics(n));

        if (!filteredTopics.isEmpty()) {
            conceptListView.getSelectionModel().selectFirst();
        }
        handleCalculateAfasScore();
        configureSyllabusAndComponentBrowser();
    }

    public void selectConceptById(String topicId) {
        if (topicId == null) {
            return;
        }
        searchField.clear();
        filteredTopics.setAll(allTopics);
        filteredTopics.stream()
                .filter(t -> t.id().equals(topicId))
                .findFirst()
                .ifPresent(topic -> {
                    conceptListView.getSelectionModel().select(topic);
                    conceptListView.scrollTo(topic);
                });
    }

    public void bind(ApplicationSession session, Consumer<String> workspaceNavigator) {
        this.session = session;
        this.workspaceNavigator = workspaceNavigator;
    }

    @FXML
    private void handleOpenRelatedWorkspace() {
        ConceptCatalog.ConceptTopic selected = conceptListView.getSelectionModel().getSelectedItem();
        if (selected != null && workspaceNavigator != null) {
            workspaceNavigator.accept(selected.targetWorkspaceName());
        }
    }

    @FXML
    private void handleLoadActiveEngineWeights() {
        if (session == null) {
            return;
        }
        WeightProfile wp = session.getProfile().getWeightProfile();
        calcWuField.setText(String.format(Locale.US, "%.4f", wp.getUrgencyWeight()));
        calcWaField.setText(String.format(Locale.US, "%.4f", wp.getAgingWeight()));
        calcWfField.setText(String.format(Locale.US, "%.4f", wp.getFairnessDebtWeight()));
        handleCalculateAfasScore();
    }

    @FXML
    private void handleCalculateAfasScore() {
        try {
            double u = Double.parseDouble(calcUField.getText().trim());
            double a = Double.parseDouble(calcAField.getText().trim());
            double f = Double.parseDouble(calcFField.getText().trim());
            double wU = Double.parseDouble(calcWuField.getText().trim());
            double wA = Double.parseDouble(calcWaField.getText().trim());
            double wF = Double.parseDouble(calcWfField.getText().trim());

            WeightProfile wp = WeightProfile.of(
                    "educational-sandbox", "1.0", "Educational Sandbox",
                    wU, wA, wF, Instant.now(), true);
            double score = calculator.calculateAfasScore(u, a, f, wp);

            calcResultLabel.getStyleClass().removeAll("status-ok", "status-error");
            calcResultLabel.getStyleClass().add("status-ok");
            calcResultLabel.setText(String.format(
                    "Educational S(i) = %.4f  =  (%.3f x %.2f) [%.4f]  +  (%.3f x %.2f) [%.4f]  +  (%.3f x %.2f) [%.4f]",
                    score,
                    wU, u, wU * u,
                    wA, a, wA * a,
                    wF, f, wF * f));
        } catch (RuntimeException ex) {
            calcResultLabel.getStyleClass().removeAll("status-ok", "status-error");
            calcResultLabel.getStyleClass().add("status-error");
            calcResultLabel.setText("Invalid educational inputs: " + ex.getMessage());
        }
    }

    private void filterTopics(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            filteredTopics.setAll(allTopics);
        } else {
            filteredTopics.setAll(allTopics.stream()
                    .filter(t -> t.title().toLowerCase(Locale.ROOT).contains(q)
                            || t.category().toLowerCase(Locale.ROOT).contains(q)
                            || t.summary().toLowerCase(Locale.ROOT).contains(q)
                            || t.fairQueueImplementation().toLowerCase(Locale.ROOT).contains(q))
                    .toList());
        }
        if (!filteredTopics.isEmpty()) {
            conceptListView.getSelectionModel().selectFirst();
        }
    }

    private void renderTopic(ConceptCatalog.ConceptTopic topic) {
        if (topic == null) {
            conceptCategoryLabel.setText("—");
            conceptTitleLabel.setText("No matching concept");
            conceptSummaryLabel.setText("—");
            conceptFormulaLabel.setText("—");
            conceptExampleLabel.setText("—");
            conceptImplementationLabel.setText("—");
            openRelatedWorkspaceBtn.setDisable(true);
            return;
        }
        conceptCategoryLabel.setText(topic.category().toUpperCase(Locale.ROOT));
        conceptTitleLabel.setText(topic.title());
        conceptSummaryLabel.setText(topic.summary());
        conceptFormulaLabel.setText(topic.formula());
        conceptExampleLabel.setText(topic.example());
        conceptImplementationLabel.setText("Implemented in: " + topic.fairQueueImplementation());
        openRelatedWorkspaceBtn.setText("Open " + topic.targetWorkspaceName());
        openRelatedWorkspaceBtn.setDisable(false);
    }

    private void configureSyllabusAndComponentBrowser() {
        List<String> modChoices = new java.util.ArrayList<>();
        modChoices.add("All Syllabus Modules (1–5)");
        for (SyllabusModule m : SyllabusModule.values()) {
            modChoices.add(m.getTitle());
        }
        syllabusModuleCombo.setItems(FXCollections.observableArrayList(modChoices));
        syllabusModuleCombo.getSelectionModel().selectFirst();

        componentDescriptorListView.setItems(filteredComponents);
        componentDescriptorListView.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(ComponentDescriptor item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : "[" + item.workspaceName() + "] " + item.displayTitle());
            }
        });
        componentDescriptorListView.getSelectionModel().selectedItemProperty()
                .addListener((obs, o, n) -> renderComponentDetails(n));

        handleSyllabusFilterChanged();
    }

    @FXML
    private void handleSyllabusFilterChanged() {
        int idx = syllabusModuleCombo.getSelectionModel().getSelectedIndex();
        if (idx <= 0) {
            filteredComponents.setAll(ComponentRegistry.allDescriptors());
        } else {
            SyllabusModule selectedMod = SyllabusModule.values()[idx - 1];
            filteredComponents.setAll(ComponentRegistry.allDescriptors().stream()
                    .filter(d -> d.javaConcepts().stream().anyMatch(c -> c.module() == selectedMod))
                    .toList());
        }
        if (!filteredComponents.isEmpty()) {
            componentDescriptorListView.getSelectionModel().selectFirst();
        } else {
            renderComponentDetails(null);
        }
    }

    private void renderComponentDetails(ComponentDescriptor d) {
        if (d == null) {
            compDetailTitleLabel.setText("No component selected");
            compConceptSummaryLabel.setText("—");
            compSourcePreviewArea.clear();
            explorerQuizQuestionLabel.setText("Select a component to attempt a knowledge check.");
            explorerQuizOptionsCombo.setItems(FXCollections.observableArrayList());
            explorerCheckQuizBtn.setDisable(true);
            explorerQuizFeedbackLabel.setText("—");
            return;
        }
        compDetailTitleLabel.setText(d.displayTitle() + "  ·  #" + d.fxId() + " (" + d.controllerClassName() + ")");
        StringBuilder sb = new StringBuilder();
        for (JavaConcept jc : d.javaConcepts()) {
            sb.append("• [").append(jc.module().name()).append("] ").append(jc.conceptTitle())
                    .append(": ").append(jc.usedWhereInFairQueue()).append("\n");
            if (jc.hasSupplementaryExample()) {
                sb.append("   ").append(jc.illustrativeExampleNote()).append("\n");
            }
        }
        compConceptSummaryLabel.setText(sb.toString().trim());
        compSourcePreviewArea.setText(d.sourceReferences().isEmpty()
                ? "No source snippet mapped."
                : sourceReader.readExcerpt(d.sourceReferences().getFirst()));

        QuizQuestion q = d.quiz();
        if (q != null) {
            explorerQuizQuestionLabel.setText(q.question());
            explorerQuizOptionsCombo.setItems(FXCollections.observableArrayList(q.options()));
            explorerQuizOptionsCombo.getSelectionModel().selectFirst();
            explorerCheckQuizBtn.setDisable(false);
            explorerQuizFeedbackLabel.setText("Choose an answer and click Check Answer.");
        }
    }

    @FXML
    private void handleCheckExplorerQuiz() {
        ComponentDescriptor sel = componentDescriptorListView.getSelectionModel().getSelectedItem();
        if (sel == null || sel.quiz() == null) {
            return;
        }
        int chosen = explorerQuizOptionsCombo.getSelectionModel().getSelectedIndex();
        if (chosen == sel.quiz().correctIndex()) {
            explorerQuizFeedbackLabel.setText("Correct! " + sel.quiz().explanation());
        } else {
            explorerQuizFeedbackLabel.setText("Not quite. Correct answer: "
                    + sel.quiz().options().get(sel.quiz().correctIndex()) + " — " + sel.quiz().explanation());
        }
    }
}
