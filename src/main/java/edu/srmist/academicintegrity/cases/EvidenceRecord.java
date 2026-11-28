package edu.srmist.academicintegrity.cases;

import jakarta.persistence.*;
import java.time.Instant;

/** Table evidence_record. Public fields keep the demo code short; JPA and JSON both read them directly. */
@Entity
@Table(name = "evidence_record")
public class EvidenceRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String caseId;
    @Column(length = 500) public String sourceName;
    public String sourceKind;
    public Integer matchedWindows;
    public Integer matchedTokens;
    public Integer paraphraseSentences;
    public Instant createdAt;
}
