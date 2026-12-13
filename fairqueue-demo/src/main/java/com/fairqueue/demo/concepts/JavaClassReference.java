package com.fairqueue.demo.concepts;

import java.util.List;

/**
 * Verified link to a real FairQueue class, its architectural responsibility, declared methods,
 * and repository source path.
 */
public record JavaClassReference(
        String className,
        String roleSummary,
        List<String> verifiedMethodNames,
        String sourceRelativePath) {
}
