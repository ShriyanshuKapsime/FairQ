package com.fairqueue.simulation.persistence;

import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.ahp.ConsistencyAnalyzer;
import com.fairqueue.core.ahp.PairwiseComparisonMatrix;
import com.fairqueue.core.ahp.WeightProfile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Local JSON persistence for {@link StoredWeightProfile} and {@link DomainConfigRecord} entries.
 */
public final class ProfileStorage {

    private static final String WEIGHT_PREFIX = "weight-";
    private static final String DOMAIN_PREFIX = "domain-";

    private final Path profilesDir;

    public ProfileStorage(Path dataRoot) {
        this.profilesDir = Objects.requireNonNull(dataRoot, "dataRoot must not be null").resolve("profiles");
    }

    public void saveWeightProfile(StoredWeightProfile stored) throws IOException {
        Objects.requireNonNull(stored, "stored must not be null");
        WeightProfile p = stored.profile();

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema", "fairqueue-weight-profile-v1");
        root.put("profileId", p.getProfileId());
        root.put("version", p.getVersion());
        root.put("label", p.getLabel());
        root.put("origin", stored.origin().name());
        root.put("urgencyWeight", p.getUrgencyWeight());
        root.put("agingWeight", p.getAgingWeight());
        root.put("fairnessDebtWeight", p.getFairnessDebtWeight());
        root.put("createdAt", p.getCreatedAt().toString());
        root.put("illustrativeDefault", p.isIllustrativeDefault());

        p.getCalculationMethod().ifPresent(m -> root.put("calculationMethod", m.name()));
        p.getSourceMatrix().ifPresent(matrix -> {
            List<List<Double>> rows = new ArrayList<>();
            double[][] arr = matrix.toArray();
            for (double[] r : arr) {
                List<Double> row = new ArrayList<>();
                for (double v : r) {
                    row.add(v);
                }
                rows.add(row);
            }
            root.put("matrixCriteria", matrix.getCriteriaNames());
            root.put("sourceMatrix", rows);
        });
        p.getConsistencyReport().ifPresent(report -> {
            Map<String, Object> rep = new LinkedHashMap<>();
            rep.put("lambdaMax", report.lambdaMax());
            rep.put("consistencyIndex", report.consistencyIndex());
            rep.put("randomIndex", report.randomIndex());
            rep.put("consistencyRatio", report.consistencyRatio());
            rep.put("warningThreshold", report.warningThreshold());
            rep.put("warningTriggered", report.warningTriggered());
            rep.put("message", report.message());
            root.put("consistencyReport", rep);
        });

        Path target = weightFileFor(p.getProfileId());
        AtomicFileStore.writeAtomicUtf8(target, JsonCodec.stringify(root));
    }

    public StorageLoadResult<StoredWeightProfile> loadAllWeightProfiles() {
        if (!Files.exists(profilesDir)) {
            return new StorageLoadResult<>(List.of(), List.of());
        }
        List<StoredWeightProfile> loaded = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        try (Stream<Path> files = Files.list(profilesDir)) {
            List<Path> sorted = files
                    .filter(p -> p.getFileName().toString().startsWith(WEIGHT_PREFIX)
                            && p.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
            for (Path file : sorted) {
                try {
                    String content = Files.readString(file, StandardCharsets.UTF_8);
                    loaded.add(parseWeightProfile(JsonCodec.parseObject(content)));
                } catch (Exception ex) {
                    warnings.add("Skipped corrupted weight profile '" + file.getFileName() + "': " + ex.getMessage());
                }
            }
        } catch (IOException ex) {
            warnings.add("Failed to scan profiles directory: " + ex.getMessage());
        }
        return new StorageLoadResult<>(loaded, warnings);
    }

    public boolean deleteWeightProfile(String profileId) throws IOException {
        return Files.deleteIfExists(weightFileFor(profileId));
    }

    public StoredWeightProfile renameWeightProfile(
            StoredWeightProfile existing,
            String newProfileId,
            String newLabel) throws IOException {
        Objects.requireNonNull(existing, "existing must not be null");
        WeightProfile p = existing.profile();
        WeightProfile renamed = reconstructWith(p, newProfileId, p.getVersion(), newLabel, Instant.now());
        StoredWeightProfile updated = new StoredWeightProfile(renamed, existing.origin());
        deleteWeightProfile(p.getProfileId());
        saveWeightProfile(updated);
        return updated;
    }

    public StoredWeightProfile duplicateWeightProfile(
            StoredWeightProfile source,
            String copyProfileId,
            String copyLabel) throws IOException {
        Objects.requireNonNull(source, "source must not be null");
        WeightProfile p = source.profile();
        WeightProfile copy = reconstructWith(p, copyProfileId, "1.0-copy", copyLabel, Instant.now());
        WeightProfileOrigin copyOrigin = source.origin() == WeightProfileOrigin.BUILTIN_PRESET
                ? WeightProfileOrigin.USER_CUSTOM
                : source.origin();
        StoredWeightProfile storedCopy = new StoredWeightProfile(copy, copyOrigin);
        saveWeightProfile(storedCopy);
        return storedCopy;
    }

    public void saveDomainConfig(DomainConfigRecord record) throws IOException {
        Objects.requireNonNull(record, "record must not be null");
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema", "fairqueue-domain-config-v1");
        root.put("domainId", record.domainId());
        root.put("agingSaturationSeconds", record.agingSaturationSeconds());
        root.put("maxDebt", record.maxDebt());
        root.put("debtIncrementStep", record.debtIncrementStep());
        root.put("defaultSchedulingPolicyId", record.defaultSchedulingPolicyId());
        root.put("defaultResourcePolicyId", record.defaultResourcePolicyId());
        root.put("weightProfileId", record.weightProfileId());
        AtomicFileStore.writeAtomicUtf8(domainFileFor(record.domainId()), JsonCodec.stringify(root));
    }

    public StorageLoadResult<DomainConfigRecord> loadAllDomainConfigs() {
        if (!Files.exists(profilesDir)) {
            return new StorageLoadResult<>(List.of(), List.of());
        }
        List<DomainConfigRecord> loaded = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        try (Stream<Path> files = Files.list(profilesDir)) {
            List<Path> sorted = files
                    .filter(p -> p.getFileName().toString().startsWith(DOMAIN_PREFIX)
                            && p.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
            for (Path file : sorted) {
                try {
                    String content = Files.readString(file, StandardCharsets.UTF_8);
                    Map<String, Object> obj = JsonCodec.parseObject(content);
                    loaded.add(new DomainConfigRecord(
                            JsonCodec.requireString(obj, "domainId"),
                            JsonCodec.requireLong(obj, "agingSaturationSeconds"),
                            JsonCodec.requireInt(obj, "maxDebt"),
                            JsonCodec.requireInt(obj, "debtIncrementStep"),
                            JsonCodec.requireString(obj, "defaultSchedulingPolicyId"),
                            JsonCodec.requireString(obj, "defaultResourcePolicyId"),
                            JsonCodec.requireString(obj, "weightProfileId")
                    ));
                } catch (Exception ex) {
                    warnings.add("Skipped corrupted domain config '" + file.getFileName() + "': " + ex.getMessage());
                }
            }
        } catch (IOException ex) {
            warnings.add("Failed to scan domain configs: " + ex.getMessage());
        }
        return new StorageLoadResult<>(loaded, warnings);
    }

    public boolean deleteDomainConfig(String domainId) throws IOException {
        return Files.deleteIfExists(domainFileFor(domainId));
    }

    private Path weightFileFor(String profileId) {
        return profilesDir.resolve(WEIGHT_PREFIX + AtomicFileStore.sanitizeFileStem(profileId) + ".json");
    }

    private Path domainFileFor(String domainId) {
        return profilesDir.resolve(DOMAIN_PREFIX + AtomicFileStore.sanitizeFileStem(domainId) + ".json");
    }

    private static StoredWeightProfile parseWeightProfile(Map<String, Object> obj) {
        String id = JsonCodec.requireString(obj, "profileId");
        String version = JsonCodec.requireString(obj, "version");
        String label = JsonCodec.requireString(obj, "label");
        WeightProfileOrigin origin = WeightProfileOrigin.valueOf(JsonCodec.requireString(obj, "origin"));
        double wU = JsonCodec.requireDouble(obj, "urgencyWeight");
        double wA = JsonCodec.requireDouble(obj, "agingWeight");
        double wF = JsonCodec.requireDouble(obj, "fairnessDebtWeight");
        Instant createdAt = Instant.parse(JsonCodec.requireString(obj, "createdAt"));
        boolean illustrative = JsonCodec.requireBoolean(obj, "illustrativeDefault");

        Map<String, Object> repObj = JsonCodec.optionalObject(obj, "consistencyReport");
        if (obj.containsKey("sourceMatrix") && repObj != null) {
            List<Object> rawCriteria = JsonCodec.requireList(obj, "matrixCriteria");
            List<String> criteria = rawCriteria.stream().map(String::valueOf).toList();
            List<Object> rawMatrix = JsonCodec.requireList(obj, "sourceMatrix");
            double[][] matrixArr = new double[rawMatrix.size()][];
            for (int i = 0; i < rawMatrix.size(); i++) {
                @SuppressWarnings("unchecked")
                List<Object> row = (List<Object>) rawMatrix.get(i);
                matrixArr[i] = new double[row.size()];
                for (int j = 0; j < row.size(); j++) {
                    matrixArr[i][j] = ((Number) row.get(j)).doubleValue();
                }
            }
            PairwiseComparisonMatrix matrix = PairwiseComparisonMatrix.of(criteria, matrixArr);
            String methodRaw = JsonCodec.optionalString(obj, "calculationMethod");
            AhpWeightCalculator.CalculationMethod method = methodRaw == null
                    ? AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR
                    : AhpWeightCalculator.CalculationMethod.valueOf(methodRaw);

            ConsistencyAnalyzer.ConsistencyReport report = new ConsistencyAnalyzer.ConsistencyReport(
                    JsonCodec.requireDouble(repObj, "lambdaMax"),
                    JsonCodec.requireDouble(repObj, "consistencyIndex"),
                    JsonCodec.requireDouble(repObj, "randomIndex"),
                    JsonCodec.requireDouble(repObj, "consistencyRatio"),
                    JsonCodec.requireDouble(repObj, "warningThreshold"),
                    JsonCodec.requireBoolean(repObj, "warningTriggered"),
                    JsonCodec.requireString(repObj, "message")
            );
            WeightProfile profile = WeightProfile.fromAhp(
                    id, version, label, wU, wA, wF, matrix, method, report, createdAt, illustrative);
            return new StoredWeightProfile(profile, origin);
        }

        WeightProfile profile = WeightProfile.of(id, version, label, wU, wA, wF, createdAt, illustrative);
        return new StoredWeightProfile(profile, origin);
    }

    private static WeightProfile reconstructWith(
            WeightProfile source,
            String id,
            String version,
            String label,
            Instant timestamp) {
        if (source.getSourceMatrix().isPresent()
                && source.getCalculationMethod().isPresent()
                && source.getConsistencyReport().isPresent()) {
            return WeightProfile.fromAhp(
                    id,
                    version,
                    label,
                    source.getUrgencyWeight(),
                    source.getAgingWeight(),
                    source.getFairnessDebtWeight(),
                    source.getSourceMatrix().get(),
                    source.getCalculationMethod().get(),
                    source.getConsistencyReport().get(),
                    timestamp,
                    source.isIllustrativeDefault());
        }
        return WeightProfile.of(
                id,
                version,
                label,
                source.getUrgencyWeight(),
                source.getAgingWeight(),
                source.getFairnessDebtWeight(),
                timestamp,
                source.isIllustrativeDefault());
    }
}
