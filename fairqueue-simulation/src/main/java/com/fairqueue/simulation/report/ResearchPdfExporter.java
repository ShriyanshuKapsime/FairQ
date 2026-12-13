package com.fairqueue.simulation.report;

import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.PolicyExperimentMetrics;
import com.fairqueue.simulation.sweep.ParameterSweepCombinationResult;
import com.fairqueue.simulation.sweep.ParameterSweepConfig;
import com.fairqueue.simulation.sweep.ParameterSweepReport;
import com.fairqueue.simulation.sweep.ParetoCandidate;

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
 * Dependency-free PDF 1.4 research sweep report generator including methodology, parameter
 * dimensions, combination tables, vector horizontal bar charts, Pareto frontier solutions,
 * rule-based insights, metric definitions, and scope limitations.
 */
public final class ResearchPdfExporter {

    private static final int PAGE_WIDTH = 612;
    private static final int PAGE_HEIGHT = 792;
    private static final int MARGIN_LEFT = 46;
    private static final int TOP_Y = 746;
    private static final int BOTTOM_Y = 52;
    private static final int LINE_HEIGHT = 14;
    private static final int MAX_CHARS_PER_LINE = 92;

    private record LineSpec(String fontKey, int fontSize, String text, Double barFraction, String barColorRgb) {
        static LineSpec text(String fontKey, int size, String text) {
            return new LineSpec(fontKey, size, text, null, null);
        }

        static LineSpec bar(String label, double fraction, String rgb) {
            return new LineSpec("F3", 9, label, fraction, rgb);
        }
    }

    public byte[] toPdfBytes(ParameterSweepReport report) {
        Objects.requireNonNull(report, "report must not be null");
        List<LineSpec> lines = buildLines(report);
        List<List<LineSpec>> pages = paginate(lines);
        return renderPdfDocument(pages);
    }

    public void exportToFile(ParameterSweepReport report, Path targetFile) throws IOException {
        Path parent = targetFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(targetFile, toPdfBytes(report));
    }

    private static List<LineSpec> buildLines(ParameterSweepReport report) {
        ParameterSweepConfig cfg = report.config();
        List<LineSpec> lines = new ArrayList<>();

        addHeading(lines, "FairQueue Research Parameter Sweep Report", 16);
        addBody(lines, "Sweep ID: " + report.sweepId() + "   |   Executed At: " + report.executedAt());
        addBody(lines, "Sweep Name: " + report.sweepName() + (report.partialDueToCancellation() ? " [PARTIAL]" : ""));
        addBlank(lines);

        addHeading(lines, "1. Research Objective, Parameter Dimensions & Methodology", 12);
        addBody(lines, "Sweep Type: " + cfg.sweepType().getDisplayName() + "   |   Mode: " + cfg.mode().name());
        addBody(lines, "Domain: " + cfg.domainName() + "   |   Scenario: " + cfg.scenarioName());
        addBody(lines, "Policies: " + String.join(", ", cfg.policyIds())
                + "   |   Resource Strategy: " + cfg.resourceSelectionPolicyId());
        addBody(lines, String.format("Base Weights (%s): wU=%.3f, wA=%.3f, wF=%.3f | Aging=%ds | Dmax=%d",
                cfg.baseWeightProfileLabel(), cfg.baseWu(), cfg.baseWa(), cfg.baseWf(),
                cfg.agingSaturationSeconds(), cfg.maxDebt()));
        addBody(lines, String.format("Repetitions: %d | Seed: %d | Urgent >= %.2f | Starvation >= %ds | Combinations Completed: %d",
                cfg.repetitions(), cfg.randomSeed(), cfg.urgentThreshold(), cfg.starvationThresholdSeconds(),
                report.combinationResults().size()));
        addBody(lines, "P95 Method: " + ExperimentReport.STANDARD_PERCENTILE_METHODOLOGY);
        addBody(lines, "Jain's Index: " + ExperimentReport.STANDARD_JAINS_DEFINITION);
        addBlank(lines);

        addHeading(lines, "2. Parameter Combination Results Summary", 12);
        addMono(lines, "#   Combination                 Policy            AvgW   P95W   MaxW   Starv  Jain    AvailU");
        addMono(lines, "-----------------------------------------------------------------------------------------------");
        double maxAvgWait = report.combinationResults().stream()
                .flatMap(cr -> cr.experimentReport().policyResults().stream())
                .mapToDouble(m -> m.getAverageWaitingSeconds().orElse(0.0))
                .max().orElse(1.0);
        if (maxAvgWait <= 0.0) {
            maxAvgWait = 1.0;
        }

        for (ParameterSweepCombinationResult cr : report.combinationResults()) {
            for (PolicyExperimentMetrics m : cr.experimentReport().policyResults()) {
                addMono(lines, String.format("%-3d %-27s %-17s %-6s %-6s %-6s %-5d  %-7s %s",
                        cr.combination().combinationIndex(),
                        truncate(cr.combination().label(), 27),
                        truncate(m.getPolicyId(), 17),
                        fmtSec(m.getAverageWaitingSeconds()),
                        fmtSec(m.getP95WaitingSeconds()),
                        fmtSec(m.getMaxWaitingSeconds()),
                        m.getStarvationCount(),
                        fmtNum4(m.getJainsFairnessIndex()),
                        fmtPct(m.getAvailableCapacityUtilizationRatio())));
            }
        }
        addBlank(lines);

        // Vector visualization bars for quick visual comparison
        addHeading(lines, "3. Vector Comparison Chart: Average Waiting Time by Configuration", 12);
        int chartCount = 0;
        for (ParameterSweepCombinationResult cr : report.combinationResults()) {
            for (PolicyExperimentMetrics m : cr.experimentReport().policyResults()) {
                if (chartCount++ >= 24) {
                    break;
                }
                double avg = m.getAverageWaitingSeconds().orElse(0.0);
                double frac = Math.min(1.0, avg / maxAvgWait);
                String barText = String.format("#%-2d %-14s %-18s %5.1fs",
                        cr.combination().combinationIndex(),
                        truncate(m.getPolicyId(), 14),
                        truncate(cr.combination().label(), 18),
                        avg);
                lines.add(LineSpec.bar(sanitizeAscii(barText), frac, "0.06 0.46 0.43"));
            }
        }
        addBlank(lines);

        addHeading(lines, "4. Pareto Frontier Analysis (Min AvgWait/P95/Starv, Max Jain)", 12);
        List<ParetoCandidate> efficient = report.paretoCandidates().stream()
                .filter(ParetoCandidate::paretoEfficient)
                .toList();
        if (efficient.isEmpty()) {
            addBody(lines, "No Pareto-efficient candidates identified.");
        } else {
            for (ParetoCandidate pc : efficient) {
                addBody(lines, String.format("- #%d [%s] %s -> AvgWait=%s, P95=%s, Starved=%d, Jain=%s",
                        pc.combinationIndex(), pc.combinationLabel(), pc.policyId(),
                        fmtSec(pc.getAverageWaitingSeconds()),
                        fmtSec(pc.getP95WaitingSeconds()),
                        pc.starvationCount(),
                        fmtNum4(pc.getJainsFairnessIndex())));
            }
        }
        addBlank(lines);

        addHeading(lines, "5. Rule-Based Research Insights & Limitations", 12);
        for (String insight : report.insights()) {
            addBody(lines, "- " + insight);
        }
        addBlank(lines);
        addBody(lines, "Scope Limitations: Results reflect deterministic discrete-event simulated time over transformed workloads. Stochastic runs vary arrival offsets and service durations around baseline offsets using SplitMix64-derived seeds.");
        return lines;
    }

    private static void addHeading(List<LineSpec> lines, String text, int size) {
        lines.add(LineSpec.text("F2", size, sanitizeAscii(text)));
    }

    private static void addBody(List<LineSpec> lines, String text) {
        for (String wrapped : wrap(sanitizeAscii(text), MAX_CHARS_PER_LINE)) {
            lines.add(LineSpec.text("F1", 10, wrapped));
        }
    }

    private static void addMono(List<LineSpec> lines, String text) {
        for (String wrapped : wrap(sanitizeAscii(text), MAX_CHARS_PER_LINE)) {
            lines.add(LineSpec.text("F3", 8, wrapped));
        }
    }

    private static void addBlank(List<LineSpec> lines) {
        lines.add(LineSpec.text("F1", 10, ""));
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
                sb.append("0 0 0 rg BT /").append(line.fontKey()).append(' ').append(line.fontSize())
                        .append(" Tf ").append(MARGIN_LEFT).append(' ').append(y)
                        .append(" Td (").append(escapePdfString(line.text())).append(") Tj ET\n");
            }
            if (line.barFraction() != null && line.barColorRgb() != null) {
                int barStartX = MARGIN_LEFT + 280;
                int barWidth = (int) Math.max(4, Math.round(line.barFraction() * 220));
                sb.append(line.barColorRgb()).append(" rg ")
                        .append(barStartX).append(' ').append(y - 1).append(' ')
                        .append(barWidth).append(" 8 re f\n");
            }
            y -= step;
        }
        sb.append("0.35 0.42 0.50 rg BT /F1 8 Tf ").append(MARGIN_LEFT).append(" 28 Td (FairQueue Research Report - Page ")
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
