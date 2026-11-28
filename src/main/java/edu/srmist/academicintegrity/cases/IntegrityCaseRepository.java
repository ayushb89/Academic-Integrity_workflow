package edu.srmist.academicintegrity.cases;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface IntegrityCaseRepository extends JpaRepository<IntegrityCase, String> {
    List<IntegrityCase> findAllByOrderByCreatedAtDesc();
    List<IntegrityCase> findByStudentIdOrderByCreatedAtDesc(String studentId);
}
