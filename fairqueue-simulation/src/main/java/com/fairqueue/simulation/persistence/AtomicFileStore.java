package com.fairqueue.simulation.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Provides atomic file writes and safe directory resolution outside compiled Maven target directories.
 */
public final class AtomicFileStore {

    private AtomicFileStore() {
    }

    /**
     * Resolves the canonical {@code FairQueue/data} directory regardless of whether the process
     * was launched from the repository root or from a submodule such as {@code fairqueue-demo}.
     */
    public static Path resolveDefaultDataRoot() {
        Path cwd = Path.of("").toAbsolutePath().normalize();
        if (Files.exists(cwd.resolve("fairqueue-core")) && Files.exists(cwd.resolve("pom.xml"))) {
            return cwd.resolve("data");
        }
        Path parent = cwd.getParent();
        if (parent != null && Files.exists(parent.resolve("fairqueue-core")) && Files.exists(parent.resolve("pom.xml"))) {
            return parent.resolve("data");
        }
        return cwd.resolve("data");
    }

    /**
     * Writes UTF-8 content to {@code targetFile} atomically via a temporary sibling file.
     */
    public static void writeAtomicUtf8(Path targetFile, String content) throws IOException {
        Path parent = targetFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path tempFile = Files.createTempFile(parent, targetFile.getFileName().toString() + ".", ".tmp");
        try {
            Files.writeString(tempFile, content, StandardCharsets.UTF_8);
            try {
                Files.move(tempFile, targetFile,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException fallback) {
                Files.move(tempFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    /**
     * Sanitizes an identifier into a safe portable filename stem.
     */
    public static String sanitizeFileStem(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            throw new IllegalArgumentException("Identifier must not be blank");
        }
        return rawId.trim().toLowerCase().replaceAll("[^a-z0-9._-]+", "-");
    }
}
