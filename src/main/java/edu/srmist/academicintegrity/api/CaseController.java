package edu.srmist.academicintegrity.api;

import edu.srmist.academicintegrity.auth.SessionUser;
import edu.srmist.academicintegrity.cases.CaseService;
import edu.srmist.academicintegrity.cases.CaseSync;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import edu.srmist.academicintegrity.cases.IntegrityCase;
import io.camunda.client.CamundaClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Case dashboard, case tracker and appeals (data comes from the database the workers write to). */
@RestController
@RequestMapping("/api/v1/cases")
public class CaseController {

    private final CaseService cases;
    private final CamundaClient client;
    private final CaseSync sync;

    public CaseController(CaseService cases, CamundaClient client, CaseSync sync) {
        this.cases = cases;
        this.client = client;
        this.sync = sync;
    }

    @GetMapping
    public List<IntegrityCase> list(@RequestParam(value = "studentId", required = false) String studentId, HttpServletRequest request) {
        SessionUser user = SessionUser.from(request);
        List<IntegrityCase> list = cases.all(user.isStudent() ? user.studentId() : studentId);   // students only see their own
        list.forEach(sync::refresh);
        return cases.all(user.isStudent() ? user.studentId() : studentId);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable("id") String id, HttpServletRequest request) {
        Map<String, Object> pre = cases.details(id);
        if (pre != null) sync.refresh((IntegrityCase) pre.get("case"));
        Map<String, Object> d = cases.details(id);
        if (d == null) return ResponseEntity.notFound().build();
        if (!owns(request, (IntegrityCase) d.get("case"))) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return ResponseEntity.ok(d);
    }

    /** Publishes APPEAL_SUBMITTED correlated by documentId; it only matters while the process waits for an appeal. */
    @PostMapping("/{id}/appeal")
    public ResponseEntity<Map<String, Object>> appeal(@PathVariable("id") String id, @RequestBody Map<String, Object> body,
                                                      HttpServletRequest request) {
        Map<String, Object> d = cases.details(id);
        if (d == null) return ResponseEntity.notFound().build();
        SessionUser user = SessionUser.from(request);
        if (!user.isStudent() || !owns(request, (IntegrityCase) d.get("case"))) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        String reason = String.valueOf(body.getOrDefault("reason", "")).trim();
        Map<String, Object> out = new LinkedHashMap<>();
        if (reason.length() < 10) {
            out.put("status", "REJECTED");
            out.put("reason", "Please explain the appeal in at least 10 characters.");
            return ResponseEntity.badRequest().body(out);
        }
        client.newPublishMessageCommand()
                .messageName("APPEAL_SUBMITTED")
                .correlationKey(id)
                .timeToLive(Duration.ofMinutes(1))
                .variables(Map.of("appealReason", reason))
                .send().join();
        cases.update(id, c -> c.status = "APPEALED");
        cases.review(id, "Appeal", user.displayName(), "APPEAL_SUBMITTED", reason);
        out.put("status", "APPEAL_SENT");
        return ResponseEntity.ok(out);
    }

    private static boolean owns(HttpServletRequest request, IntegrityCase c) {
        SessionUser user = SessionUser.from(request);
        return !user.isStudent() || (c != null && c.studentId != null && c.studentId.equalsIgnoreCase(user.studentId()));
    }
}
