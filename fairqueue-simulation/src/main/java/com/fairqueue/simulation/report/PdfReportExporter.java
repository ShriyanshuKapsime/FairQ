package com.fairqueue.simulation.report;

import com.fairqueue.simulation.ExperimentConfig;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.PolicyExperimentMetrics;
import com.fairqueue.simulation.PolicyRepetitionMetrics;
import com.fairqueue.simulation.ResourceAnalytics;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Dependency-free PDF 1.4 report generator formatting {@link ExperimentReport} configuration,
 * metric definitions, policy comparisons, repetition aggregates, fairness analysis, resource analytics,
 * and factual observations.
 */
public final class PdfReportExporter {

    private static final int PAGE_WIDTH = 612;
    private static final int PAGE_HEIGHT = 792;
    private static final int MARGIN_LEFT = 46;
    private static final int TOP_Y = 746;
    private static final int BOTTOM_Y = 52;
    private static final int LINE_HEIGHT = 14;
    private static final int MAX_CHARS_PER_LINE = 92;

    private record LineSpec(String fontKey, int fontSize, String text) {
    }

    public byte[] toPdfBytes(ExperimentReport report) {
        Objects.requireNonNull(report, "report must not be null");
        List<LineSpec> lines = buildLines(report);
        List<List<LineSpec>> pages = paginate(lines);
        return renderPdfDocument(pages);
    }

    public void exportToFile(ExperimentReport report, Path targetFile) throws IOException {
        Path parent = targetFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(targetFile, toPdfBytes(report));
    }

    private static List<LineSpec> buildLines(ExperimentReport report) {
        ExperimentConfig cfg = report.config();
        List<LineSpec> lines = new ArrayList<>();

        addHeading(lines, "FairQueue Controlled Experiment Report", 16);
        addBody(lines, "Experiment ID: " + report.experimentId() + "   |   Executed At: " + report.executedAt());
        addBody(lines, "Experiment Name: " + report.experimentName());
        addBlank(lines);

        addHeading(lines, "1. Reproducible Experiment Configuration & Thresholds", 12);
        addBody(lines, "Mode: " + cfg.mode().name() + "   |   Domain: " + cfg.domainName() + " (" + cfg.domainId() + ")");
        addBody(lines, "Scenario: " + cfg.scenarioName() + " (" + cfg.scenarioId() + ")");
        addBody(lines, "Workload: " + report.workloadSummary());
        addBody(lines, "Policies Tested: " + String.join(", ", cfg.policyIds()));
        addBody(lines, "Resource Selection Strategy: " + cfg.resourceSelectionPolicyId());
        addBody(lines, String.format("Weight Profile: %s (wU=%.4f, wA=%.4f, wF=%.4f)",
                cfg.weightProfileLabel(), cfg.urgencyWeight(), cfg.agingWeight(), cfg.fairnessDebtWeight()));
        addBody(lines, String.format("Aging Sat: %ds | Max Debt: %d | Urgent >= %.2f | Starvation >= %ds | Reps: %d | Seed: %d",
                cfg.agingSaturationSeconds(), cfg.maxDebt(), cfg.urgentThreshold(),
                cfg.starvationThresholdSeconds(), cfg.repetitions(), cfg.randomSeed()));
        addBody(lines, "P95 Methodology: " + report.percentileMethodology());
        addBody(lines, "Jain's Fairness Definition: " + report.jainsFairnessDefinition());
        addBlank(lines);

        addHeading(lines, "2. Policy Waiting, Response, Starvation & Fairness Results", 12);
        addMono(lines, "Policy              Done   AvgW   MedW   P95W   MaxW   UrgR   Starv  Jain    UtilF  UtilA");
        addMono(lines, "-------------------------------------------------------------------------------------------");
        for (PolicyExperimentMetrics m : report.policyResults()) {
            String row = String.format("%-19s %2d/%-2d  %-6s %-6s %-6s %-6s %-6s %-5d  %-7s %-6s %s",
                    truncate(m.getPolicyId(), 19),
                    m.getCompletedRequests(),
                    m.getTotalRequests(),
                    fmtSec(m.getAverageWaitingSeconds()),
                    fmtSec(m.getMedianWaitingSeconds()),
                    fmtSec(m.getP95WaitingSeconds()),
                    fmtSec(m.getMaxWaitingSeconds()),
                    fmtSec(m.getUrgentResponseTimeSeconds()),
                    m.getStarvationCount(),
                    fmtNum4(m.getJainsFairnessIndex()),
                    fmtPct(m.getResourceUtilizationRatio()),
                    fmtPct(m.getAvailableCapacityUtilizationRatio()));
            addMono(lines, row);
        }
        addBlank(lines);

        addHeading(lines, "3. Fairness, Throughput & Category Distribution Analysis", 12);
        for (PolicyExperimentMetrics m : report.policyResults()) {
            addBody(lines, String.format("%s (%s): turnaround=%s, throughput=%s/hr, bypasses=%d, debtAccrued=%d, maxDebt=%d, compatFails=%d",
                    m.getPolicyId(), m.getWeightSummary(),
                    fmtSec(m.getAverageTurnaroundSeconds()),
                    fmtNum1(m.getThroughputPerHour()),
                    m.getTotalBypasses(), m.getTotalDebtAccrued(),
                    m.getMaxFairnessDebt(), m.getCompatibilityFailureCount()));
            addBody(lines, "  Debt distribution: " + m.getFairnessDebtDistribution()
                    + "   |   Wait buckets: " + m.getWaitingTimeDistribution());
            addBody(lines, "  Category allocations: " + m.getAllocationDistributionByCategory());
            m.getAggregateMetrics().ifPresent(agg -> {
                if (m.getRepetitionResults().size() > 1) {
                    String avgStat = agg.getAverageWaitingSeconds()
                            .map(s -> String.format("mean=%.1fs min=%.1fs max=%.1fs sd=%.2fs", s.mean(), s.min(), s.max(), s.stdDev()))
                            .orElse("N/A");
                    String p95Stat = agg.getP95WaitingSeconds()
                            .map(s -> String.format("mean=%.1fs min=%.1fs max=%.1fs sd=%.2fs", s.mean(), s.min(), s.max(), s.stdDev()))
                            .orElse("N/A");
                    String jainStat = agg.getJainsFairnessIndex()
                            .map(s -> String.format("mean=%.4f min=%.4f max=%.4f sd=%.4f", s.mean(), s.min(), s.max(), s.stdDev()))
                            .orElse("N/A");
                    addBody(lines, "  Aggregates (" + m.getRepetitionResults().size() + " reps): AvgW[" + avgStat + "] | P95W[" + p95Stat + "] | J[" + jainStat + "]");
                }
            });
        }
        addBlank(lines);

        if (cfg.repetitions() > 1) {
            addHeading(lines, "4. Per-Repetition Breakdown", 12);
            for (PolicyExperimentMetrics m : report.policyResults()) {
                for (PolicyRepetitionMetrics r : m.getRepetitionResults()) {
                    addMono(lines, String.format("  %-14s rep=%2d seed=%-12d AvgW=%-6s P95W=%-6s MaxW=%-6s Starv=%2d J=%s",
                            truncate(m.getPolicyId(), 14),
                            r.repetitionIndex(),
                            r.repetitionSeed(),
                            fmtSec(r.getAverageWaitingSeconds()),
                            fmtSec(r.getP95WaitingSeconds()),
                            fmtSec(r.getMaxWaitingSeconds()),
                            r.starvationCount(),
                            fmtNum4(r.getJainsFairnessIndex())));
                }
            }
            addBlank(lines);
        }

        addHeading(lines, (cfg.repetitions() > 1 ? "5" : "4") + ". Resource Utilization Analysis", 12);
        for (PolicyExperimentMetrics m : report.policyResults()) {
            addBody(lines, "Policy: " + m.getPolicyId());
            for (ResourceAnalytics r : m.getResourceAnalytics()) {
                addMono(lines, String.format("  %-12s %-28s Busy=%6ds  Idle=%6ds  Util=%-6s  Alloc=%d",
                        truncate(r.resourceId(), 12),
                        truncate(r.displayName(), 28),
                        r.busyMillis() / 1000L,
                        r.idleMillis() / 1000L,
                        fmtPct(r.getUtilizationRatio()),
                        r.allocationCount()));
            }
        }
        addBlank(lines);

        addHeading(lines, (cfg.repetitions() > 1 ? "6" : "5") + ". Factual Observations", 12);
        if (report.observations().isEmpty()) {
            addBody(lines, "No observations recorded.");
        } else {
            for (String obs : report.observations()) {
                addBody(lines, "- " + obs);
            }
        }
        return lines;
    }

    private static void addHeading(List<LineSpec> lines, String text, int size) {
        lines.add(new LineSpec("F2", size, sanitizeAscii(text)));
    }

    private static void addBody(List<LineSpec> lines, String text) {
        for (String wrapped : wrap(sanitizeAscii(text), MAX_CHARS_PER_LINE)) {
            lines.add(new LineSpec("F1", 10, wrapped));
        }
    }

    private static void addMono(List<LineSpec> lines, String text) {
        for (String wrapped : wrap(sanitizeAscii(text), MAX_CHARS_PER_LINE)) {
            lines.add(new LineSpec("F3", 9, wrapped));
        }
    }

    private static void addBlank(List<LineSpec> lines) {
        lines.add(new LineSpec("F1", 10, ""));
    }

    private static List<List<LineSpec>> paginate(List<LineSpec> lines) {
        List<List<LineSpec>> pages = new ArrayList<>();
        List<LineSpec> current = new ArrayList<>();
        int y = TOP_Y;
        for (LineSpec line : lines) {
            int step = line.fontSize() > 12 ? LINE_HEIGHT + 6 : LINE_HEIGHT;
            if (y - step < BOTTOM_Y && !current.isEmpty()) {
                pages.add(current);
                current = new ArrayList<>();
                y = TOP_Y;
            }
            current.add(line);
            y -= step;
        }
        if (!current.isEmpty() || pages.isEmpty()) {
            pages.add(current);
        }
        return pages;
    }

    private static byte[] renderPdfDocument(List<List<LineSpec>> pages) {
        int pageCount = pages.size();
        int totalObjects = 5 + pageCount * 2;
        List<Integer> offsets = new ArrayList<>(totalObjects + 1);
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        writeAscii(out, "%PDF-1.4\n");
        offsets.add(0);

        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pageCount; i++) {
            kids.append(6 + i * 2).append(" 0 R ");
        }

        recordObj(out, offsets, 1, "<< /Type /Catalog /Pages 2 0 R >>");
        recordObj(out, offsets, 2, "<< /Type /Pages /Kids [ " + kids + "] /Count " + pageCount + " >>");
        recordObj(out, offsets, 3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>");
        recordObj(out, offsets, 4, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>");
        recordObj(out, offsets, 5, "<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>");

        for (int i = 0; i < pageCount; i++) {
            int pageObjNum = 6 + i * 2;
            int contentObjNum = 7 + i * 2;
            String pageDict = "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + PAGE_WIDTH + " " + PAGE_HEIGHT + "] "
                    + "/Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R >> >> "
                    + "/Contents " + contentObjNum + " 0 R >>";
            recordObj(out, offsets, pageObjNum, pageDict);

            String streamData = buildPageStream(pages.get(i), i + 1, pageCount);
            byte[] streamBytes = streamData.getBytes(StandardCharsets.ISO_8859_1);
            String contentObj = "<< /Length " + streamBytes.length + " >>\nstream\n"
                    + streamData + "\nendstream";
            recordObj(out, offsets, contentObjNum, contentObj);
        }

        int xrefOffset = out.size();
        writeAscii(out, "xref\n0 " + (totalObjects + 1) + "\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (int i = 1; i <= totalObjects; i++) {
            writeAscii(out, String.format("%010d 00000 n \n", offsets.get(i)));
        }
        writeAscii(out, "trailer\n<< /Size " + (totalObjects + 1) + " /Root 1 0 R >>\nstartxref\n"
                + xrefOffset + "\n%%EOF\n");
        return out.toByteArray();
    }

    private static String buildPageStream(List<LineSpec> lines, int pageNum, int pageCount) {
        StringBuilder sb = new StringBuilder();
        int y = TOP_Y;
        for (LineSpec line : lines) {
            int step = line.fontSize() > 12 ? LINE_HEIGHT + 6 : LINE_HEIGHT;
            if (!line.text().isEmpty()) {
                sb.append("BT /").append(line.fontKey()).append(' ').append(line.fontSize())
                        .append(" Tf ").append(MARGIN_LEFT).append(' ').append(y)
                        .append(" Td (").append(escapePdfString(line.text())).append(") Tj ET\n");
            }
            y -= step;
        }
        sb.append("BT /F1 8 Tf ").append(MARGIN_LEFT).append(" 28 Td (FairQueue Report - Page ")
                .append(pageNum).append(" of ").append(pageCount).append(") Tj ET\n");
        return sb.toString();
    }

    private static void recordObj(ByteArrayOutputStream out, List<Integer> offsets, int objNum, String body) {
        offsets.add(out.size());
        writeAscii(out, objNum + " 0 obj\n" + body + "\nendobj\n");
    }

    private static void writeAscii(ByteArrayOutputStream out, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.ISO_8859_1);
        out.write(bytes, 0, bytes.length);
    }

    private static String escapePdfString(String s) {
        return s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    private static String sanitizeAscii(String text) {
        if (text == null) {
            return "";
        }
        String normalized = text
                .replace("→", "->")
                .replace("—", "-")
                .replace("–", "-")
                .replace("≤", "<=")
                .replace("≥", ">=")
                .replace("λ", "lambda");
        StringBuilder sb = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            sb.append((c >= 32 && c <= 126) ? c : ' ');
        }
        return sb.toString();
    }

    private static List<String> wrap(String text, int maxWidth) {
        if (text.length() <= maxWidth) {
            return List.of(text);
        }
        List<String> out = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(text.length(), start + maxWidth);
            if (end < text.length()) {
                int space = text.lastIndexOf(' ', end);
                if (space > start) {
                    end = space;
                }
            }
            out.add(text.substring(start, end).trim());
            start = end;
            while (start < text.length() && text.charAt(start) == ' ') {
                start++;
            }
        }
        return out;
    }

    private static String fmtSec(Optional<Double> v) {
        return v.map(d -> String.format("%.1fs", d)).orElse("N/A");
    }

    private static String fmtNum1(Optional<Double> v) {
        return v.map(d -> String.format("%.1f", d)).orElse("N/A");
    }

    private static String fmtNum4(Optional<Double> v) {
        return v.map(d -> String.format("%.4f", d)).orElse("N/A");
    }

    private static String fmtPct(Optional<Double> v) {
        return v.map(d -> String.format("%.1f%%", d * 100.0)).orElse("N/A");
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max - 2) + "..";
    }
}
