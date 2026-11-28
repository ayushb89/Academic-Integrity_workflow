package edu.srmist.academicintegrity.system;

import edu.srmist.academicintegrity.auth.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/system")
public class SystemController {
    private final SystemSettings settings;

    public SystemController(SystemSettings settings) { this.settings = settings; }

    /** Public: lets the landing page and the upload page say whether automatic checking is available. */
    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("analysisService", settings.analysisOutage() ? "DOWN" : "UP");
        m.put("changedBy", settings.changedBy());
        m.put("changedAt", settings.changedAt().toString());
        return m;
    }

    /** Staff only (enforced by AuthInterceptor): {"down": true} simulates the analysis outage. */
    @PostMapping("/outage")
    public Map<String, Object> outage(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        SessionUser u = SessionUser.from(request);
        settings.setAnalysisOutage(Boolean.TRUE.equals(body.get("down")), u.displayName());
        return status();
    }
}
