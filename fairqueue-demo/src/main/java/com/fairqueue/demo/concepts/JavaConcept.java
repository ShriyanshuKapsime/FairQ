package com.fairqueue.demo.concepts;

/**
 * Curriculum-mapped Java / OOP concept demonstrated by a FairQueue component, keeping real
 * production usage distinct from any supplementary illustrative syllabus examples.
 */
public record JavaConcept(
        String conceptTitle,
        SyllabusModule module,
        String usedWhereInFairQueue,
        String explanation,
        String illustrativeExampleNote) {

    public boolean hasSupplementaryExample() {
        return illustrativeExampleNote != null && !illustrativeExampleNote.isBlank();
    }
}
