package edu.srmist.academicintegrity.cases;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EvidenceRecordRepository extends JpaRepository<EvidenceRecord, Long> {
    List<EvidenceRecord> findByCaseIdOrderByCreatedAtAsc(String caseId);
}
