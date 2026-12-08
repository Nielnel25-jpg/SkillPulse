package com.csit321g4.miljuanat.skillpulse.controller;

import com.csit321g4.miljuanat.skillpulse.dto.AssessmentDtos.*;
import com.csit321g4.miljuanat.skillpulse.entity.*;
import com.csit321g4.miljuanat.skillpulse.enums.Role;
import com.csit321g4.miljuanat.skillpulse.service.AuthGuard;
import com.csit321g4.miljuanat.skillpulse.service.SubmissionService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Student submissions/mastery, recommendations, trends, and instructor analytics. */
@RestController
@RequestMapping("/api")
public class PerformanceController {
    private static final String AUTH = "Authorization";
    private final SubmissionService service;
    private final AuthGuard guard;

    public PerformanceController(SubmissionService service, AuthGuard guard) {
        this.service = service;
        this.guard = guard;
    }

    @PostMapping("/assessments/{id}/submit")
    @ResponseStatus(HttpStatus.CREATED)
    public SubmissionResponse submit(@RequestHeader(value = AUTH, required = false) String auth,
                                     @PathVariable Long id, @Valid @RequestBody SubmitRequest req) {
        return service.submit((Student) guard.require(auth, Role.STUDENT), id, req);
    }

    @GetMapping("/student/submissions")
    public List<SubmissionResponse> history(@RequestHeader(value = AUTH, required = false) String auth) {
        return service.history((Student) guard.require(auth, Role.STUDENT));
    }

    @GetMapping("/student/submissions/assessment/{assessmentId}")
    public SubmissionResponse result(@RequestHeader(value = AUTH, required = false) String auth,
                                     @PathVariable Long assessmentId) {
        return service.result((Student) guard.require(auth, Role.STUDENT), assessmentId);
    }

    @GetMapping("/student/mastery")
    public List<SkillMasteryResponse> mastery(@RequestHeader(value = AUTH, required = false) String auth) {
        return service.studentMastery((Student) guard.require(auth, Role.STUDENT));
    }

    @GetMapping("/student/recommendations")
    public List<RecommendationResponse> recommendations(@RequestHeader(value = AUTH, required = false) String auth) {
        return service.recommendations((Student) guard.require(auth, Role.STUDENT));
    }

    @GetMapping("/student/trends")
    public List<TrendItem> trends(@RequestHeader(value = AUTH, required = false) String auth) {
        return service.trends((Student) guard.require(auth, Role.STUDENT));
    }

    @GetMapping("/student/comparison")
    public List<SkillComparisonItem> comparison(@RequestHeader(value = AUTH, required = false) String auth) {
        return service.classComparison((Student) guard.require(auth, Role.STUDENT));
    }

    @GetMapping(value = "/student/export/mastery.csv", produces = "text/csv")
    public ResponseEntity<String> exportStudentMastery(@RequestHeader(value = AUTH, required = false) String auth) {
        Student s = (Student) guard.require(auth, Role.STUDENT);
        List<SkillMasteryResponse> items = service.studentMastery(s);
        StringBuilder sb = new StringBuilder("Topic / Skill,Points Earned,Points Possible,Mastery %,Proficiency Level\n");
        for (SkillMasteryResponse m : items) {
            sb.append(csvCell(m.skillName())).append(",")
              .append(m.earned()).append(",")
              .append(m.possible()).append(",")
              .append(m.percent()).append("%,")
              .append(m.level()).append("\n");
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"my-mastery-report.csv\"")
                .body(sb.toString());
    }

    @GetMapping("/instructor/analytics")
    public ClassAnalytics analytics(@RequestHeader(value = AUTH, required = false) String auth,
                                    @RequestParam(required = false) Double threshold) {
        return service.analytics((Instructor) guard.require(auth, Role.INSTRUCTOR), threshold);
    }

    @GetMapping("/instructor/student/{studentId}")
    public StudentDrilldown studentDrilldown(@RequestHeader(value = AUTH, required = false) String auth,
                                            @PathVariable Long studentId) {
        return service.studentDrilldown((Instructor) guard.require(auth, Role.INSTRUCTOR), studentId);
    }

    @PostMapping("/instructor/answers/{answerId}/feedback")
    public SubmissionResponse gradeAnswer(@RequestHeader(value = AUTH, required = false) String auth,
                                          @PathVariable Long answerId,
                                          @Valid @RequestBody GradeAnswerRequest req) {
        return service.gradeAnswer((Instructor) guard.require(auth, Role.INSTRUCTOR), answerId, req);
    }

    @GetMapping(value = "/instructor/export/analytics.csv", produces = "text/csv")
    public ResponseEntity<String> exportClassAnalytics(@RequestHeader(value = AUTH, required = false) String auth,
                                                       @RequestParam(required = false) Double threshold) {
        Instructor inst = (Instructor) guard.require(auth, Role.INSTRUCTOR);
        ClassAnalytics ca = service.analytics(inst, threshold);
        StringBuilder sb = new StringBuilder("Student Name,Points Earned,Points Possible,Accuracy %,At Risk\n");
        for (StudentSummary s : ca.students()) {
            sb.append(csvCell(s.fullName())).append(",")
              .append(s.earned()).append(",")
              .append(s.possible()).append(",")
              .append(s.percent()).append("%,")
              .append(s.atRisk() ? "YES" : "NO").append("\n");
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"class-performance-report.csv\"")
                .body(sb.toString());
    }

    private static String csvCell(String value) {
        String raw = value == null ? "" : value;
        if (!raw.isEmpty()) {
            char first = raw.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@') {
                raw = "'" + raw;
            }
        }
        return "\"" + raw.replace("\"", "\"\"") + "\"";
    }
}
