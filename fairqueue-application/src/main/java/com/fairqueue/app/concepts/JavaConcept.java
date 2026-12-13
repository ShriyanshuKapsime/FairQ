package com.fairqueue.app.concepts;

/**
 * Links an OOP/Java curriculum concept to how FairQueue actually implements it.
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
