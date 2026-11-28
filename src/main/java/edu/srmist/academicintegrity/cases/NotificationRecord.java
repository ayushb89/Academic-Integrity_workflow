package edu.srmist.academicintegrity.cases;

import jakarta.persistence.*;
import java.time.Instant;

/** Table notification_record. Public fields keep the demo code short; JPA and JSON both read them directly. */
@Entity
@Table(name = "notification_record")
public class NotificationRecord {
    @Id public String id;
    public String caseId;
    public String recipient;
    public String notificationType;
    @Column(length = 500) public String subject;
    @Column(length = 4000) public String body;
    public String channel;
    public String status;
    public Instant createdAt;
}
