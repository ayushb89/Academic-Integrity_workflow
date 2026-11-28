package edu.srmist.academicintegrity;

import io.camunda.client.annotation.Deployment;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@Deployment(resources = {
        // new process (pools/lanes, call activities, multi-instance) + its children
        "classpath:bpmn/academic_integrity_pipeline.bpmn",
        "classpath:bpmn/analysis_child.bpmn",
        "classpath:bpmn/notification_child.bpmn",
        // original process, kept as a fallback (set integrity.process-id: AIAcademicIntegrityProcess)
        "classpath:bpmn/ai_academic_integrity.bpmn",
        // decisions
        "classpath:bpmn/check_submission_validity.dmn",
        "classpath:bpmn/calculate_scores.dmn",
        "classpath:bpmn/assess_integrity_risk.dmn",
        "classpath:bpmn/determine_review_route.dmn",
        "classpath:bpmn/determine_escalation.dmn",
        "classpath:bpmn/determine_appeal_eligibility.dmn",
        // forms
        "classpath:bpmn/faculty-review.form",
        "classpath:bpmn/manual-check.form",
        "classpath:bpmn/faculty-decision.form",
        "classpath:bpmn/clarification.form",
        "classpath:bpmn/evidence-item.form",
        "classpath:bpmn/board-decision.form",
        "classpath:bpmn/appeal-review.form"
})
public class AcademicIntegrityApplication {
    public static void main(String[] args) {
        SpringApplication.run(AcademicIntegrityApplication.class, args);
    }
}
