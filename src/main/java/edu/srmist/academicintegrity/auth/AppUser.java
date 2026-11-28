package edu.srmist.academicintegrity.auth;

import jakarta.persistence.*;
import java.time.Instant;

/** Table app_user. Passwords are stored only as salted PBKDF2 hashes. */
@Entity
@Table(name = "app_user")
public class AppUser {
    @Id public String username;
    @Column(nullable = false) public String passwordHash;
    @Column(nullable = false) public String role;        // STUDENT, FACULTY, BOARD
    @Column(nullable = false) public String displayName;
    public String studentId;                              // only for students
    public String department;
    public String email;
    public Instant createdAt;
}
