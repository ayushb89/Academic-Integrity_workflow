package edu.srmist.academicintegrity.cases;

import edu.srmist.academicintegrity.store.DocumentStore;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A student's integrity history, read from the case database. It feeds the "earlier offences" input of the DMN
 * and the history panel reviewers see.
 *
 * Counted as an earlier offence:  confirmed outcomes (WARNING, PENALTY) and HIGH cases still waiting for a decision,
 *                                 plus offences recorded before this system (student-history file / SIS).
 * Shown but NOT counted:          HIGH cases that people cleared (CLEARED, NO_ACTION, OVERTURNED), so a false alarm
 *                                 never counts against a student.
 */
@Component
public class StudentHistory {
    private static final Set<String> CONFIRMED = Set.of("WARNING", "PENALTY");
    private static final Set<String> CLEARED = Set.of("CLEARED", "NO_ACTION", "OVERTURNED");
    private static final Set<String> FINISHED = Set.of("RECORDED", "CLOSED", "REJECTED");

    private final IntegrityCaseRepository cases;
    private final DocumentStore store;
    private final CaseSync sync;     // optional: pulls the live priority of still-running cases from Camunda

    public StudentHistory(IntegrityCaseRepository cases, DocumentStore store) {
        this(cases, store, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public StudentHistory(IntegrityCaseRepository cases, DocumentStore store, CaseSync sync) {
        this.cases = cases;
        this.store = store;
        this.sync = sync;
    }

    public int priorOffences(String studentId, String excludeCaseId) {
        return (int) summary(studentId, excludeCaseId).get("priorOffences");
    }

    public Map<String, Object> summary(String studentId, String excludeCaseId) {
        if (sync != null) {
            // a HIGH case that is still running has its priority only in Camunda; copy it in before counting
            for (IntegrityCase c : cases.findAll())
                if (studentId != null && c.studentId != null && c.studentId.equalsIgnoreCase(studentId)
                        && !c.id.equals(excludeCaseId) && !FINISHED.contains(c.status)) sync.refresh(c);
        }
        int confirmed = 0, openHigh = 0, clearedHigh = 0;
        List<Map<String, Object>> rows = new ArrayList<>();
        for (IntegrityCase c : cases.findAll()) {
            if (studentId == null || c.studentId == null || !c.studentId.equalsIgnoreCase(studentId) || c.id.equals(excludeCaseId)) continue;
            String counted;
            if (c.finalOutcome != null && CONFIRMED.contains(c.finalOutcome)) { confirmed++; counted = "CONFIRMED"; }
            else if ("HIGH".equals(c.riskLevel) && !FINISHED.contains(c.status)) { openHigh++; counted = "OPEN_HIGH"; }
            else if ("HIGH".equals(c.riskLevel) && c.finalOutcome != null && CLEARED.contains(c.finalOutcome)) { clearedHigh++; counted = "CLEARED_HIGH"; }
            else counted = "NONE";
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", c.id);
            r.put("fileName", c.fileName);
            r.put("courseCode", c.courseCode);
            r.put("createdAt", c.createdAt);
            r.put("status", c.status);
            r.put("riskLevel", c.riskLevel);
            r.put("similarityScore", c.similarityScore);
            r.put("finalOutcome", c.finalOutcome);
            r.put("counted", counted);
            rows.add(r);
        }
        rows.sort((a, b) -> String.valueOf(b.get("createdAt")).compareTo(String.valueOf(a.get("createdAt"))));
        int baseline = store.baselineOffences(studentId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("studentId", studentId);
        out.put("priorOffences", baseline + confirmed + openHigh);
        out.put("confirmed", confirmed);
        out.put("openHigh", openHigh);
        out.put("clearedHigh", clearedHigh);
        out.put("recordedBefore", baseline);
        out.put("submissions", rows.size());
        out.put("cases", rows);
        return out;
    }
}
