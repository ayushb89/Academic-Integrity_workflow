package edu.srmist.academicintegrity.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Login, logout, current user and student self-registration. Session cookie based (HttpOnly JSESSIONID). */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private static final Pattern USERNAME = Pattern.compile("[a-zA-Z0-9._-]{3,30}");
    private static final Pattern STUDENT_ID = Pattern.compile("[A-Za-z0-9-]{4,20}");
    private final AppUserRepository users;

    public AuthController(AppUserRepository users) { this.users = users; }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, String> body, HttpServletRequest request) {
        String username = body.getOrDefault("username", "").trim().toLowerCase();
        String password = body.getOrDefault("password", "");
        AppUser u = users.findById(username).orElse(null);
        if (u == null || !PasswordHasher.matches(password, u.passwordHash)) {
            return error(HttpStatus.UNAUTHORIZED, "That username and password don't match. Check both and try again.");
        }
        String expectedRole = body.get("role");
        if (expectedRole != null && !expectedRole.isBlank() && !expectedRole.equalsIgnoreCase(u.role)) {
            return error(HttpStatus.UNAUTHORIZED, "This account is a " + u.role.toLowerCase() + " account. Choose the " + u.role.toLowerCase() + " tab to sign in.");
        }
        HttpSession old = request.getSession(false);
        if (old != null) old.invalidate();                       // new session id on login (no session fixation)
        request.getSession(true).setAttribute(SessionUser.KEY, SessionUser.of(u));
        return ResponseEntity.ok(view(SessionUser.of(u)));
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody Map<String, String> body, HttpServletRequest request) {
        String username = body.getOrDefault("username", "").trim().toLowerCase();
        String password = body.getOrDefault("password", "");
        String name = body.getOrDefault("name", "").trim();
        String studentId = body.getOrDefault("studentId", "").trim().toUpperCase();
        if (!USERNAME.matcher(username).matches()) return error(HttpStatus.BAD_REQUEST, "Usernames are 3 to 30 letters, digits, dots, dashes or underscores.");
        if (name.length() < 2) return error(HttpStatus.BAD_REQUEST, "Enter your full name.");
        if (!STUDENT_ID.matcher(studentId).matches()) return error(HttpStatus.BAD_REQUEST, "Enter your register number, for example SRM-2026-021.");
        if (password.length() < 8) return error(HttpStatus.BAD_REQUEST, "Use at least 8 characters for your password.");
        if (users.existsById(username)) return error(HttpStatus.CONFLICT, "That username is taken. Choose another.");
        if (users.findByStudentIdIgnoreCase(studentId).isPresent()) return error(HttpStatus.CONFLICT, "An account already exists for register number " + studentId + ".");
        AppUser u = new AppUser();
        u.username = username;
        u.passwordHash = PasswordHasher.hash(password);
        u.role = "STUDENT";
        u.displayName = name;
        u.studentId = studentId;
        String email = body.getOrDefault("email", "").trim();
        u.email = email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+") ? email : username + "@student.srmist.test";
        u.createdAt = Instant.now();
        users.save(u);
        HttpSession old = request.getSession(false);
        if (old != null) old.invalidate();
        request.getSession(true).setAttribute(SessionUser.KEY, SessionUser.of(u));
        return ResponseEntity.ok(view(SessionUser.of(u)));
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(HttpServletRequest request) {
        SessionUser u = SessionUser.from(request);
        return u == null ? error(HttpStatus.UNAUTHORIZED, "Not signed in.") : ResponseEntity.ok(view(u));
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        HttpSession s = request.getSession(false);
        if (s != null) s.invalidate();
        return Map.of("status", "SIGNED_OUT");
    }

    private static Map<String, Object> view(SessionUser u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("username", u.username());
        m.put("role", u.role());
        m.put("displayName", u.displayName());
        m.put("studentId", u.studentId());
        return m;
    }

    private static ResponseEntity<Map<String, Object>> error(HttpStatus status, String reason) {
        return ResponseEntity.status(status).body(Map.of("status", "ERROR", "reason", reason));
    }
}
