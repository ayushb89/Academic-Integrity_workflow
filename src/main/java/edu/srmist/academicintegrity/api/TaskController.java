package edu.srmist.academicintegrity.api;

import edu.srmist.academicintegrity.auth.SessionUser;
import edu.srmist.academicintegrity.cases.CaseService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.search.enums.UserTaskState;
import io.camunda.client.api.search.response.UserTask;
import io.camunda.client.api.search.response.Variable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Custom task inbox for the React portal. The browser never sees Camunda credentials:
 * this backend searches and completes user tasks with its own client.
 */
@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {

    private static final List<String> SHOWN = List.of("documentId", "studentId", "studentName", "fileName",
            "similarityScore", "paraphraseScore", "aiHeuristicScore", "citationIssueCount", "bestMatchSource",
            "riskAssessment", "evidenceItem", "clarificationQuestion", "clarificationResponse", "facultyDecision",
            "decisionReason", "appealReason", "finalOutcome", "matchedPassages", "paraphraseMatches", "itemFindings");

    private static final java.util.Set<String> OPEN_STATES = java.util.Set.of("SUBMITTED", "ANALYSING", "ANALYSED");

    /** Which user tasks each role works on. Anything not listed for students or the board belongs to faculty. */
    private static final java.util.Set<String> STUDENT_TASKS = java.util.Set.of("Task_Clarify");
    private static final java.util.Set<String> BOARD_TASKS = java.util.Set.of("Task_ReviewItem", "Task_BoardDecision", "Task_AppealReview", "Task_EthicsBoard");

    static String roleFor(String elementId) {
        if (STUDENT_TASKS.contains(elementId)) return "STUDENT";
        if (BOARD_TASKS.contains(elementId)) return "BOARD";
        return "FACULTY";
    }

    private final CamundaClient client;
    private final CaseService cases;

    public TaskController(CamundaClient client, CaseService cases) {
        this.client = client;
        this.cases = cases;
    }

    /** Open user tasks; variable values are returned as JSON text (the browser parses them). */
    @GetMapping
    public List<Map<String, Object>> open(HttpServletRequest request) {
        SessionUser user = SessionUser.from(request);
        List<Map<String, Object>> out = new ArrayList<>();
        for (UserTask t : client.newUserTaskSearchRequest().filter(f -> f.state(UserTaskState.CREATED)).send().join().items()) {
            if (!roleFor(t.getElementId()).equals(user.role())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", String.valueOf(t.getUserTaskKey()));
            m.put("name", t.getName());
            m.put("elementId", t.getElementId());
            m.put("processId", t.getBpmnProcessId());
            m.put("processInstanceKey", String.valueOf(t.getProcessInstanceKey()));
            m.put("assignee", t.getAssignee());
            m.put("created", String.valueOf(t.getCreationDate()));
            Map<String, String> vars = new LinkedHashMap<>();
            for (Variable v : client.newUserTaskEffectiveVariableSearchRequest(t.getUserTaskKey()).send().join().items()) {
                if (SHOWN.contains(v.getName())) vars.put(v.getName(), v.getValue());
            }
            m.put("variables", vars);
            // hide tasks left over from earlier runs whose case is no longer in the database
            if (!cases.exists(String.valueOf(vars.get("documentId")).replace("\"", ""))) continue;
            if (user.isStudent() && !user.studentId().equalsIgnoreCase(String.valueOf(vars.get("studentId")).replace("\"", ""))) continue;
            out.add(m);
        }
        return out;
    }

    /** Body: {"actor": "Dr. Rao", "variables": {...form values...}}. Assigns the task to the actor, then completes it. */
    @PostMapping("/{key}/complete")
    public ResponseEntity<Map<String, Object>> complete(@PathVariable("key") long key, @RequestBody Map<String, Object> body,
                                                        HttpServletRequest request) {
        SessionUser user = SessionUser.from(request);
        String actor = user.displayName();          // recorded name comes from the login, not from the form
        @SuppressWarnings("unchecked")
        Map<String, Object> variables = body.get("variables") instanceof Map ? (Map<String, Object>) body.get("variables") : Map.of();
        UserTask task = client.newUserTaskGetRequest(key).send().join();
        if (!roleFor(task.getElementId()).equals(user.role())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("status", "ERROR", "reason", "This task belongs to another role."));
        }
        if (user.isStudent()) {
            String owner = null;
            for (Variable v : client.newUserTaskEffectiveVariableSearchRequest(key).send().join().items())
                if ("studentId".equals(v.getName())) owner = v.getValue().replace("\"", "");
            if (!user.studentId().equalsIgnoreCase(owner))
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("status", "ERROR", "reason", "This question was sent to another student."));
        }
        client.newAssignUserTaskCommand(key).assignee(actor).allowOverride(true).send().join();
        client.newCompleteUserTaskCommand(key).variables(variables).send().join();

        String caseId = null;
        for (Variable v : client.newUserTaskEffectiveVariableSearchRequest(key).send().join().items()) {
            if ("documentId".equals(v.getName())) caseId = v.getValue().replace("\"", "");
        }
        String action = null;
        for (String k : List.of("facultyDecision", "boardDecision", "itemFinding", "appealDecision", "clarificationResponse")) {
            if (variables.containsKey(k)) { action = k.equals("clarificationResponse") ? "CLARIFICATION_SENT" : String.valueOf(variables.get(k)); break; }
        }
        if (action == null) action = "COMPLETED";
        if (caseId != null) {
            final String cid = caseId;
            cases.review(cid, task.getName(), actor, action, String.valueOf(variables));
            // never move a case backwards: the process may already have recorded/closed it
            cases.update(cid, c -> {
                if (OPEN_STATES.contains(c.status)) c.status = "IN_REVIEW";
                // manual verification (analysis was down): the reviewer's own scores become the case scores
                if (variables.get("similarityScore") instanceof Number n) c.similarityScore = n.intValue();
                if (variables.get("aiHeuristicScore") instanceof Number n) c.aiHeuristicScore = n.intValue();
            });
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "COMPLETED");
        out.put("task", task.getName());
        return ResponseEntity.ok(out);
    }
}
