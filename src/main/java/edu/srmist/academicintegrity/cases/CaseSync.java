package edu.srmist.academicintegrity.cases;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.search.enums.UserTaskState;
import io.camunda.client.api.search.response.Variable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * While a case is still running, its DMN results live in Camunda. This copies the current scores, risk level and
 * route into the case table, and marks the case IN_REVIEW once a person has a task for it. At most once per 5 s per case.
 */
@Component
public class CaseSync {
    private static final Logger log = LoggerFactory.getLogger(CaseSync.class);
    private static final Set<String> RUNNING = Set.of("SUBMITTED", "ANALYSING", "ANALYSED", "IN_REVIEW", "APPEALED");
    private static final Pattern RISK = Pattern.compile("\"riskLevel\"\\s*:\\s*\"([A-Z]+)\"");

    private final CamundaClient client;
    private final CaseService cases;
    private final Map<String, Long> lastSync = new ConcurrentHashMap<>();

    public CaseSync(CamundaClient client, CaseService cases) {
        this.client = client;
        this.cases = cases;
    }

    public void refresh(IntegrityCase c) {
        if (c == null || c.processInstanceKey == null || !RUNNING.contains(c.status)) return;
        long now = System.currentTimeMillis();
        Long last = lastSync.get(c.id);
        if (last != null && now - last < 5000) return;
        lastSync.put(c.id, now);
        try {
            long key = c.processInstanceKey;
            Integer sim = null, para = null, ai = null;
            String risk = null, route = null;
            for (Variable v : client.newVariableSearchRequest().filter(f -> f.processInstanceKey(key).scopeKey(key)).send().join().items()) {
                String val = v.getValue();
                switch (v.getName()) {
                    case "similarityScore" -> sim = number(val);
                    case "paraphraseScore" -> para = number(val);
                    case "aiHeuristicScore" -> ai = number(val);
                    case "riskAssessment" -> { Matcher m = RISK.matcher(val == null ? "" : val); if (m.find()) risk = m.group(1); }
                    case "reviewRoute" -> route = val == null ? null : val.replace("\"", "");
                    default -> { }
                }
            }
            boolean withPerson = !client.newUserTaskSearchRequest()
                    .filter(f -> f.processInstanceKey(key).state(UserTaskState.CREATED)).send().join().items().isEmpty();
            final Integer fs = sim, fp = para, fa = ai;
            final String fr = risk, fro = route;
            cases.update(c.id, x -> {
                if (fs != null) x.similarityScore = fs;
                if (fp != null) x.paraphraseScore = fp;
                if (fa != null) x.aiHeuristicScore = fa;
                if (fr != null) x.riskLevel = fr;
                if (fro != null && fro.length() < 40) x.reviewRoute = fro;
                if (withPerson && Set.of("SUBMITTED", "ANALYSING", "ANALYSED").contains(x.status)) x.status = "IN_REVIEW";
            });
        } catch (RuntimeException e) {
            log.debug("[case-sync] {} not refreshed: {}", c.id, e.getMessage());
        }
    }

    private static Integer number(String json) {
        try { return json == null ? null : (int) Math.round(Double.parseDouble(json)); } catch (NumberFormatException e) { return null; }
    }
}
