package edu.srmist.academicintegrity.api;

import edu.srmist.academicintegrity.cases.CaseAuditRepository;
import edu.srmist.academicintegrity.cases.CaseService;
import edu.srmist.academicintegrity.cases.IntegrityCase;
import edu.srmist.academicintegrity.cases.NotificationRecord;
import edu.srmist.academicintegrity.cases.NotificationRecordRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** Read-only numbers for the staff analytics page, computed from the case database. */
@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {
    private static final Set<String> DECIDED = Set.of("RECORDED", "CLOSED", "REJECTED");
    private final CaseService cases;
    private final NotificationRecordRepository notifications;
    private final CaseAuditRepository audits;

    public AnalyticsController(CaseService cases, NotificationRecordRepository notifications, CaseAuditRepository audits) {
        this.cases = cases;
        this.notifications = notifications;
        this.audits = audits;
    }

    @GetMapping
    public Map<String, Object> summary() {
        List<IntegrityCase> all = cases.all(null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", all.size());
        out.put("byStatus", count(all, c -> c.status));
        out.put("byRisk", count(all, c -> c.riskLevel == null ? "PENDING" : c.riskLevel));
        out.put("byOutcome", count(all, c -> c.finalOutcome == null ? "OPEN" : c.finalOutcome));
        out.put("byCourse", count(all, c -> c.courseCode == null ? "UNKNOWN" : c.courseCode));

        List<Long> minutes = new ArrayList<>();
        for (IntegrityCase c : all)
            if (DECIDED.contains(c.status) && c.createdAt != null && c.updatedAt != null)
                minutes.add(Duration.between(c.createdAt, c.updatedAt).toSeconds());
        out.put("decided", minutes.size());
        out.put("avgSecondsToDecision", minutes.isEmpty() ? null : minutes.stream().mapToLong(Long::longValue).average().orElse(0));

        // How often people agreed with the DMN priority (MEDIUM/HIGH that ended in WARNING/PENALTY vs cleared)
        int confirmed = 0, cleared = 0;
        for (IntegrityCase c : all) {
            if (c.finalOutcome == null || c.riskLevel == null || "LOW".equals(c.riskLevel)) continue;
            if (Set.of("WARNING", "PENALTY").contains(c.finalOutcome)) confirmed++;
            else if (Set.of("CLEARED", "NO_ACTION", "OVERTURNED").contains(c.finalOutcome)) cleared++;
        }
        out.put("flaggedConfirmed", confirmed);
        out.put("flaggedCleared", cleared);

        Map<String, Long> notes = new LinkedHashMap<>();
        for (NotificationRecord n : notifications.findAll()) notes.merge(n.notificationType, 1L, Long::sum);
        out.put("notifications", notes);
        out.put("autoEscalations", audits.countByEventType("FACULTY_TIMEOUT"));
        out.put("analysisOutages", audits.countByEventType("ANALYSIS_UNAVAILABLE"));
        out.put("peerRechecks", audits.countByEventType("RECHECK_STARTED"));

        Map<String, Long> perDay = new LinkedHashMap<>();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        for (int i = 6; i >= 0; i--) perDay.put(today.minusDays(i).toString(), 0L);
        for (IntegrityCase c : all) if (c.createdAt != null) {
            String d = c.createdAt.atZone(ZoneId.of("Asia/Kolkata")).toLocalDate().toString();
            perDay.computeIfPresent(d, (k, v) -> v + 1);
        }
        out.put("submissionsPerDay", perDay);
        return out;
    }

    private static Map<String, Long> count(List<IntegrityCase> all, java.util.function.Function<IntegrityCase, String> key) {
        Map<String, Long> m = new TreeMap<>();
        for (IntegrityCase c : all) m.merge(String.valueOf(key.apply(c)), 1L, Long::sum);
        return m;
    }
}
