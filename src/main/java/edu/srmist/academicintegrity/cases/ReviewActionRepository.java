package edu.srmist.academicintegrity.cases;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReviewActionRepository extends JpaRepository<ReviewAction, Long> {
    List<ReviewAction> findByCaseIdOrderByCreatedAtAsc(String caseId);
}
