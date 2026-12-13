package com.fairqueue.demo.concepts;

import java.util.List;

/**
 * Single conceptual check-your-understanding question linked to an inspectable UI component or topic.
 */
public record QuizQuestion(
        String question,
        List<String> options,
        int correctIndex,
        String explanation) {
}
