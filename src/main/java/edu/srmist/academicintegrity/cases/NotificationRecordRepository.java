package edu.srmist.academicintegrity.cases;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationRecordRepository extends JpaRepository<NotificationRecord, String> {
    List<NotificationRecord> findByCaseIdOrderByCreatedAtAsc(String caseId);
    List<NotificationRecord> findTop50ByRecipientOrderByCreatedAtDesc(String recipient);
    List<NotificationRecord> findTop50ByNotificationTypeInOrderByCreatedAtDesc(List<String> types);
}
