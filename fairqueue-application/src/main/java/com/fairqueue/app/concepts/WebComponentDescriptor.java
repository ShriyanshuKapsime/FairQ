package com.fairqueue.app.concepts;

import java.util.List;

/**
 * Metadata mapping an interactive FairQueue web UI control to its REST endpoint,
 * underlying Java classes/methods, OOP syllabus concepts, source excerpts, and knowledge check.
 */
public record WebComponentDescriptor(
        String componentId,
        String webTargetId,
        String legacyFxId,
        String workspaceSlug,
        String workspaceName,
        String apiEndpoint,
        String displayTitle,
        String whatItDoes,
        List<String> executionFlowSteps,
        List<JavaClassReference> involvedClasses,
        List<JavaConcept> javaConcepts,
        List<SourceReference> sourceReferences,
        String relatedConceptTopicId,
        QuizQuestion quiz) {

    public WebComponentDescriptor {
        executionFlowSteps = executionFlowSteps == null ? List.of() : List.copyOf(executionFlowSteps);
        involvedClasses = involvedClasses == null ? List.of() : List.copyOf(involvedClasses);
        javaConcepts = javaConcepts == null ? List.of() : List.copyOf(javaConcepts);
        sourceReferences = sourceReferences == null ? List.of() : List.copyOf(sourceReferences);
    }
}
