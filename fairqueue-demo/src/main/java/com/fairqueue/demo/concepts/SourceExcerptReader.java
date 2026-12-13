package com.fairqueue.demo.concepts;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Compatibility delegate to {@link com.fairqueue.app.concepts.SourceExcerptReader}.
 */
public final class SourceExcerptReader {

    private final com.fairqueue.app.concepts.SourceExcerptReader delegate;

    public SourceExcerptReader() {
        this.delegate = new com.fairqueue.app.concepts.SourceExcerptReader();
    }

    public SourceExcerptReader(Path workspaceRoot) {
        this.delegate = new com.fairqueue.app.concepts.SourceExcerptReader(workspaceRoot);
    }

    public static Optional<Path> resolveWorkspaceRoot() {
        return com.fairqueue.app.concepts.SourceExcerptReader.resolveWorkspaceRoot();
    }

    public Optional<Path> resolveSourceFile(String relativePath) {
        return delegate.resolveSourceFile(relativePath);
    }

    public String readExcerpt(SourceReference ref) {
        if (ref == null) {
            return "No source reference selected.";
        }
        return delegate.readExcerpt(new com.fairqueue.app.concepts.SourceReference(
                ref.title(), ref.sourceRelativePath(), ref.anchorSignature()));
    }
}
