package com.fairqueue.app.concepts;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Dynamically retrieves targeted source-code snippets from real repository {@code .java} files.
 */
public final class SourceExcerptReader {

    private static final int DEFAULT_EXCERPT_LINES = 42;

    private final Path workspaceRoot;

    public SourceExcerptReader() {
        this(resolveWorkspaceRoot().orElse(null));
    }

    public SourceExcerptReader(Path workspaceRoot) {
        this.workspaceRoot = workspaceRoot;
    }

    public static Optional<Path> resolveWorkspaceRoot() {
        Path current = Path.of("").toAbsolutePath().normalize();
        for (int depth = 0; depth < 6 && current != null; depth++) {
            if (Files.exists(current.resolve("pom.xml"))
                    && Files.isDirectory(current.resolve("fairqueue-core"))
                    && Files.isDirectory(current.resolve("fairqueue-simulation"))) {
                return Optional.of(current);
            }
            current = current.getParent();
        }
        return Optional.empty();
    }

    public Optional<Path> resolveSourceFile(String relativePath) {
        if (workspaceRoot == null || relativePath == null || relativePath.isBlank()) {
            return Optional.empty();
        }
        Path candidate = workspaceRoot.resolve(relativePath).normalize();
        if (candidate.startsWith(workspaceRoot) && Files.isRegularFile(candidate)) {
            return Optional.of(candidate);
        }
        return Optional.empty();
    }

    public String readExcerpt(SourceReference ref) {
        if (ref == null) {
            return "No source reference selected.";
        }
        Optional<Path> fileOpt = resolveSourceFile(ref.sourceRelativePath());
        if (fileOpt.isEmpty()) {
            return "Source file '" + ref.sourceRelativePath()
                    + "' is not present on disk in this packaged runtime.\n"
                    + "Verified architectural anchor: " + ref.anchorSignature();
        }
        Path file = fileOpt.get();
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            int anchorIdx = findAnchorLine(lines, ref.anchorSignature());
            int startIdx = Math.max(0, anchorIdx - 3);
            int endIdx = Math.min(lines.size(), startIdx + DEFAULT_EXCERPT_LINES);

            StringBuilder sb = new StringBuilder();
            sb.append("// File: ").append(ref.sourceRelativePath())
                    .append(" (Lines ").append(startIdx + 1).append("-").append(endIdx).append(")\n");
            for (int i = startIdx; i < endIdx; i++) {
                sb.append(String.format("%4d | %s%n", i + 1, lines.get(i)));
            }
            return sb.toString();
        } catch (IOException ex) {
            return "Unable to read '" + ref.sourceRelativePath() + "': " + ex.getMessage();
        }
    }

    private static int findAnchorLine(List<String> lines, String anchor) {
        if (anchor == null || anchor.isBlank()) {
            return 0;
        }
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains(anchor)) {
                return i;
            }
        }
        return 0;
    }
}
