package edu.srmist.academicintegrity.cases;

import jakarta.persistence.*;
import java.time.Instant;

/** Table integrity_case. Public fields keep the demo code short; JPA and JSON both read them directly. */
@Entity
@Table(name = "integrity_case")
public class IntegrityCase {
    @Id public String id;            // = documentId
    public String studentId;
    public String studentName;
    public String courseCode;
    public String fileName;
    public String sha256;
    public String processId;
    public Long processInstanceKey;
    public String status;            // SUBMITTED, ANALYSING, IN_REVIEW, RECORDED, REJECTED, APPEALED, CLOSED
    public String riskLevel;
    public Integer similarityScore;
    public Integer paraphraseScore;
    public Integer aiHeuristicScore;
    public String reviewRoute;
    public String finalOutcome;
    @Column(length = 4000) public String declaredReferences;
    public Instant createdAt;
    public Instant updatedAt;
}
