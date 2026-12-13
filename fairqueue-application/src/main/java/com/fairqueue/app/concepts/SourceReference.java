package com.fairqueue.app.concepts;

/**
 * Pointer to a real Java source file and anchor signature in the repository.
 */
public record SourceReference(
        String title,
        String sourceRelativePath,
        String anchorSignature) {
}
