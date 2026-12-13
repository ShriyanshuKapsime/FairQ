package com.fairqueue.simulation.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Local JSON persistence for {@link AppSettingsRecord} under {@code data/settings/}.
 */
public final class SettingsStorage {

    private final Path settingsFile;

    public SettingsStorage(Path dataRoot) {
        this.settingsFile = Objects.requireNonNull(dataRoot, "dataRoot must not be null")
                .resolve("settings")
                .resolve("app-settings.json");
    }

    public void save(AppSettingsRecord settings) throws IOException {
        Objects.requireNonNull(settings, "settings must not be null");
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema", "fairqueue-settings-v1");
        root.put("activeDomainId", settings.activeDomainId());
        root.put("activeWeightProfileId", settings.activeWeightProfileId());
        root.put("defaultAgingSaturationSeconds", settings.defaultAgingSaturationSeconds());
        root.put("defaultMaxDebt", settings.defaultMaxDebt());
        AtomicFileStore.writeAtomicUtf8(settingsFile, JsonCodec.stringify(root));
    }

    public StorageLoadResult<AppSettingsRecord> load() {
        if (!Files.exists(settingsFile)) {
            return new StorageLoadResult<>(java.util.List.of(AppSettingsRecord.defaults()), java.util.List.of());
        }
        try {
            String json = Files.readString(settingsFile, StandardCharsets.UTF_8);
            Map<String, Object> obj = JsonCodec.parseObject(json);
            AppSettingsRecord record = new AppSettingsRecord(
                    JsonCodec.optionalString(obj, "activeDomainId"),
                    JsonCodec.optionalString(obj, "activeWeightProfileId"),
                    JsonCodec.requireLong(obj, "defaultAgingSaturationSeconds"),
                    JsonCodec.requireInt(obj, "defaultMaxDebt"));
            return new StorageLoadResult<>(java.util.List.of(record), java.util.List.of());
        } catch (Exception ex) {
            return new StorageLoadResult<>(
                    java.util.List.of(AppSettingsRecord.defaults()),
                    java.util.List.of("Recovered defaults after corrupted app-settings.json: " + ex.getMessage()));
        }
    }
}
