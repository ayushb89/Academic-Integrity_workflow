package edu.srmist.academicintegrity.api;

import edu.srmist.academicintegrity.auth.SessionUser;
import edu.srmist.academicintegrity.cases.CaseService;
import edu.srmist.academicintegrity.cases.StudentHistory;
import edu.srmist.academicintegrity.system.SystemSettings;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import edu.srmist.academicintegrity.pool.ComparisonPool;
import edu.srmist.academicintegrity.store.DocumentStore;
import edu.srmist.academicintegrity.store.StoredDocument;
import edu.srmist.academicintegrity.style.StyleProfile;
import edu.srmist.academicintegrity.text.DocumentRejectedException;
import edu.srmist.academicintegrity.text.TextExtractor;
import edu.srmist.academicintegrity.text.TextTools;
import edu.srmist.academicintegrity.worker.ScanEngine;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.response.ProcessInstanceEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/v1")
public class IntegrityController {

    private final CamundaClient client;
    private final DocumentStore store;
    private final ComparisonPool pool;
    private final ScanEngine scanEngine;
    private final CaseService cases;
    private final String processId;
    private final SystemSettings settings;
    @org.springframework.beans.factory.annotation.Autowired private StudentHistory history;

    public IntegrityController(CamundaClient client, DocumentStore store, ComparisonPool pool, ScanEngine scanEngine,
                               CaseService cases, SystemSettings settings,
                               @Value("${integrity.process-id:integrity_desk_pipeline}") String processId) {
        this.client = client;
        this.store = store;
        this.pool = pool;
        this.scanEngine = scanEngine;
        this.cases = cases;
        this.processId = processId;
        this.settings = settings;
    }

    /**
     * Real submission: upload a .pdf, .docx or .txt file; the document is stored and the workflow starts.
     * curl.exe -X POST http://localhost:8080/api/v1/submit-file -F "file=@C:\path\essay.docx"
     *          -F "studentId=SRM-2026-010" -F "studentName=Asha Rao" -F "courseCode=18CSC302J"
     */
    @PostMapping(value = "/submit-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> submitFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "courseCode", defaultValue = "UNKNOWN") String courseCode,
            @RequestParam(value = "references", required = false) List<String> references,
            HttpServletRequest request) {
        // who is submitting comes from the login session, never from the form
        SessionUser user = SessionUser.from(request);
        String studentId = user.studentId();
        String studentName = user.displayName();
        byte[] bytes;
        String text;
        try {
            bytes = file.getBytes();
            text = TextExtractor.extract(file.getOriginalFilename(), bytes);
        } catch (DocumentRejectedException e) {
            return rejected(e.getMessage());
        } catch (IOException e) {
            return rejected("The uploaded file could not be read.");
        }
        StoredDocument doc = store.save(studentId, studentName, courseCode, file.getOriginalFilename(),
                text, DocumentStore.sha256(bytes));
        return start(doc, bytes.length, references);
    }

    /** Quick test without a file: JSON with pasted text (kept for demos and the "apidown" test). */
    @PostMapping("/submit")
    public ResponseEntity<Map<String, Object>> submit(@RequestBody Map<String, Object> body) {
        String studentId = String.valueOf(body.getOrDefault("studentId", "SRM-2026-001"));
        String studentName = String.valueOf(body.getOrDefault("studentName", "Unknown Student"));
        String courseCode = String.valueOf(body.getOrDefault("courseCode", "UNKNOWN"));
        String text = String.valueOf(body.getOrDefault("submissionText", ""));
        StoredDocument doc = store.save(studentId, studentName, courseCode, "pasted-text.txt", text,
                DocumentStore.sha256(text.getBytes(StandardCharsets.UTF_8)));
        return start(doc, text.getBytes(StandardCharsets.UTF_8).length, null);
    }

    /**
     * Check a file WITHOUT starting the workflow and WITHOUT storing it (it is not added to the peer pool).
     * Returns the measurements and the scores/risk computed by the deployed DMNs on the Camunda cluster.
     */
    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> analyze(
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request) {
        SessionUser user = SessionUser.from(request);
        String studentId = user.studentId();
        if (settings.analysisOutage()) {
            Map<String, Object> down = new LinkedHashMap<>();
            down.put("status", "UNAVAILABLE");
            down.put("reason", "Automatic checking is down right now. You can still submit: a faculty member will check your work by hand.");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(down);
        }
        String text;
        byte[] bytes;
        try {
            bytes = file.getBytes();
            text = TextExtractor.extract(file.getOriginalFilename(), bytes);
        } catch (DocumentRejectedException e) {
            return rejected(e.getMessage());
        } catch (IOException e) {
            return rejected("The uploaded file could not be read.");
        }
        Map<String, Object> m = scanEngine.measureWithSpans(text, studentId, null);
        Object spans = m.remove("spans");   // not a DMN input
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "ANALYZED");
        out.put("text", text);
        out.put("spans", spans);
        out.put("fileName", file.getOriginalFilename());
        out.put("sha256", DocumentStore.sha256(bytes));
        out.put("measurements", m);
        out.put("style", StyleProfile.compare(text, earlierTexts(studentId, null)));
        out.put("decisions", evaluateDecisions(m, history.priorOffences(studentId, null)));
        return ResponseEntity.ok(out);
    }

    /** Full evidence for a stored submission (re-measured against the current pool). */
    @GetMapping("/documents/{documentId}/report")
    public ResponseEntity<Map<String, Object>> report(@PathVariable("documentId") String documentId, HttpServletRequest request) {
        StoredDocument doc = store.get(documentId).orElse(null);
        if (doc == null) return ResponseEntity.notFound().build();
        SessionUser user = SessionUser.from(request);
        if (user.isStudent() && !doc.getStudentId().equalsIgnoreCase(user.studentId())) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("documentId", doc.getId());
        out.put("studentId", doc.getStudentId());
        out.put("studentName", doc.getStudentName());
        out.put("fileName", doc.getFileName());
        out.put("createdAt", doc.getCreatedAt());
        out.put("sha256", doc.getSha256());
        out.put("recordedRiskLevel", doc.getRiskLevel());
        Map<String, Object> m = scanEngine.measureWithSpans(doc.getText(), doc.getStudentId(), doc.getId());
        out.put("spans", m.remove("spans"));
        out.put("text", doc.getText());
        out.put("measurements", m);
        out.put("style", StyleProfile.compare(doc.getText(), earlierTexts(doc.getStudentId(), doc.getId())));
        return ResponseEntity.ok(out);
    }

    /** Shows exactly which documents a submission by this student would be compared against. */
    @GetMapping("/pool")
    public Map<String, Object> pool(@RequestParam(value = "studentId", defaultValue = "") String studentId) {
        List<Map<String, Object>> sources = new ArrayList<>();
        for (ComparisonPool.Source s : pool.sourcesFor(studentId, null)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", s.name);
            m.put("kind", s.kind);
            m.put("words", s.wordCount());
            sources.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("libraryFolder", pool.libraryDirectory().toString());
        out.put("count", sources.size());
        out.put("sources", sources);
        return out;
    }

    /** Texts of this student's other submissions (for the writing-style comparison). */
    private List<String> earlierTexts(String studentId, String excludeId) {
        List<String> out = new ArrayList<>();
        for (StoredDocument d : store.all())
            if (d.getStudentId() != null && d.getStudentId().equalsIgnoreCase(studentId) && !d.getId().equals(excludeId)) out.add(d.getText());
        return out;
    }

    /**
     * Batch upload (faculty/board): many files for one course in one go. File names give the student:
     * "SRM-2026-031_Priya_Sharma.pdf" -> register number SRM-2026-031, name "Priya Sharma". Each file becomes a normal case,
     * one after another, so later files are also compared with the earlier ones in the same batch.
     */
    @PostMapping(value = "/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> batch(@RequestParam("files") List<MultipartFile> files,
                                                     @RequestParam(value = "courseCode", defaultValue = "UNKNOWN") String courseCode) {
        List<Map<String, Object>> results = new ArrayList<>();
        int started = 0, n = 0;
        for (MultipartFile f : files) {
            n++;
            String original = f.getOriginalFilename() == null ? "file" + n : f.getOriginalFilename();
            String base = original.contains(".") ? original.substring(0, original.lastIndexOf('.')) : original;
            String studentId, studentName;
            int us = base.indexOf('_');
            if (us > 0) { studentId = base.substring(0, us).trim().toUpperCase(); studentName = base.substring(us + 1).replace('_', ' ').trim(); }
            else { studentId = "BATCH-" + n; studentName = base; }
            if (studentName.isEmpty()) studentName = studentId;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("file", original);
            r.put("studentId", studentId);
            r.put("studentName", studentName);
            try {
                byte[] bytes = f.getBytes();
                String text = TextExtractor.extract(original, bytes);
                StoredDocument doc = store.save(studentId, studentName, courseCode, original, text, DocumentStore.sha256(bytes));
                Map<String, Object> s = start(doc, bytes.length, null).getBody();
                r.put("status", "STARTED");
                r.put("documentId", doc.getId());
                r.put("processInstanceKey", s == null ? null : s.get("processInstanceKey"));
                started++;
            } catch (DocumentRejectedException e) {
                r.put("status", "REJECTED");
                r.put("reason", e.getMessage());
            } catch (IOException | RuntimeException e) {
                r.put("status", "FAILED");
                r.put("reason", e.getMessage());
            }
            results.add(r);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("courseCode", courseCode);
        out.put("files", files.size());
        out.put("started", started);
        out.put("results", results);
        return ResponseEntity.ok(out);
    }

    /** Evaluates calculate_scores, then assess_integrity_risk, on the cluster (the same DMNs the process uses). */
    private Map<String, Object> evaluateDecisions(Map<String, Object> measurements, int priorOffences) {
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            String scoresJson = client.newEvaluateDecisionCommand()
                    .decisionId("calculate_scores")
                    .variables(measurements)
                    .send().join()
                    .getDecisionOutput();
            out.put("calculate_scores", scoresJson);
            Map<String, Object> riskInput = new HashMap<>();
            riskInput.put("similarityScore", number(scoresJson, "similarityScore"));
            riskInput.put("paraphraseScore", number(scoresJson, "paraphraseScore"));
            riskInput.put("aiHeuristicScore", number(scoresJson, "aiHeuristicScore"));
            riskInput.put("citationIssueCount", measurements.get("citationIssueCount"));
            riskInput.put("evidenceComplete", measurements.get("evidenceComplete"));
            riskInput.put("priorOffences", priorOffences);
            String riskJson = client.newEvaluateDecisionCommand()
                    .decisionId("assess_integrity_risk")
                    .variables(riskInput)
                    .send().join()
                    .getDecisionOutput();
            out.put("assess_integrity_risk", riskJson);
            out.put("priorOffences", priorOffences);
        } catch (RuntimeException e) {
            out.put("error", "DMN evaluation on the Camunda cluster failed (is the cluster running?): " + e.getMessage());
        }
        return out;
    }

    /** Reads one number from the flat JSON object the DMN returns, e.g. {"similarityScore":17,...}. */
    private static Object number(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?[0-9.]+)").matcher(json == null ? "" : json);
        return m.find() ? Double.valueOf(m.group(1)) : null;
    }

    private ResponseEntity<Map<String, Object>> start(StoredDocument doc, long sizeBytes, List<String> references) {
        List<String> refs = new ArrayList<>();
        if (references != null) for (String r : references) if (r != null && !r.isBlank()) refs.add(r.trim());
        String name = doc.getFileName() == null ? "" : doc.getFileName();
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase() : "txt";

        // Only small values go into Camunda; the document text stays in the store (referenced by documentId).
        Map<String, Object> variables = new HashMap<>();
        variables.put("studentId", doc.getStudentId());
        variables.put("studentName", doc.getStudentName());
        variables.put("courseCode", doc.getCourseCode());
        variables.put("documentId", doc.getId());
        variables.put("fileName", doc.getFileName());
        variables.put("documentSha256", doc.getSha256());
        variables.put("fileType", ext);
        variables.put("fileSizeKb", (sizeBytes + 1023) / 1024);
        variables.put("wordCount", TextTools.tokens(doc.getText()).size());
        variables.put("declaredReferences", refs);

        cases.create(doc, processId, refs);
        ProcessInstanceEvent event = client.newCreateInstanceCommand()
                .bpmnProcessId(processId)
                .latestVersion()
                .variables(variables)
                .send()
                .join();
        cases.update(doc.getId(), c -> c.processInstanceKey = event.getProcessInstanceKey());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "STARTED");
        response.put("processId", processId);
        response.put("processInstanceKey", event.getProcessInstanceKey());
        response.put("documentId", doc.getId());
        response.put("sha256", doc.getSha256());
        return ResponseEntity.ok(response);
    }

    private ResponseEntity<Map<String, Object>> rejected(String reason) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "REJECTED");
        response.put("reason", reason);
        return ResponseEntity.badRequest().body(response);
    }
}
