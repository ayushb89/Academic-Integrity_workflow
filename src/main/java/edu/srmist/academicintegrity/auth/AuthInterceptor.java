package edu.srmist.academicintegrity.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.List;

/**
 * Every /api/v1 call needs a signed-in user, except login/registration and the public status line.
 * Students may only use the student endpoints; ownership of a case is checked again inside the controllers.
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final List<String> STUDENT_ALLOWED = List.of(
            "POST /api/v1/submit-file", "POST /api/v1/analyze", "GET /api/v1/cases", "GET /api/v1/cases/*",
            "POST /api/v1/cases/*/appeal", "GET /api/v1/documents/*/report", "GET /api/v1/tasks",
            "POST /api/v1/tasks/*/complete", "GET /api/v1/system/status", "GET /api/v1/notifications");
    private static final List<String> STAFF_BLOCKED = List.of("POST /api/v1/submit-file");

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        String path = req.getRequestURI();
        String call = req.getMethod() + " " + path;
        if ("OPTIONS".equals(req.getMethod()) || path.startsWith("/api/v1/auth/") || call.equals("GET /api/v1/system/status")) return true;
        SessionUser u = SessionUser.from(req);
        if (u == null) return deny(res, 401, "Please sign in first.");
        if (u.isStudent() && STUDENT_ALLOWED.stream().noneMatch(p -> matches(p, call))) return deny(res, 403, "Students can't open this page.");
        if (u.isStaff() && STAFF_BLOCKED.stream().anyMatch(p -> matches(p, call))) return deny(res, 403, "Only students submit assignments.");
        return true;
    }

    /** "GET /api/v1/cases/*" matches exactly one path segment per star. */
    static boolean matches(String pattern, String call) {
        String[] a = pattern.split("[ /]"), b = call.split("[ /]");
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) if (!a[i].equals("*") && !a[i].equals(b[i])) return false;
        return true;
    }

    private static boolean deny(HttpServletResponse res, int status, String reason) throws Exception {
        res.setStatus(status);
        res.setContentType("application/json");
        res.getWriter().write("{\"status\":\"ERROR\",\"reason\":\"" + reason + "\"}");
        return false;
    }
}
