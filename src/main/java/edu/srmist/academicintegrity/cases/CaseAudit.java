package edu.srmist.academicintegrity.cases;

import jakarta.persistence.*;
import java.time.Instant;

/** Table case_audit. Public fields keep the demo code short; JPA and JSON both read them directly. */
@Entity
@Table(name = "case_audit")
public class CaseAudit {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String caseId;
    public String eventType;
    public String actor;
    @Column(length = 4000) public String detail;
    public Instant createdAt;
}
