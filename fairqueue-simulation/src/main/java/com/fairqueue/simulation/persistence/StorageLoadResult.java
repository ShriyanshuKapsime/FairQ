package com.fairqueue.simulation.persistence;

import java.util.List;

/**
 * Result of loading persisted records from disk, including non-fatal recovery warnings for any
 * corrupted or malformed files encountered.
 */
public record StorageLoadResult<T>(
        List<T> items,
        List<String> recoveryWarnings) {

    public StorageLoadResult {
        items = List.copyOf(items);
        recoveryWarnings = List.copyOf(recoveryWarnings);
    }
}
