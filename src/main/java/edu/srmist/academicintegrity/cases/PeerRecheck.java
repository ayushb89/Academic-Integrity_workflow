package edu.srmist.academicintegrity.cases;

import edu.srmist.academicintegrity.store.DocumentStore;
import edu.srmist.academicintegrity.store.StoredDocument;
import edu.srmist.academicintegrity.text.TextTools;
import io.camunda.client.CamundaClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fixes the "first uploader passes" gap: when a new submission matches an EARLIER student's submission that was
 * already cleared, that earlier submission is checked again (a new process instance for the same case), so it is
 * now compared with the new one and both students reach a reviewer. Each case is re-checked at most once.
 */
@Component
public class PeerRecheck {
    private static final Logger log = LoggerFactory.getLogger(PeerRecheck.class);
    private static final Set<String> FINISHED = Set.of("RECORDED", "CLOSED");
    private static final Set<String> CLEAN = Set.of("CLEARED", "NO_ACTION");

    private final CamundaClient client;
    private final CaseService cases;
    private final CaseAuditRepository audits;
    private final IntegrityCaseRepository caseRepo;
    private final DocumentStore store;
    private final String processId;

    public PeerRecheck(CamundaClient client, CaseService cases, CaseAuditRepository audits, IntegrityCaseRepository caseRepo,
                       DocumentStore store, @Value("${integrity.process-id:integrity_desk_pipeline}") String processId) {
        this.client = client;
        this.cases = cases;
        this.audits = audits;
        this.caseRepo = caseRepo;
        this.store = store;
        this.processId = processId;
    }

    public void recheck(List<String> peerDocIds, String newDocId) {
        for (String id : peerDocIds) {
            try {
                IntegrityCase c = caseRepo.findById(id).orElse(null);
                StoredDocument doc = store.get(id).orElse(null);
                if (c == null || doc == null) continue;
                cases.audit(newDocId, "PEER_MATCH", "system", "matches earlier submission " + id + " (" + c.studentName + ")");
                boolean cleared = FINISHED.contains(c.status) && (c.finalOutcome == null || CLEAN.contains(c.finalOutcome));
                if (!cleared || audits.existsByCaseIdAndEventType(id, "RECHECK_STARTED")) continue;

                Map<String, Object> v = new HashMap<>();
                String name = doc.getFileName() == null ? "document.txt" : doc.getFileName();
                v.put("studentId", doc.getStudentId());
                v.put("studentName", doc.getStudentName());
                v.put("courseCode", doc.getCourseCode());
                v.put("documentId", id);
                v.put("fileName", name);
                v.put("documentSha256", doc.getSha256());
                v.put("fileType", name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase() : "txt");
                v.put("fileSizeKb", (doc.getText().getBytes(StandardCharsets.UTF_8).length + 1023) / 1024);
                v.put("wordCount", TextTools.tokens(doc.getText()).size());
                v.put("declaredReferences", List.of());
                v.put("recheckReason", "matched by later submission " + newDocId);
                long key = client.newCreateInstanceCommand().bpmnProcessId(processId).latestVersion().variables(v).send().join().getProcessInstanceKey();
                String previous = c.finalOutcome;
                cases.update(id, x -> {
                    x.status = "SUBMITTED";
                    x.processInstanceKey = key;
                    x.finalOutcome = null;
                    x.riskLevel = null;
                    x.similarityScore = null;
                    x.paraphraseScore = null;
                    x.aiHeuristicScore = null;
                });
                cases.audit(id, "RECHECK_STARTED", "system", "re-checked because later submission " + newDocId
                        + " matches it (previous outcome " + previous + ")");
                log.info("[peer-recheck] {} re-checked because of {}", id, newDocId);
            } catch (RuntimeException e) {
                log.warn("[peer-recheck] {} not re-checked: {}", id, e.getMessage());
            }
        }
    }
}
