package edu.srmist.academicintegrity.worker;

import edu.srmist.academicintegrity.cases.CaseService;
import edu.srmist.academicintegrity.cases.PeerRecheck;
import edu.srmist.academicintegrity.cases.StudentHistory;
import edu.srmist.academicintegrity.auth.AppUser;
import edu.srmist.academicintegrity.auth.AppUserRepository;
import edu.srmist.academicintegrity.mail.MailSender;
import edu.srmist.academicintegrity.system.SystemSettings;
import edu.srmist.academicintegrity.pool.ComparisonPool;
import edu.srmist.academicintegrity.store.DocumentStore;
import edu.srmist.academicintegrity.store.StoredDocument;
import io.camunda.client.annotation.JobWorker;
import io.camunda.client.api.response.ActivatedJob;
import io.camunda.client.api.worker.JobClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Job workers for the new process "academic_integrity_pipeline" and its two child processes.
 * Each @JobWorker type equals a zeebe:taskDefinition type in the BPMN files.
 * (fetch-history is shared with the old process and lives in IntegrityWorkers.)
 */
@Component
public class PipelineWorkers {

    private static final Logger log = LoggerFactory.getLogger(PipelineWorkers.class);

    private final DocumentStore store;
    private final ComparisonPool pool;
    private final ScanEngine scanEngine;
    private final CaseService cases;
    private final SystemSettings settings;
    private final PeerRecheck peerRecheck;
    private final MailSender mail;
    private final AppUserRepository users;
    private final StudentHistory history;

    public PipelineWorkers(DocumentStore store, ComparisonPool pool, ScanEngine scanEngine, CaseService cases, SystemSettings settings,
                           PeerRecheck peerRecheck, MailSender mail, AppUserRepository users, StudentHistory history) {
        this.history = history;
        this.peerRecheck = peerRecheck;
        this.mail = mail;
        this.users = users;
        this.settings = settings;
        this.store = store;
        this.pool = pool;
        this.scanEngine = scanEngine;
        this.cases = cases;
    }

    // ---------------- main process ----------------

    @JobWorker(type = "desk-persist-case")
    public Map<String, Object> persistCase(final ActivatedJob job) {
        String id = str(job, "documentId");
        cases.update(id, c -> {
            c.status = "ANALYSING";
            c.processInstanceKey = job.getProcessInstanceKey();
        });
        cases.audit(id, "CASE_INITIALIZED", "system", "process instance " + job.getProcessInstanceKey());
        log.info("[persist-case] case {} initialised", id);
        return Map.of("caseStatus", "ANALYSING");
    }

    /** Records the final outcome, derived from whichever human decision the case went through. */
    /** Student history for the pipeline (same logic as the original process's fetch-history worker). */
    @JobWorker(type = "desk-fetch-history")
    public Map<String, Object> fetchHistory(final ActivatedJob job) {
        String studentId = str(job, "studentId");
        int prior = history.priorOffences(studentId, str(job, "documentId"));
        log.info("[fetch-history] student {} has {} prior offence(s)", studentId, prior);
        return Map.of("priorOffences", prior);
    }

    @JobWorker(type = "desk-persist-outcome")
    public Map<String, Object> persistOutcome(final ActivatedJob job) {
        Map<String, Object> v = job.getVariablesAsMap();
        String id = String.valueOf(v.get("documentId"));
        String board = (String) v.get("boardDecision");
        String faculty = (String) v.get("facultyDecision");
        String finalOutcome = board != null ? board : "CLEARED";       // NO_ACTION, WARNING, PENALTY or CLEARED
        Object risk = v.get("riskAssessment");
        String riskLevel = risk instanceof Map ? String.valueOf(((Map<?, ?>) risk).get("riskLevel")) : null;
        String route = (String) v.get("reviewRoute");
        cases.update(id, c -> {
            c.status = "RECORDED";
            c.riskLevel = riskLevel;
            c.reviewRoute = route;
            c.similarityScore = intOrNull(v.get("similarityScore"));
            c.paraphraseScore = intOrNull(v.get("paraphraseScore"));
            c.aiHeuristicScore = intOrNull(v.get("aiHeuristicScore"));
            c.finalOutcome = finalOutcome;
        });
        store.recordOutcome(id, finalOutcome);   // WARNING/PENALTY count as prior offences for the student's next case
        cases.audit(id, "OUTCOME_RECORDED", "system", "risk " + riskLevel + ", route " + route
                + ", faculty decision " + faculty + ", board decision " + board
                + ", evidence findings " + v.get("itemFindings") + " -> final outcome " + finalOutcome);
        log.info("[persist-outcome] case {} risk={} route={} outcome={}", id, riskLevel, route, finalOutcome);
        return Map.of("finalOutcome", finalOutcome);
    }

    /** Generic audit step; the task header eventType says what happened. */
    @JobWorker(type = "desk-persist-event")
    public Map<String, Object> persistEvent(final ActivatedJob job) {
        String type = job.getCustomHeaders().getOrDefault("eventType", "EVENT");
        Map<String, Object> v = job.getVariablesAsMap();
        String id = String.valueOf(v.get("documentId"));
        Map<String, Object> out = new HashMap<>();
        switch (type) {
            case "FACULTY_TIMEOUT" -> {
                cases.audit(id, type, "system", "faculty review not completed in time: escalated to the integrity board automatically");
                out.put("facultyDecision", "ESCALATE");
                out.put("decisionReason", "Escalated automatically: faculty review was not completed before the deadline");
            }
            case "CLARIFICATION_TIMEOUT" -> {
                cases.audit(id, type, "system", "student did not answer before the deadline");
                out.put("clarificationResponse", "NO RESPONSE (deadline passed)");
            }
            case "APPEAL_DECIDED" -> {
                String decision = String.valueOf(v.get("appealDecision"));
                String outcome = "OVERTURN".equals(decision) ? "OVERTURNED" : String.valueOf(v.get("finalOutcome"));
                cases.update(id, c -> { c.status = "CLOSED"; c.finalOutcome = outcome; });
                store.recordOutcome(id, outcome);
                cases.audit(id, type, "appeal panel", decision + ": " + v.get("appealNote") + " (appeal reason: " + v.get("appealReason") + ")");
                out.put("finalOutcome", outcome);
            }
            case "SIS_SYNC_FAILED" -> cases.audit(id, type, "system", "REST connector to the SIS failed; case continues, sync to be retried manually");
            default -> cases.audit(id, type, "system", String.valueOf(job.getCustomHeaders()));
        }
        log.info("[persist-event] case {} {}", id, type);
        return out;
    }

    // ---------------- analysis child process ----------------

    /** Loads the stored document and lists the comparison sources for the parallel multi-instance step. */
    @JobWorker(type = "desk-parse-text", autoComplete = false)
    public void parseText(final JobClient client, final ActivatedJob job) {
        String id = str(job, "documentId");
        StoredDocument doc = store.get(id).orElseThrow(() -> new IllegalStateException("Unknown documentId " + id));
        if (settings.analysisOutage() || doc.getText().toLowerCase().contains("apidown")) {
            log.warn("[parse-text] analysis outage -> BPMN error ANALYSIS_UNAVAILABLE");
            cases.audit(id, "ANALYSIS_UNAVAILABLE", "system", "Automatic checking unavailable; sent to faculty for a manual check");
            client.newThrowErrorCommand(job).errorCode("ANALYSIS_UNAVAILABLE")
                    .errorMessage("Analysis service unavailable").send().join();
            return;
        }
        List<String> sourceIds = new ArrayList<>();
        for (ComparisonPool.Source s : pool.sourcesFor(doc.getStudentId(), id)) sourceIds.add(s.name);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sourceIds", sourceIds);
        out.put("extractionStatus", "OK");
        cases.audit(id, "TEXT_PARSED", "system", sourceIds.size() + " comparison source(s)");
        log.info("[parse-text] {} -> {} source(s)", id, sourceIds.size());
        client.newCompleteCommand(job).variables(out).send().join();
    }

    /** One instance per source (parallel multi-instance): how much of the document matches THIS source. */
    @JobWorker(type = "desk-calculate-similarity")
    public Map<String, Object> calculateSimilarity(final ActivatedJob job) {
        String id = str(job, "documentId");
        String sourceId = str(job, "sourceId");
        StoredDocument doc = store.get(id).orElseThrow(() -> new IllegalStateException("Unknown documentId " + id));
        List<ComparisonPool.Source> one = new ArrayList<>();
        for (ComparisonPool.Source s : pool.sourcesFor(doc.getStudentId(), id)) if (s.name.equals(sourceId)) one.add(s);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sourceId", sourceId);
        if (one.isEmpty()) {
            result.put("status", "SOURCE_REMOVED");
        } else {
            Map<String, Object> m = scanEngine.measureWith(doc.getText(), one);
            result.put("kind", one.get(0).kind);
            result.put("matchedWindows", m.get("matchedWindows"));
            result.put("matchedTokens", m.get("matchedTokens"));
            result.put("paraphraseSentences", m.get("paraphraseSentences"));
            result.put("status", "OK");
            int w = (int) m.get("matchedWindows"), p = (int) m.get("paraphraseSentences");
            if (w > 0 || p > 0) cases.evidence(id, sourceId, one.get(0).kind, w, (int) m.get("matchedTokens"), p);
        }
        return Map.of("sourceResult", result);
    }

    @JobWorker(type = "desk-run-ai-detection")
    public Map<String, Object> runAiDetection(final ActivatedJob job) {
        String id = str(job, "documentId");
        StoredDocument doc = store.get(id).orElseThrow(() -> new IllegalStateException("Unknown documentId " + id));
        Map<String, Object> m = scanEngine.measureWith(doc.getText(), List.of());   // heuristics need no sources
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : List.of("phraseHits", "aiPhrasesFound", "sentenceCount", "avgSentenceLength", "lengthVariation")) out.put(k, m.get(k));
        out.put("aiSignalType", "HEURISTIC (phrase hits + sentence uniformity); not a trained model");
        return out;
    }

    /** Union of all matches (the per-source results cannot simply be added: windows overlap) + evidence items. */
    @JobWorker(type = "desk-verify-evidence")
    public Map<String, Object> verifyEvidence(final ActivatedJob job) {
        String id = str(job, "documentId");
        StoredDocument doc = store.get(id).orElseThrow(() -> new IllegalStateException("Unknown documentId " + id));
        Map<String, Object> m = new LinkedHashMap<>(scanEngine.measure(doc.getText(), doc.getStudentId(), id));
        List<String> items = new ArrayList<>();
        for (Object p : (List<?>) m.get("matchedPassages")) if (items.size() < 3) items.add("Copied passage " + p);
        for (Object p : (List<?>) m.get("paraphraseMatches")) if (items.size() < 3) items.add("Reworded sentence " + p);
        m.put("evidenceItems", items);
        cases.update(id, c -> c.status = "ANALYSED");
        cases.audit(id, "EVIDENCE_VERIFIED", "system", "eligible " + m.get("eligibleTokens") + ", matched " + m.get("matchedTokens")
                + ", reworded " + m.get("paraphraseTokens") + ", citation issues " + m.get("citationIssueCount")
                + ", complete " + m.get("evidenceComplete"));
        @SuppressWarnings("unchecked")
        List<String> peers = (List<String>) m.getOrDefault("peerMatches", List.of());
        if (!peers.isEmpty()) peerRecheck.recheck(peers, id);
        log.info("[verify-evidence] {} matched={}/{} paraphrase={} complete={}", id, m.get("matchedTokens"),
                m.get("eligibleTokens"), m.get("paraphraseTokens"), m.get("evidenceComplete"));
        return m;
    }

    // ---------------- notification child process (and reminder / dean tasks) ----------------

    @JobWorker(type = "desk-prepare-notification")
    public Map<String, Object> prepareNotification(final ActivatedJob job) {
        Map<String, Object> v = job.getVariablesAsMap();
        String type = String.valueOf(v.get("notificationType"));
        String subject = switch (type) {
            case "REJECTED" -> "Your submission could not be accepted";
            case "OUTCOME" -> "Academic integrity review result";
            default -> "Academic integrity notice";
        };
        String body = "Case " + v.get("documentId") + ": " + v.get("message");
        return Map.of("notificationSubject", subject, "notificationBody", body);
    }

    @JobWorker(type = "desk-send-notification")
    public Map<String, Object> sendNotification(final ActivatedJob job) {
        Map<String, Object> v = job.getVariablesAsMap();
        String type = job.getCustomHeaders().getOrDefault("notificationType", String.valueOf(v.get("notificationType")));
        String id = String.valueOf(v.get("documentId"));
        String recipient = switch (type) {
            case "FACULTY_REMINDER" -> "faculty reviewer";
            case "DEAN_ESCALATION" -> "dean";
            default -> "student " + v.get("studentId");
        };
        String subject = v.get("notificationSubject") != null && !"FACULTY_REMINDER".equals(type) && !"DEAN_ESCALATION".equals(type)
                ? String.valueOf(v.get("notificationSubject"))
                : ("FACULTY_REMINDER".equals(type) ? "Reminder: faculty review pending" : "SLA exceeded: board review pending");
        String body = v.get("notificationBody") != null ? String.valueOf(v.get("notificationBody")) : "Case " + id;
        String nid = cases.notification(id, recipient, type, subject, body);
        if (mail.enabled()) {
            List<String> to = new ArrayList<>();
            switch (type) {
                case "FACULTY_REMINDER" -> users.findByRole("FACULTY").forEach(u -> to.add(u.email));
                case "DEAN_ESCALATION" -> users.findByRole("BOARD").forEach(u -> to.add(u.email));
                default -> to.add(users.findByStudentIdIgnoreCase(String.valueOf(v.get("studentId")))
                        .map(u -> u.email).orElse(v.get("studentId") + "@student.srmist.test"));
            }
            for (String addr : to) mail.send(addr, subject, body + "\n\nOpen Integrity Desk to see the details: http://localhost:8080/#/app/cases/" + id);
        }
        if ("REJECTED".equals(type)) cases.update(id, c -> { c.status = "REJECTED"; c.finalOutcome = "REJECTED"; });
        log.info("[send-notification] {} -> {}: {}", type, recipient, subject);
        return Map.of("notificationId", nid);
    }

    private static String str(ActivatedJob job, String name) {
        Object o = job.getVariablesAsMap().get(name);
        return o == null ? null : String.valueOf(o);
    }

    private static Integer intOrNull(Object o) {
        return o instanceof Number n ? (int) Math.round(n.doubleValue()) : null;
    }
}
