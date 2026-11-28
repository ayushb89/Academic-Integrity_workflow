package edu.srmist.academicintegrity.system;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Demo switch for "the analysis service is down". While it is on, the parse-text worker throws the BPMN error
 * ANALYSIS_UNAVAILABLE, the main process catches it and a faculty member checks the submission by hand.
 */
@Component
public class SystemSettings {
    private final AtomicBoolean analysisOutage = new AtomicBoolean(false);
    private volatile String changedBy = "system";
    private volatile Instant changedAt = Instant.now();

    public boolean analysisOutage() { return analysisOutage.get(); }

    public void setAnalysisOutage(boolean on, String by) {
        analysisOutage.set(on);
        changedBy = by;
        changedAt = Instant.now();
    }

    public String changedBy() { return changedBy; }
    public Instant changedAt() { return changedAt; }
}
