package edu.srmist.academicintegrity.worker;

import edu.srmist.academicintegrity.store.DocumentStore;
import edu.srmist.academicintegrity.store.StoredDocument;
import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.Variable;
import io.camunda.client.api.response.ActivatedJob;
import io.camunda.client.api.worker.JobClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class IntegrityWorkers {

    private static final Logger log = LoggerFactory.getLogger(IntegrityWorkers.class);

    private final DocumentStore store;
    private final ScanEngine scanEngine;

    public IntegrityWorkers(DocumentStore store, ScanEngine scanEngine) {
        this.store = store;
        this.scanEngine = scanEngine;
    }

    /** Looks up the student's history (SIS history file + earlier HIGH cases) automatically. */
    @JobWorker(type = "fetch-history")
    public Map<String, Object> fetchHistory(@Variable String studentId, @Variable String documentId) {
        int prior = store.priorOffences(studentId, documentId);
        log.info("[fetch-history] student {} has {} prior offence(s)", studentId, prior);
        return Map.of("priorOffences", prior);
    }

    /**
     * "Scan API" step. Loads the submitted document by documentId and only MEASURES it
     * (word windows matched against the reference library and other students' submissions,
     * AI-typical phrases, sentence lengths). It does NOT compute similarityScore, paraphraseScore or aiHeuristicScore:
     * the DMN "calculate_scores", called by the next BPMN task, turns the measurements into scores.
     * The word "apidown" in a document still simulates a scan-API outage (BPMN error 500).
     */
    @JobWorker(type = "run-ai-scan", autoComplete = false)
    public void runAiScan(final JobClient client, final ActivatedJob job,
                          @Variable String documentId) {
        StoredDocument doc = store.get(documentId).orElseThrow(
                () -> new IllegalStateException("Unknown documentId " + documentId));
        String text = doc.getText() == null ? "" : doc.getText();
        log.info("[run-ai-scan] job {} scanning {} ({} characters)", job.getKey(), documentId, text.length());

        if (text.toLowerCase().contains("apidown")) {
            log.warn("[run-ai-scan] Simulating API outage -> BPMN error 500");
            client.newThrowErrorCommand(job)
                    .errorCode("500")
                    .errorMessage("AI scan API unavailable")
                    .send().join();
            return;
        }

        Map<String, Object> measurements = scanEngine.measure(text, doc.getStudentId(), documentId);
        log.info("[run-ai-scan] compared with {} document(s): windows={} matched={} best={} phraseHits={} sentences={}",
                measurements.get("poolSize"), measurements.get("totalWindows"), measurements.get("matchedWindows"),
                measurements.get("bestMatchSource"), measurements.get("phraseHits"), measurements.get("sentenceCount"));

        client.newCompleteCommand(job)
                .variables(measurements)
                .send().join();
    }

    /** Remove this worker if you converted "Record in SIS" to a REST connector. */
    @JobWorker(type = "sync-sis")
    public Map<String, Object> syncSis(final ActivatedJob job) {
        Map<String, Object> vars = job.getVariablesAsMap();
        Object risk = vars.get("riskAssessment");
        String level = risk instanceof Map ? String.valueOf(((Map<?, ?>) risk).get("riskLevel")) : null;
        Object documentId = vars.get("documentId");
        if (documentId != null) {
            store.recordOutcome(String.valueOf(documentId), level); // feeds "prior offences" of the student's next case
        }
        log.info("[sync-sis] Recording result for student {} -> {}", vars.get("studentId"), level);
        return Map.of("sisRecorded", true);
    }

    /** Shared by "Send Result" and "Escalate Delay" tasks. */
    @JobWorker(type = "send-email")
    public Map<String, Object> sendEmail(final ActivatedJob job) {
        Map<String, Object> vars = job.getVariablesAsMap();
        if ("Task_NotifyDean".equals(job.getElementId())) {
            log.warn("[send-email] ESCALATION to Dean: Disciplinary Board review exceeded SLA for student {}",
                    vars.get("studentId"));
            return Map.of("deanNotified", true);
        }
        log.info("[send-email] Result sent to student {}: {}",
                vars.get("studentId"), vars.get("riskAssessment"));
        return Map.of("studentNotified", true);
    }
}
