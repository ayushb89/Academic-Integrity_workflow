package edu.srmist.academicintegrity.api;

import edu.srmist.academicintegrity.auth.SessionUser;
import edu.srmist.academicintegrity.cases.NotificationRecord;
import edu.srmist.academicintegrity.cases.NotificationRecordRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * In-portal inbox for the messages the notification child process sends (no e-mail server is configured,
 * so the portal is the delivery channel). Students see messages addressed to them; faculty see reviewer
 * reminders; the board sees dean escalations.
 */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationRecordRepository notifications;

    public NotificationController(NotificationRecordRepository notifications) { this.notifications = notifications; }

    @GetMapping
    public List<NotificationRecord> mine(HttpServletRequest request) {
        SessionUser u = SessionUser.from(request);
        return switch (u.role()) {
            case "STUDENT" -> notifications.findTop50ByRecipientOrderByCreatedAtDesc("student " + u.studentId());
            case "FACULTY" -> notifications.findTop50ByNotificationTypeInOrderByCreatedAtDesc(List.of("FACULTY_REMINDER"));
            default -> notifications.findTop50ByNotificationTypeInOrderByCreatedAtDesc(List.of("DEAN_ESCALATION"));
        };
    }
}
