package com.fairqueue.demo.concepts;

import java.util.List;

/**
 * Complete, source-backed educational metadata for one inspectable FairQueue UI component.
 */
public record ComponentDescriptor(
        String componentId,
        String fxId,
        String workspaceName,
        String fxmlResourcePath,
        String controllerClassName,
        String displayTitle,
        String whatItDoes,
        List<String> executionFlowSteps,
        List<JavaClassReference> involvedClasses,
        List<JavaConcept> javaConcepts,
        List<SourceReference> sourceReferences,
        String relatedConceptTopicId,
        QuizQuestion quiz) {
}
