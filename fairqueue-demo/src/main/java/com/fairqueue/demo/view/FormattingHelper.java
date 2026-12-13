package com.fairqueue.demo.view;

import com.fairqueue.core.model.CandidateScoreBreakdown;
import com.fairqueue.core.model.QueueTimelineEvent;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Presentation formatting utilities keeping controllers concise and free of duplicate formatting code.
 */
public final class FormattingHelper {

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private FormattingHelper() {
    }

    public static String formatTime(Instant instant) {
        return instant == null ? "—" : TIME_FORMATTER.format(instant);
    }

    public static String formatDuration(Duration duration) {
        if (duration == null) {
            return "—";
        }
        long totalMillis = Math.max(0L, duration.toMillis());
        if (totalMillis < 1000L) {
            return totalMillis + " ms";
        }
        long totalSeconds = totalMillis / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return String.format("%dh %dm %ds", hours, minutes, seconds);
        }
        if (minutes > 0) {
            return String.format("%dm %ds", minutes, seconds);
        }
        return seconds + "s";
    }

    public static String formatBusyMillis(long millis) {
        if (millis <= 0L) {
            return "0 ms";
        }
        return formatDuration(Duration.ofMillis(millis));
    }

    public static String formatUtilization(Optional<Double> ratio) {
        return ratio
                .map(value -> String.format("%.1f%%", value * 100.0))
                .orElse("Unavailable (no timing data yet)");
    }

    public static String formatDebtTransition(QueueTimelineEvent event) {
        if (event.getDebtBefore().isEmpty() && event.getDebtAfter().isEmpty()) {
            return "—";
        }
        int before = event.getDebtBefore().orElse(0);
        int after = event.getDebtAfter().orElse(before);
        return before == after ? String.valueOf(after) : before + " → " + after;
    }

    public static String explainCandidateBreakdown(CandidateScoreBreakdown b, String policyName) {
        if (policyName != null && policyName.startsWith("FCFS")) {
            return String.format(
                    "%s ranked #%d by arrival order under FCFS (numerical score not used; current debt=%d).",
                    b.getRequestId(), b.getRank(), b.getRawDebtAtDecision());
        }
        return String.format(
                "%s (%s, rank #%d): S = %.3f·U(%.3f) + %.3f·A(%.3f) + %.3f·F(%.3f) = %.4f [debt=%d]",
                b.getRequestId(),
                b.isSelected() ? "SELECTED" : "BYPASSED",
                b.getRank(),
                b.getUrgencyWeight(), b.getUrgencyValue(),
                b.getAgingWeight(), b.getAgingValue(),
                b.getFairnessWeight(), b.getFairnessDebtValue(),
                b.getFinalScore(),
                b.getRawDebtAtDecision());
    }
}
