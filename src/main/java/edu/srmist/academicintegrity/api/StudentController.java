package edu.srmist.academicintegrity.api;

import edu.srmist.academicintegrity.cases.StudentHistory;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Staff only (AuthInterceptor): a student's earlier submissions and how many count as earlier offences. */
@RestController
@RequestMapping("/api/v1/students")
public class StudentController {
    private final StudentHistory history;

    public StudentController(StudentHistory history) { this.history = history; }

    @GetMapping("/{studentId}/history")
    public Map<String, Object> history(@PathVariable("studentId") String studentId,
                                       @RequestParam(value = "exclude", required = false) String exclude) {
        return history.summary(studentId, exclude);
    }
}
