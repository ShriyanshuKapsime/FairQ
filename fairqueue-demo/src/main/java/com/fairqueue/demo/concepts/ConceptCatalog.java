package com.fairqueue.demo.concepts;

import java.util.List;

/**
 * Compatibility facade delegating canonical concept topics to
 * {@link com.fairqueue.app.concepts.ConceptCatalog}.
 */
public final class ConceptCatalog {

    public record ConceptTopic(
            String id,
            String title,
            String category,
            String summary,
            String formula,
            String example,
            String fairQueueImplementation,
            String targetWorkspaceName) {
    }

    private ConceptCatalog() {
    }

    public static List<ConceptTopic> allConcepts() {
        return com.fairqueue.app.concepts.ConceptCatalog.allConcepts().stream()
                .map(t -> new ConceptTopic(
                        t.id(),
                        t.title(),
                        t.category(),
                        t.summary(),
                        t.formula(),
                        t.example(),
                        t.fairQueueImplementation(),
                        t.targetWorkspaceName()))
                .toList();
    }

    public static ConceptTopic findById(String topicId) {
        if (topicId == null) {
            return null;
        }
        return allConcepts().stream()
                .filter(t -> t.id().equals(topicId))
                .findFirst()
                .orElse(null);
    }
}
