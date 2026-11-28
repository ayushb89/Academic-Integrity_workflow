package edu.srmist.academicintegrity.api;

import edu.srmist.academicintegrity.auth.SessionUser;
import edu.srmist.academicintegrity.cases.CaseService;
import edu.srmist.academicintegrity.mail.MailSender;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.search.enums.ProcessInstanceState;
import io.camunda.client.api.search.response.ProcessInstance;
import io.camunda.client.api.search.response.Variable;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * Housekeeping for demos: cancels running Camunda instances whose case no longer exists in the database
 * (left behind when the database is reset). Those instances raise "Unknown documentId" incidents in Operate.
 * Staff only. Call with ?dryRun=true first to see what would be cancelled.
 */
@RestController
@RequestMapping("/api/v1/system")
public class MaintenanceController {
    private static final Set<String> OURS = Set.of("integrity_desk_pipeline", "academic_integrity_pipeline", "ai_academic_integrity",
            "analysis_child", "notification_child");
    private final CamundaClient client;
    private final CaseService cases;
    private final MailSender mail;

    public MaintenanceController(CamundaClient client, CaseService cases, MailSender mail) { this.client = client; this.cases = cases; this.mail = mail; }

    /** Staff only: sends one sample outcome notice to Mailpit so the HTML e-mail design can be checked. */
    @PostMapping("/test-mail")
    public ResponseEntity<Map<String, Object>> testMail(HttpServletRequest request) {
        SessionUser u = SessionUser.from(request);
        if (u == null || u.isStudent()) return ResponseEntity.status(403).body(Map.of("status", "ERROR", "reason", "Staff only."));
        boolean ok = mail.send("demo.student@student.srmist.test", "Academic integrity review result",
                "Case DOC-DEMO1234: Final outcome: CLEARED.\n\nA reviewer read the highlighted passages and found no misconduct. Nothing further is needed from you.\n\nOpen Integrity Desk to see the details.");
        return ResponseEntity.ok(Map.of("sent", ok));
    }

    @PostMapping("/cleanup-orphans")
    public ResponseEntity<Map<String, Object>> cleanup(@RequestParam(name = "dryRun", defaultValue = "true") boolean dryRun, HttpServletRequest request) {
        SessionUser u = SessionUser.from(request);
        if (u == null || u.isStudent()) return ResponseEntity.status(403).body(Map.of("status", "ERROR", "reason", "Staff only."));
        List<ProcessInstance> running = client.newProcessInstanceSearchRequest()
                .filter(f -> f.state(ProcessInstanceState.ACTIVE)).page(p -> p.limit(1000)).send().join().items();
        List<Map<String, Object>> orphans = new ArrayList<>();
        int kept = 0;
        for (ProcessInstance pi : running) {
            if (pi.getParentProcessInstanceKey() != null) continue;           // children are cancelled with their parent
            if (!OURS.contains(pi.getProcessDefinitionId())) continue;
            long key = pi.getProcessInstanceKey();
            String doc = null;
            for (Variable v : client.newVariableSearchRequest().filter(f -> f.processInstanceKey(key).name("documentId")).send().join().items()) {
                doc = v.getValue() == null ? null : v.getValue().replace("\"", "");
            }
            if (doc != null && cases.exists(doc)) { kept++; continue; }
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("processInstanceKey", String.valueOf(key));
            o.put("processId", pi.getProcessDefinitionId());
            o.put("documentId", doc);
            if (!dryRun) {
                try { client.newCancelInstanceCommand(key).send().join(); o.put("cancelled", true); }
                catch (Exception e) { o.put("cancelled", false); o.put("error", e.getMessage()); }
            }
            orphans.add(o);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("dryRun", dryRun);
        out.put("keptRunning", kept);
        out.put("orphans", orphans.size());
        out.put("details", orphans);
        return ResponseEntity.ok(out);
    }
}
