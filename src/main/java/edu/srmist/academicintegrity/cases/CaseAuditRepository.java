package edu.srmist.academicintegrity.cases;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CaseAuditRepository extends JpaRepository<CaseAudit, Long> {
    List<CaseAudit> findByCaseIdOrderByCreatedAtAsc(String caseId);
    long countByEventType(String eventType);
    boolean existsByCaseIdAndEventType(String caseId, String eventType);
}
