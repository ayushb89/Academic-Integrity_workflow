package edu.srmist.academicintegrity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** Creates the demo accounts once (only if they do not exist yet). Students can also register themselves. */
@Component
public class DemoUsers implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoUsers.class);
    private final AppUserRepository users;

    public DemoUsers(AppUserRepository users) { this.users = users; }

    @Override
    public void run(ApplicationArguments args) {
        add("asha", "Student@123", "STUDENT", "Asha Rao", "SRM-2026-010", "CSE");
        add("rohan", "Student@123", "STUDENT", "Rohan Verma", "SRM-2026-005", "CSE");   // 1 prior offence on record
        add("neha", "Student@123", "STUDENT", "Neha Kapoor", "SRM-2026-006", "CSE");    // 2 prior offences on record
        add("meena", "Faculty@123", "FACULTY", "Dr. Meena Iyer", null, "CSE");
        add("krao", "Board@123", "BOARD", "Prof. K. Rao", null, "Academic Integrity Office");
    }

    private void add(String username, String password, String role, String name, String studentId, String dept) {
        String email = username + (studentId != null ? "@student.srmist.test" : "@srmist.test");
        AppUser existing = users.findById(username).orElse(null);
        if (existing != null) {
            if (existing.email == null) { existing.email = email; users.save(existing); }
            return;
        }
        AppUser u = new AppUser();
        u.username = username;
        u.passwordHash = PasswordHasher.hash(password);
        u.role = role;
        u.displayName = name;
        u.studentId = studentId;
        u.department = dept;
        u.email = email;
        u.createdAt = Instant.now();
        users.save(u);
        log.info("Demo account created: {} ({})", username, role);
    }
}
