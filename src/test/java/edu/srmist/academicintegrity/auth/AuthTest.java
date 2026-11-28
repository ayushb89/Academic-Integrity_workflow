package edu.srmist.academicintegrity.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AuthTest {

    @Test
    void passwordsAreSaltedAndVerified() {
        String a = PasswordHasher.hash("Student@123");
        String b = PasswordHasher.hash("Student@123");
        assertNotEquals(a, b, "each hash uses its own salt");
        assertFalse(a.contains("Student@123"));
        assertTrue(PasswordHasher.matches("Student@123", a));
        assertFalse(PasswordHasher.matches("student@123", a));
        assertFalse(PasswordHasher.matches("Student@123", "garbage"));
    }

    @Test
    void studentRouteRulesMatchOneSegmentPerStar() {
        assertTrue(AuthInterceptor.matches("GET /api/v1/cases/*", "GET /api/v1/cases/DOC-1"));
        assertFalse(AuthInterceptor.matches("GET /api/v1/cases/*", "GET /api/v1/cases/DOC-1/appeal"));
        assertTrue(AuthInterceptor.matches("POST /api/v1/cases/*/appeal", "POST /api/v1/cases/DOC-1/appeal"));
        assertFalse(AuthInterceptor.matches("GET /api/v1/cases", "POST /api/v1/cases"));
        assertFalse(AuthInterceptor.matches("GET /api/v1/tasks", "GET /api/v1/pool"));
    }
}
