package edu.srmist.academicintegrity.cases;

import edu.srmist.academicintegrity.store.StoredDocument;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** All database writes go through here so every change also leaves an audit row. */
@Service
public class CaseService {

    private final IntegrityCaseRepository cases;
    private final CaseAuditRepository audits;
    private final EvidenceRecordRepository evidence;
    private final ReviewActionRepository reviews;
    private final NotificationRecordRepository notifications;

    public CaseService(IntegrityCaseRepository cases, CaseAuditRepository audits, EvidenceRecordRepository evidence,
                       ReviewActionRepository reviews, NotificationRecordRepository notifications) {
        this.cases = cases;
        this.audits = audits;
        this.evidence = evidence;
        this.reviews = reviews;
        this.notifications = notifications;
    }

    @Transactional
    public IntegrityCase create(StoredDocument doc, String processId, List<String> declaredReferences) {
        IntegrityCase c = new IntegrityCase();
        c.id = doc.getId();
        c.studentId = doc.getStudentId();
        c.studentName = doc.getStudentName();
        c.courseCode = doc.getCourseCode();
        c.fileName = doc.getFileName();
        c.sha256 = doc.getSha256();
        c.processId = processId;
        c.status = "SUBMITTED";
        c.declaredReferences = declaredReferences == null ? null : String.join("\n", declaredReferences);
        c.createdAt = Instant.now();
        c.updatedAt = c.createdAt;
        cases.save(c);
        audit(c.id, "CASE_SUBMITTED", c.studentId, "file " + c.fileName + " (sha256 " + c.sha256 + ")");
        return c;
    }

    @Transactional
    public void update(String caseId, Consumer<IntegrityCase> change) {
        cases.findById(caseId).ifPresent(c -> {
            change.accept(c);
            c.updatedAt = Instant.now();
            cases.save(c);
        });
    }

    @Transactional
    public void audit(String caseId, String type, String actor, String detail) {
        CaseAudit a = new CaseAudit();
        a.caseId = caseId;
        a.eventType = type;
        a.actor = actor;
        a.detail = detail != null && detail.length() > 3990 ? detail.substring(0, 3990) : detail;
        a.createdAt = Instant.now();
        audits.save(a);
    }

    @Transactional
    public void evidence(String caseId, String source, String kind, int windows, int tokens, int paraphrased) {
        EvidenceRecord e = new EvidenceRecord();
        e.caseId = caseId;
        e.sourceName = source;
        e.sourceKind = kind;
        e.matchedWindows = windows;
        e.matchedTokens = tokens;
        e.paraphraseSentences = paraphrased;
        e.createdAt = Instant.now();
        evidence.save(e);
    }

    @Transactional
    public void review(String caseId, String taskName, String actor, String action, String notes) {
        ReviewAction r = new ReviewAction();
        r.caseId = caseId;
        r.taskName = taskName;
        r.actor = actor;
        r.action = action;
        r.notes = notes != null && notes.length() > 3990 ? notes.substring(0, 3990) : notes;
        r.createdAt = Instant.now();
        reviews.save(r);
        audit(caseId, "REVIEW_" + (action == null ? "ACTION" : action), actor, taskName + (notes == null ? "" : ": " + notes));
    }

    @Transactional
    public String notification(String caseId, String recipient, String type, String subject, String body) {
        NotificationRecord n = new NotificationRecord();
        n.id = "NTF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        n.caseId = caseId;
        n.recipient = recipient;
        n.notificationType = type;
        n.subject = subject;
        n.body = body;
        n.channel = "PORTAL";  // no SMTP server configured: delivered to the recipient's inbox in the portal
        n.status = "RECORDED";
        n.createdAt = Instant.now();
        notifications.save(n);
        audit(caseId, "NOTIFICATION_" + type, "system", subject);
        return n.id;
    }

    public boolean exists(String caseId) {
        return caseId != null && cases.existsById(caseId);
    }

    public List<IntegrityCase> all(String studentId) {
        return studentId == null || studentId.isBlank() ? cases.findAllByOrderByCreatedAtDesc()
                : cases.findByStudentIdOrderByCreatedAtDesc(studentId);
    }

    public Map<String, Object> details(String caseId) {
        IntegrityCase c = cases.findById(caseId).orElse(null);
        if (c == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("case", c);
        m.put("timeline", audits.findByCaseIdOrderByCreatedAtAsc(caseId));
        m.put("evidence", evidence.findByCaseIdOrderByCreatedAtAsc(caseId));
        m.put("reviews", reviews.findByCaseIdOrderByCreatedAtAsc(caseId));
        m.put("notifications", notifications.findByCaseIdOrderByCreatedAtAsc(caseId));
        return m;
    }
}
