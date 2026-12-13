package com.fairqueue.demo.concepts;

/**
 * Points to an authentic source file and method/type declaration anchor displayed dynamically by
 * {@link SourceExcerptReader}.
 */
public record SourceReference(
        String title,
        String sourceRelativePath,
        String anchorSignature) {
}
