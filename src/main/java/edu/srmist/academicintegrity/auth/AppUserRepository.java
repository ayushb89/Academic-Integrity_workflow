package edu.srmist.academicintegrity.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, String> {
    Optional<AppUser> findByStudentIdIgnoreCase(String studentId);
    java.util.List<AppUser> findByRole(String role);
}
