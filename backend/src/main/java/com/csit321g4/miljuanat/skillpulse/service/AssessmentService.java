package com.csit321g4.miljuanat.skillpulse.service;

import com.csit321g4.miljuanat.skillpulse.dto.AssessmentDtos.*;
import com.csit321g4.miljuanat.skillpulse.entity.*;
import com.csit321g4.miljuanat.skillpulse.enums.AssessmentStatus;
import com.csit321g4.miljuanat.skillpulse.enums.Role;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.repository.*;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AssessmentService {
    private final AssessmentRepository assessments;
    private final SkillRepository skills;
    private final SubmissionRepository submissions;
    private final ClassroomRepository classrooms;
    private final EnrollmentRepository enrollments;
    private final AuditLogService auditLog;

    public AssessmentService(
            AssessmentRepository assessments,
            SkillRepository skills,
            SubmissionRepository submissions,
            ClassroomRepository classrooms,
            EnrollmentRepository enrollments,
            AuditLogService auditLog) {
        this.assessments = assessments;
        this.skills = skills;
        this.submissions = submissions;
        this.classrooms = classrooms;
        this.enrollments = enrollments;
        this.auditLog = auditLog;
    }

    public AssessmentResponse create(Instructor owner, CreateAssessmentRequest req) {
        if (req.classroomId() == null) {
            throw ApiException.badRequest("A class must be selected for every assessment");
        }
        Classroom classroom = classrooms.findById(req.classroomId())
                .orElseThrow(() -> ApiException.notFound("Class not found"));
        if (!classroom.getInstructor().getId().equals(owner.getId())) {
            throw ApiException.forbidden("You do not own this class");
        }
        Assessment a = new Assessment();
        a.setTitle(req.title().trim());
        a.setDescription(req.description());
        a.setDueAt(req.dueAt());
        a.setTimeLimitMinutes(req.timeLimitMinutes());
        a.setInstructor(owner);
        a.setClassroom(classroom);
        Assessment saved = assessments.save(a);
        auditLog.log("ASSESSMENT_CREATE", owner.getEmail(), "ASSESSMENT", "Created assessment: " + a.getTitle());
        return toResponse(saved, true, null);
    }

    @Transactional(readOnly = true)
    public List<AssessmentResponse> listMine(Instructor owner) {
        return assessments.findByInstructorIdOrderByCreatedAtDesc(owner.getId()).stream()
                .map(a -> toResponse(a, false, null)).toList();
    }

    /** Published assessments visible to this student (only for classes they are enrolled in). */
    @Transactional(readOnly = true)
    public List<AssessmentResponse> listAvailable(Student student) {
        Set<Long> enrolledClassIds = enrollments.findByStudentIdOrderByEnrolledAtDesc(student.getId()).stream()
                .map(e -> e.getClassroom().getId())
                .collect(Collectors.toSet());
        return assessments.findByStatusOrderByCreatedAtDesc(AssessmentStatus.PUBLISHED).stream()
                .filter(a -> a.getClassroom() != null && enrolledClassIds.contains(a.getClassroom().getId()))
                .map(a -> toResponse(a, false, submissions.existsByAssessmentIdAndStudentId(a.getId(), student.getId())))
                .toList();
    }

    /** Instructors (owner only) see answer keys; students see published assessments or closed ones they submitted, without keys. */
    @Transactional(readOnly = true)
    public AssessmentResponse get(User viewer, Long id) {
        Assessment a = find(id);
        if (viewer.getRole() == Role.STUDENT) {
            boolean submitted = submissions.existsByAssessmentIdAndStudentId(id, viewer.getId());
            if (a.getStatus() != AssessmentStatus.PUBLISHED
                    && !(a.getStatus() == AssessmentStatus.CLOSED && submitted)) {
                throw ApiException.notFound("Assessment not found");
            }
            if (!submitted) {
                if (a.getClassroom() == null) {
                    throw ApiException.forbidden("This assessment is not assigned to a class");
                }
                if (!enrollments.existsByClassroomIdAndStudentId(a.getClassroom().getId(), viewer.getId())) {
                    throw ApiException.forbidden("You must be enrolled in " + a.getClassroom().getName() + " to access this assessment");
                }
            }
            return toResponse(a, true, submitted);
        }
        requireOwner(viewer, a);
        return toResponse(a, true, null);
    }

    public AssessmentResponse addQuestion(Instructor owner, Long id, QuestionRequest req) {
        Assessment a = find(id);
        requireOwner(owner, a);
        if (a.getStatus() != AssessmentStatus.DRAFT) throw ApiException.conflict("Only draft assessments can be edited");

        Question q = new Question();
        q.setAssessment(a);
        applyQuestionRequest(q, req);
        a.getQuestions().add(q);
        return toResponse(assessments.save(a), true, null);
    }

    public AssessmentResponse updateQuestion(Instructor owner, Long id, Long questionId, QuestionRequest req) {
        Assessment a = find(id);
        requireOwner(owner, a);
        if (a.getStatus() != AssessmentStatus.DRAFT) throw ApiException.conflict("Only draft assessments can be edited");

        Question q = a.getQuestions().stream()
                .filter(existing -> existing.getId().equals(questionId))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("Question not found"));

        applyQuestionRequest(q, req);
        return toResponse(assessments.save(a), true, null);
    }

    private void applyQuestionRequest(Question q, QuestionRequest req) {
        if (req.text() == null || req.text().isBlank()) {
            throw ApiException.badRequest("Question text is required");
        }
        String type = req.questionType() == null || req.questionType().isBlank()
                ? "MULTIPLE_CHOICE"
                : req.questionType().trim().toUpperCase();
        if (!"MULTIPLE_CHOICE".equals(type) && !"SHORT_ANSWER".equals(type)) {
            throw ApiException.badRequest("Unsupported questionType: " + req.questionType());
        }

        q.setText(req.text().trim());
        q.setPoints(req.points() == null ? 1 : req.points());
        q.setQuestionType(type);

        if ("SHORT_ANSWER".equals(type)) {
            q.setOptions(List.of());
            q.setCorrectIndex(-1);
        } else {
            if (req.options() == null || req.options().size() < 2 || req.options().size() > 6) {
                throw ApiException.badRequest("Multiple-choice questions require between 2 and 6 options");
            }
            List<String> trimmedOptions = req.options().stream()
                    .map(opt -> opt == null ? "" : opt.trim())
                    .toList();
            if (trimmedOptions.stream().anyMatch(String::isEmpty)) {
                throw ApiException.badRequest("All options must be non-blank");
            }
            if (req.correctIndex() == null || req.correctIndex() < 0 || req.correctIndex() >= trimmedOptions.size()) {
                throw ApiException.badRequest("correctIndex is out of range");
            }
            q.setOptions(trimmedOptions);
            q.setCorrectIndex(req.correctIndex());
        }

        q.setSkill(skills.findById(req.skillId()).orElseThrow(() -> ApiException.notFound("Skill not found")));
    }

    public AssessmentResponse removeQuestion(Instructor owner, Long id, Long questionId) {
        Assessment a = find(id);
        requireOwner(owner, a);
        if (a.getStatus() != AssessmentStatus.DRAFT) throw ApiException.conflict("Only draft assessments can be edited");
        if (!a.getQuestions().removeIf(q -> q.getId().equals(questionId))) throw ApiException.notFound("Question not found");
        return toResponse(assessments.save(a), true, null);
    }

    public AssessmentResponse setStatus(Instructor owner, Long id, AssessmentStatus status) {
        Assessment a = find(id);
        requireOwner(owner, a);
        if (status == AssessmentStatus.DRAFT && a.getStatus() != AssessmentStatus.DRAFT) {
            throw ApiException.conflict("An assessment cannot go back to draft");
        }
        if (status == AssessmentStatus.PUBLISHED && a.getQuestions().isEmpty()) {
            throw ApiException.badRequest("Add at least one question before publishing");
        }
        a.setStatus(status);
        auditLog.log("ASSESSMENT_STATUS", owner.getEmail(), "ASSESSMENT", "Assessment #" + id + " changed status to " + status);
        return toResponse(assessments.save(a), true, null);
    }

    public void delete(Instructor owner, Long id) {
        Assessment a = find(id);
        requireOwner(owner, a);
        if (a.getStatus() != AssessmentStatus.DRAFT) throw ApiException.conflict("Only draft assessments can be deleted");
        assessments.delete(a);
        auditLog.log("ASSESSMENT_DELETE", owner.getEmail(), "ASSESSMENT", "Deleted assessment #" + id);
    }

    private Assessment find(Long id) {
        return assessments.findById(id).orElseThrow(() -> ApiException.notFound("Assessment not found"));
    }

    private void requireOwner(User viewer, Assessment a) {
        if (viewer.getRole() != Role.INSTRUCTOR || !a.getInstructor().getId().equals(viewer.getId())) {
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "You do not own this assessment");
        }
    }

    private AssessmentResponse toResponse(Assessment a, boolean withQuestions, Boolean submitted) {
        boolean showKey = submitted == null; // instructor view
        List<QuestionResponse> qs = withQuestions
                ? a.getQuestions().stream().map(q -> new QuestionResponse(q.getId(), q.getText(), List.copyOf(q.getOptions()),
                        showKey ? q.getCorrectIndex() : null, q.getPoints(), q.getSkill().getId(), q.getSkill().getName(), q.getQuestionType())).toList()
                : null;
        Long classroomId = a.getClassroom() != null ? a.getClassroom().getId() : null;
        String classroomName = a.getClassroom() != null ? a.getClassroom().getName() : null;
        return new AssessmentResponse(a.getId(), a.getTitle(), a.getDescription(), a.getStatus(), a.getDueAt(),
                a.getTimeLimitMinutes(), a.getInstructor().getFullName(), a.getQuestions().size(), submitted, qs,
                classroomId, classroomName);
    }
}
