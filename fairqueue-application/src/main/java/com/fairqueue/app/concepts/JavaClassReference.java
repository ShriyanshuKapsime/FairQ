package com.fairqueue.app.concepts;

import java.util.List;

/**
 * Verified reference to a Java class and declared methods powering a UI control.
 */
public record JavaClassReference(
        String className,
        String roleSummary,
        List<String> verifiedMethodNames,
        String sourceRelativePath) {

    public JavaClassReference {
        verifiedMethodNames = verifiedMethodNames == null ? List.of() : List.copyOf(verifiedMethodNames);
    }
}
