package edu.srmist.academicintegrity;

import edu.srmist.academicintegrity.cases.IntegrityCase;
import edu.srmist.academicintegrity.cases.IntegrityCaseRepository;
import edu.srmist.academicintegrity.cases.StudentHistory;
import edu.srmist.academicintegrity.store.DocumentStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudentHistoryTest {
    @TempDir Path tmp;

    static IntegrityCase c(String id, String student, String status, String risk, String outcome) {
        IntegrityCase x = new IntegrityCase();
        x.id = id; x.studentId = student; x.status = status; x.riskLevel = risk; x.finalOutcome = outcome;
        x.fileName = id + ".pdf"; x.createdAt = Instant.now();
        return x;
    }

    @Test
    void countsConfirmedAndUndecidedHighButNotClearedHigh() {
        IntegrityCaseRepository repo = mock(IntegrityCaseRepository.class);
        when(repo.findAll()).thenReturn(List.of(
                c("D1", "AYUSH", "RECORDED", "HIGH", "WARNING"),      // confirmed -> counts
                c("D2", "AYUSH", "IN_REVIEW", "HIGH", null),          // high, still undecided -> counts
                c("D3", "AYUSH", "RECORDED", "HIGH", "NO_ACTION"),    // cleared by the board -> shown, not counted
                c("D4", "AYUSH", "RECORDED", "LOW", "CLEARED"),       // ordinary -> not counted
                c("D5", "OTHER", "RECORDED", "HIGH", "PENALTY"),      // another student -> ignored
                c("D6", "AYUSH", "ANALYSING", null, null)));          // the current case -> excluded
        StudentHistory h = new StudentHistory(repo, new DocumentStore(tmp.toString()));
        Map<String, Object> s = h.summary("ayush", "D6");
        assertEquals(1, s.get("confirmed"));
        assertEquals(1, s.get("openHigh"));
        assertEquals(1, s.get("clearedHigh"));
        assertEquals(2, s.get("priorOffences"));
        assertEquals(4, s.get("submissions"));
        assertEquals(1, new StudentHistory(repo, new DocumentStore(tmp.resolve("x").toString())).priorOffences("SRM-2026-005", null),
                "baseline from the student-history file (SRM-2026-005 = 1) still counts");
    }
}
