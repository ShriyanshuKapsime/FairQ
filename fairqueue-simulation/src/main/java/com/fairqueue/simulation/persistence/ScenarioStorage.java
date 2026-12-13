package com.fairqueue.simulation.persistence;

import com.fairqueue.simulation.CustomScenario;
import com.fairqueue.simulation.ScenarioRequestEntry;
import com.fairqueue.simulation.ScenarioResourceEntry;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Local JSON persistence for {@link CustomScenario} definitions under {@code data/scenarios/}.
 */
public final class ScenarioStorage {

    private final Path scenariosDir;

    public ScenarioStorage(Path dataRoot) {
        this.scenariosDir = Objects.requireNonNull(dataRoot, "dataRoot must not be null").resolve("scenarios");
    }

    public void save(CustomScenario scenario) throws IOException {
        Objects.requireNonNull(scenario, "scenario must not be null");
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema", "fairqueue-scenario-v1");
        root.put("scenarioId", scenario.scenarioId());
        root.put("name", scenario.name());
        root.put("description", scenario.description());
        root.put("domainId", scenario.domainId());
        root.put("createdAt", scenario.createdAt().toString());
        root.put("updatedAt", scenario.updatedAt().toString());

        List<Map<String, Object>> resourcesList = new ArrayList<>();
        for (ScenarioResourceEntry r : scenario.resources()) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("resourceId", r.resourceId());
            map.put("displayName", r.displayName());
            map.put("resourceType", r.resourceType());
            map.put("capabilities", new ArrayList<>(r.capabilities()));
            map.put("available", r.available());
            map.put("notes", r.notes());
            resourcesList.add(map);
        }
        root.put("resources", resourcesList);

        List<Map<String, Object>> requestsList = new ArrayList<>();
        for (ScenarioRequestEntry q : scenario.requests()) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("requestId", q.requestId());
            map.put("label", q.label());
            map.put("serviceCategory", q.serviceCategory());
            map.put("priorityTier", q.priorityTier());
            map.put("requiredCapabilities", new ArrayList<>(q.requiredCapabilities()));
            map.put("arrivalOffsetSeconds", q.arrivalOffsetSeconds());
            map.put("serviceDurationSeconds", q.serviceDurationSeconds());
            map.put("metadata", q.metadata());
            requestsList.add(map);
        }
        root.put("requests", requestsList);

        AtomicFileStore.writeAtomicUtf8(fileFor(scenario.scenarioId()), JsonCodec.stringify(root));
    }

    public StorageLoadResult<CustomScenario> loadAll() {
        if (!Files.exists(scenariosDir)) {
            return new StorageLoadResult<>(List.of(), List.of());
        }
        List<CustomScenario> loaded = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        try (Stream<Path> files = Files.list(scenariosDir)) {
            List<Path> sorted = files
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
            for (Path file : sorted) {
                try {
                    String json = Files.readString(file, StandardCharsets.UTF_8);
                    loaded.add(parseScenario(JsonCodec.parseObject(json)));
                } catch (Exception ex) {
                    warnings.add("Skipped corrupted scenario '" + file.getFileName() + "': " + ex.getMessage());
                }
            }
        } catch (IOException ex) {
            warnings.add("Failed to scan scenarios directory: " + ex.getMessage());
        }
        return new StorageLoadResult<>(loaded, warnings);
    }

    public boolean delete(String scenarioId) throws IOException {
        return Files.deleteIfExists(fileFor(scenarioId));
    }

    public CustomScenario rename(CustomScenario existing, String newId, String newName) throws IOException {
        Objects.requireNonNull(existing, "existing must not be null");
        CustomScenario updated = existing.renamed(newId, newName, Instant.now());
        delete(existing.scenarioId());
        save(updated);
        return updated;
    }

    public CustomScenario duplicate(CustomScenario source, String copyId, String copyName) throws IOException {
        Objects.requireNonNull(source, "source must not be null");
        Instant now = Instant.now();
        CustomScenario copy = new CustomScenario(
                copyId,
                copyName,
                source.description(),
                source.domainId(),
                source.resources(),
                source.requests(),
                now,
                now);
        save(copy);
        return copy;
    }

    private Path fileFor(String scenarioId) {
        return scenariosDir.resolve(AtomicFileStore.sanitizeFileStem(scenarioId) + ".json");
    }

    @SuppressWarnings("unchecked")
    private static CustomScenario parseScenario(Map<String, Object> obj) {
        String id = JsonCodec.requireString(obj, "scenarioId");
        String name = JsonCodec.requireString(obj, "name");
        String desc = JsonCodec.optionalString(obj, "description");
        String domainId = JsonCodec.requireString(obj, "domainId");
        Instant createdAt = Instant.parse(JsonCodec.requireString(obj, "createdAt"));
        Instant updatedAt = Instant.parse(JsonCodec.requireString(obj, "updatedAt"));

        List<ScenarioResourceEntry> resources = new ArrayList<>();
        for (Object item : JsonCodec.requireList(obj, "resources")) {
            Map<String, Object> rm = (Map<String, Object>) item;
            Set<String> caps = new LinkedHashSet<>();
            for (Object c : JsonCodec.requireList(rm, "capabilities")) {
                caps.add(String.valueOf(c));
            }
            resources.add(new ScenarioResourceEntry(
                    JsonCodec.requireString(rm, "resourceId"),
                    JsonCodec.requireString(rm, "displayName"),
                    JsonCodec.optionalString(rm, "resourceType"),
                    caps,
                    JsonCodec.requireBoolean(rm, "available"),
                    JsonCodec.optionalString(rm, "notes")));
        }

        List<ScenarioRequestEntry> requests = new ArrayList<>();
        for (Object item : JsonCodec.requireList(obj, "requests")) {
            Map<String, Object> qm = (Map<String, Object>) item;
            Set<String> caps = new LinkedHashSet<>();
            for (Object c : JsonCodec.requireList(qm, "requiredCapabilities")) {
                caps.add(String.valueOf(c));
            }
            requests.add(new ScenarioRequestEntry(
                    JsonCodec.requireString(qm, "requestId"),
                    JsonCodec.requireString(qm, "label"),
                    JsonCodec.requireString(qm, "serviceCategory"),
                    JsonCodec.requireString(qm, "priorityTier"),
                    caps,
                    JsonCodec.requireLong(qm, "arrivalOffsetSeconds"),
                    JsonCodec.requireLong(qm, "serviceDurationSeconds"),
                    JsonCodec.optionalString(qm, "metadata")));
        }

        return new CustomScenario(id, name, desc, domainId, resources, requests, createdAt, updatedAt);
    }
}
