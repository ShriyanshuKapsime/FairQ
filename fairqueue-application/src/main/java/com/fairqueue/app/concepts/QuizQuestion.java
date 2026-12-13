package com.fairqueue.app.concepts;

import java.util.List;

/**
 * Conceptual multiple-choice knowledge check tied to an inspectable FairQueue component.
 */
public record QuizQuestion(
        String question,
        List<String> options,
        int correctIndex,
        String explanation) {

    public QuizQuestion {
        options = options == null ? List.of() : List.copyOf(options);
    }
}
