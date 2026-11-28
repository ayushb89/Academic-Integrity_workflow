package edu.srmist.academicintegrity.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;

/** What the server keeps in the HTTP session after login. The browser only holds the session cookie. */
public record SessionUser(String username, String role, String displayName, String studentId) implements Serializable {
    public static final String KEY = "integrity.user";

    public boolean isStudent() { return "STUDENT".equals(role); }
    public boolean isStaff() { return "FACULTY".equals(role) || "BOARD".equals(role); }

    public static SessionUser of(AppUser u) { return new SessionUser(u.username, u.role, u.displayName, u.studentId); }

    public static SessionUser from(HttpServletRequest request) {
        HttpSession s = request.getSession(false);
        return s == null ? null : (SessionUser) s.getAttribute(KEY);
    }
}
