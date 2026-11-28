package edu.srmist.academicintegrity.cases;

import jakarta.persistence.*;
import java.time.Instant;

/** Table review_action. Public fields keep the demo code short; JPA and JSON both read them directly. */
@Entity
@Table(name = "review_action")
public class ReviewAction {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String caseId;
    public String taskName;
    public String actor;
    public String action;
    @Column(length = 4000) public String notes;
    public Instant createdAt;
}
