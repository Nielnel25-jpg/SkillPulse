package com.csit321g4.miljuanat.skillpulse.service;

import com.csit321g4.miljuanat.skillpulse.dto.AssessmentDtos.*;
import com.csit321g4.miljuanat.skillpulse.dto.ClassroomDtos.ClassroomResponse;
import com.csit321g4.miljuanat.skillpulse.dto.ClassroomDtos.StudentClassDashboardResponse;
import com.csit321g4.miljuanat.skillpulse.entity.*;
import com.csit321g4.miljuanat.skillpulse.enums.AssessmentStatus;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.repository.*;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SubmissionService {

    private final AssessmentRepository assessments;
    private final SubmissionRepository submissions;
    private final AnswerRepository answers;
    private final CompetencyMasteryRepository masteryRepo;
    private final SkillRepository skillRepo;
    private final StudentRepository studentRepo;
    private final ClassroomRepository classrooms;
    private final EnrollmentRepository enrollments;
    private final AuditLogService auditLog;
    private final SystemSettingService systemSettings;

    public SubmissionService(
            AssessmentRepository assessments,
            SubmissionRepository submissions,
            AnswerRepository answers,
            CompetencyMasteryRepository masteryRepo,
            SkillRepository skillRepo,
            StudentRepository studentRepo,
            ClassroomRepository classrooms,
            EnrollmentRepository enrollments,
            AuditLogService auditLog,
            SystemSettingService systemSettings) {
        this.assessments = assessments;
        this.submissions = submissions;
        this.answers = answers;
        this.masteryRepo = masteryRepo;
        this.skillRepo = skillRepo;
        this.studentRepo = studentRepo;
        this.classrooms = classrooms;
        this.enrollments = enrollments;
        this.auditLog = auditLog;
        this.systemSettings = systemSettings;
    }

    /** Auto-grades multiple-choice questions and stores short-answer responses for instructor grading. */
    public SubmissionResponse submit(Student student, Long assessmentId, SubmitRequest req) {
        Assessment a = assessments.findById(assessmentId).orElseThrow(() -> ApiException.notFound("Assessment not found"));
        if (a.getStatus() != AssessmentStatus.PUBLISHED) throw ApiException.conflict("This assessment is not open");
        if (a.getClassroom() == null) {
            throw ApiException.forbidden("This assessment is not assigned to a class");
        }
        if (!enrollments.existsByClassroomIdAndStudentId(a.getClassroom().getId(), student.getId())) {
            throw ApiException.forbidden("You must be enrolled in " + a.getClassroom().getName() + " to submit this assessment");
        }
        if (a.getDueAt() != null && Instant.now().isAfter(a.getDueAt())) throw ApiException.conflict("The due date has passed");
        if (submissions.existsByAssessmentIdAndStudentId(assessmentId, student.getId())) {
            throw ApiException.conflict("You have already submitted this assessment");
        }
        Map<Long, AnswerItem> picked = new HashMap<>();
        for (AnswerItem item : req.answers()) {
            if (item == null || item.questionId() == null) {
                throw ApiException.badRequest("Each answer must specify a questionId");
            }
            picked.put(item.questionId(), item);
        }
        for (Long qid : picked.keySet()) {
            if (a.getQuestions().stream().noneMatch(q -> q.getId().equals(qid))) {
                throw ApiException.badRequest("Question " + qid + " does not belong to this assessment");
            }
        }

        Submission sub = new Submission();
        sub.setAssessment(a);
        sub.setStudent(student);
        int score = 0, max = 0;
        for (Question q : a.getQuestions()) {
            AnswerItem item = picked.get(q.getId());
            boolean isShortAnswer = "SHORT_ANSWER".equalsIgnoreCase(q.getQuestionType());
            Integer sel = isShortAnswer ? null : (item != null ? item.selectedIndex() : null);
            if (!isShortAnswer && sel != null && (sel < 0 || sel >= q.getOptions().size())) {
                throw ApiException.badRequest("Selected option index is out of range for question " + q.getId());
            }
            String textResp = item != null ? item.responseText() : null;

            boolean ok = !isShortAnswer && sel != null && sel == q.getCorrectIndex();
            Answer ans = new Answer();
            ans.setSubmission(sub);
            ans.setQuestion(q);
            ans.setSelectedIndex(sel);
            ans.setStudentResponseText(textResp);
            ans.setCorrect(ok);
            ans.setPointsAwarded(ok ? q.getPoints() : 0);
            sub.getAnswers().add(ans);
            score += ans.getPointsAwarded();
            max += q.getPoints();
        }
        sub.setScore(score);
        sub.setMaxScore(max);
        Submission saved = submissions.save(sub);

        // Auto-recalculate persistent competency mastery for the student (BE-09 & BE-10)
        recalculateStudentMastery(student);
        auditLog.log("SUBMISSION", student.getEmail(), "ASSESSMENT", "Submitted assessment #" + assessmentId + " (Score: " + score + "/" + max + ")");

        return toResponse(saved, true);
    }

    /** Recalculates and persists competency mastery levels for all skills attempted by the student. */
    public void recalculateStudentMastery(Student student) {
        double masteryThreshold = systemSettings.getMasteryThreshold();
        List<Object[]> rows = answers.masteryByStudent(student.getId());
        for (Object[] r : rows) {
            Long skillId = (Long) r[0];
            int earned = ((Number) r[2]).intValue();
            int possible = ((Number) r[3]).intValue();
            CompetencyMastery cm = masteryRepo.findByStudentIdAndSkillId(student.getId(), skillId)
                    .orElseGet(() -> {
                        CompetencyMastery m = new CompetencyMastery();
                        m.setStudent(student);
                        m.setSkill(skillRepo.findById(skillId).orElse(null));
                        return m;
                    });
            if (cm.getSkill() != null) {
                cm.updateScores(earned, possible, masteryThreshold);
                masteryRepo.save(cm);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<SubmissionResponse> history(Student student) {
        return submissions.findByStudentIdOrderBySubmittedAtDesc(student.getId()).stream()
                .map(s -> toResponse(s, false)).toList();
    }

    @Transactional(readOnly = true)
    public SubmissionResponse result(Student student, Long assessmentId) {
        Submission s = submissions.findByAssessmentIdAndStudentId(assessmentId, student.getId())
                .orElseThrow(() -> ApiException.notFound("No submission found"));
        return toResponse(s, true);
    }

    /** Student mastery per skill, weakest first. Uses persisted competency_mastery when available. */
    @Transactional(readOnly = true)
    public List<SkillMasteryResponse> studentMastery(Student student) {
        double masteryThreshold = systemSettings.getMasteryThreshold();
        List<CompetencyMastery> persisted = masteryRepo.findByStudentIdOrderByMasteryPercentageAsc(student.getId());
        if (!persisted.isEmpty()) {
            return persisted.stream()
                    .map(cm -> new SkillMasteryResponse(
                            cm.getSkill().getId(),
                            cm.getSkill().getName(),
                            cm.getPointsEarned(),
                            cm.getPointsPossible(),
                            cm.getMasteryPercentage(),
                            CompetencyMastery.computeLevel(cm.getMasteryPercentage(), masteryThreshold)))
                    .toList();
        }
        return toMastery(answers.masteryByStudent(student.getId()), masteryThreshold);
    }

    /** Class analytics for an instructor: weakest skills first, plus only students enrolled in the instructor's classes. */
    @Transactional(readOnly = true)
    public ClassAnalytics analytics(Instructor instructor, Double threshold) {
        double t = threshold == null ? systemSettings.getAtRiskThreshold() : threshold;
        double masteryThreshold = systemSettings.getMasteryThreshold();

        Map<Long, Student> enrolledStudents = new LinkedHashMap<>();
        for (Enrollment e : enrollments.findByClassroomInstructorIdOrderByEnrolledAtAsc(instructor.getId())) {
            enrolledStudents.putIfAbsent(e.getStudent().getId(), e.getStudent());
        }

        Map<Long, long[]> scoreByStudent = new HashMap<>();
        for (Object[] r : answers.overallByStudentForInstructor(instructor.getId())) {
            Long studentId = (Long) r[0];
            long earned = ((Number) r[2]).longValue();
            long possible = ((Number) r[3]).longValue();
            scoreByStudent.put(studentId, new long[] { earned, possible });
        }

        List<StudentSummary> students = enrolledStudents.values().stream()
                .map(s -> {
                    long[] totals = scoreByStudent.getOrDefault(s.getId(), new long[] { 0L, 0L });
                    long earned = totals[0], possible = totals[1];
                    double pct = pct(earned, possible);
                    return new StudentSummary(s.getId(), s.getFullName(), earned, possible, pct, possible > 0 && pct < t);
                })
                .sorted(Comparator
                        .comparing((StudentSummary s) -> s.possible() == 0)
                        .thenComparingDouble(StudentSummary::percent)
                        .thenComparing(StudentSummary::fullName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        return new ClassAnalytics(
                toMastery(answers.masteryByInstructor(instructor.getId()), masteryThreshold),
                students,
                t,
                submissions.countByAssessmentInstructorIdForEnrolledStudents(instructor.getId()));
    }

    /** Weak-skill practice recommendation service (BE-21). */
    @Transactional(readOnly = true)
    public List<RecommendationResponse> recommendations(Student student) {
        return buildRecommendations(studentMastery(student), systemSettings.getMasteryThreshold());
    }

    /** Anonymized class average comparison per skill across the student's enrolled classes (FE-18). */
    @Transactional(readOnly = true)
    public List<SkillComparisonItem> classComparison(Student student) {
        Map<Long, SkillMasteryResponse> mySkills = new LinkedHashMap<>();
        for (SkillMasteryResponse m : studentMastery(student)) {
            mySkills.put(m.skillId(), m);
        }

        List<SkillComparisonItem> result = new ArrayList<>();
        for (Object[] row : answers.anonymizedClassAverageForStudent(student.getId())) {
            Long skillId = (Long) row[0];
            SkillMasteryResponse mine = mySkills.get(skillId);
            if (mine == null) continue;
            String skillName = (String) row[1];
            long earned = ((Number) row[2]).longValue();
            long possible = ((Number) row[3]).longValue();
            long peerCount = ((Number) row[4]).longValue();
            double classAvg = pct(earned, possible);
            double delta = Math.round((mine.percent() - classAvg) * 10.0) / 10.0;
            result.add(new SkillComparisonItem(skillId, skillName, mine.percent(), classAvg, delta, peerCount));
        }

        result.sort(Comparator.comparingDouble(SkillComparisonItem::studentPercent));
        return result;
    }

    /** Per-class student dashboard: class-scoped quizzes, mastery breakdown, trends, and recommendations. */
    @Transactional(readOnly = true)
    public StudentClassDashboardResponse studentClassDashboard(Student student, Long classroomId) {
        Classroom c = classrooms.findById(classroomId)
                .orElseThrow(() -> ApiException.notFound("Class not found"));
        if (!enrollments.existsByClassroomIdAndStudentId(classroomId, student.getId())) {
            throw ApiException.forbidden("You are not enrolled in this class");
        }

        List<Assessment> classAssessments = assessments.findByClassroomIdOrderByCreatedAtDesc(classroomId);
        List<Submission> classSubs = submissions
                .findByStudentIdAndAssessmentClassroomIdOrderBySubmittedAtDesc(student.getId(), classroomId);
        Set<Long> submittedIds = classSubs.stream()
                .map(sub -> sub.getAssessment().getId())
                .collect(Collectors.toSet());

        List<AssessmentResponse> quizzes = classAssessments.stream()
                .filter(a -> a.getStatus() == AssessmentStatus.PUBLISHED
                        || a.getStatus() == AssessmentStatus.CLOSED)
                .map(a -> new AssessmentResponse(
                        a.getId(),
                        a.getTitle(),
                        a.getDescription(),
                        a.getStatus(),
                        a.getDueAt(),
                        a.getTimeLimitMinutes(),
                        a.getInstructor().getFullName(),
                        a.getQuestions().size(),
                        submittedIds.contains(a.getId()),
                        null,
                        c.getId(),
                        c.getName()))
                .toList();

        int totalPublishedQuizzes = quizzes.size();

        double masteryThreshold = systemSettings.getMasteryThreshold();
        List<SkillMasteryResponse> mastery = toMastery(
                answers.masteryByStudentForClassroom(student.getId(), classroomId),
                masteryThreshold);
        long pointsEarned = mastery.stream().mapToLong(SkillMasteryResponse::earned).sum();
        long pointsPossible = mastery.stream().mapToLong(SkillMasteryResponse::possible).sum();
        double overallPercent = pct(pointsEarned, pointsPossible);

        List<TrendItem> trends = classSubs.stream()
                .sorted(Comparator.comparing(Submission::getSubmittedAt))
                .map(s -> new TrendItem(
                        s.getId(),
                        s.getAssessment().getId(),
                        s.getAssessment().getTitle(),
                        s.getScore(),
                        s.getMaxScore(),
                        pct(s.getScore(), s.getMaxScore()),
                        s.getSubmittedAt()))
                .toList();

        ClassroomResponse classroomSummary = new ClassroomResponse(
                c.getId(),
                c.getName(),
                c.getCode(),
                c.getDescription(),
                c.getInstructor().getId(),
                c.getInstructor().getFullName(),
                c.isActive(),
                c.getCreatedAt(),
                enrollments.countByClassroomId(classroomId),
                classAssessments.size(),
                true,
                null);

        return new StudentClassDashboardResponse(
                classroomSummary,
                pointsEarned,
                pointsPossible,
                overallPercent,
                classSubs.size(),
                totalPublishedQuizzes,
                quizzes,
                mastery,
                buildRecommendations(mastery, masteryThreshold),
                trends);
    }

    private List<RecommendationResponse> buildRecommendations(List<SkillMasteryResponse> all, double masteryThreshold) {
        List<RecommendationResponse> list = new ArrayList<>();
        for (SkillMasteryResponse m : all) {
            if (m.percent() < masteryThreshold) {
                String advice;
                if (m.percent() < 50.0) {
                    advice = "Critical topic: Review foundational documentation, lectures, and introductory exercises.";
                } else if (m.percent() < 65.0) {
                    advice = "Needs improvement: Focus on practice quizzes and question drills on this topic.";
                } else {
                    advice = "Developing: Reinforce edge cases and problem-solving patterns.";
                }
                list.add(new RecommendationResponse(m.skillId(), m.skillName(), m.percent(), m.level(), advice));
            }
        }
        return list;
    }

    /** Student historical trend query (BE-20). */
    @Transactional(readOnly = true)
    public List<TrendItem> trends(Student student) {
        return submissions.findByStudentIdOrderBySubmittedAtDesc(student.getId()).stream()
                .sorted(Comparator.comparing(Submission::getSubmittedAt))
                .map(s -> new TrendItem(
                        s.getId(),
                        s.getAssessment().getId(),
                        s.getAssessment().getTitle(),
                        s.getScore(),
                        s.getMaxScore(),
                        pct(s.getScore(), s.getMaxScore()),
                        s.getSubmittedAt()))
                .toList();
    }

    /** Individual student drill-down for instructor, scoped to students enrolled in this instructor's classes (BE-15, FE-12). */
    @Transactional(readOnly = true)
    public StudentDrilldown studentDrilldown(Instructor instructor, Long studentId) {
        Student s = studentRepo.findById(studentId)
                .orElseThrow(() -> ApiException.notFound("Student not found"));
        if (!enrollments.existsByClassroomInstructorIdAndStudentId(instructor.getId(), studentId)) {
            throw ApiException.forbidden("Student is not enrolled in any of your classes");
        }
        Set<Long> enrolledClassIds = enrollments.findByStudentIdOrderByEnrolledAtDesc(studentId).stream()
                .map(e -> e.getClassroom().getId())
                .collect(Collectors.toSet());
        double masteryThreshold = systemSettings.getMasteryThreshold();
        List<SkillMasteryResponse> mastery = toMastery(
                answers.masteryByStudentForInstructor(studentId, instructor.getId()),
                masteryThreshold);
        List<SubmissionResponse> subs = submissions.findByStudentIdOrderBySubmittedAtDesc(studentId).stream()
                .filter(sub -> sub.getAssessment().getInstructor().getId().equals(instructor.getId())
                        && sub.getAssessment().getClassroom() != null
                        && enrolledClassIds.contains(sub.getAssessment().getClassroom().getId()))
                .map(sub -> toResponse(sub, true))
                .toList();
        return new StudentDrilldown(s.getId(), s.getFullName(), s.getEmail(), s.getStudentNumber(), mastery, subs);
    }

    /** Manual grading & instructor feedback comment (BE-22, FE-19). */
    public SubmissionResponse gradeAnswer(Instructor instructor, Long answerId, GradeAnswerRequest req) {
        Answer ans = answers.findById(answerId).orElseThrow(() -> ApiException.notFound("Answer not found"));
        Submission sub = ans.getSubmission();
        if (!sub.getAssessment().getInstructor().getId().equals(instructor.getId())) {
            throw ApiException.forbidden("You do not own this assessment");
        }
        if (req.pointsAwarded() != null) {
            int maxPoints = ans.getQuestion().getPoints();
            if (req.pointsAwarded() > maxPoints) {
                throw ApiException.badRequest("Points awarded cannot exceed question max points (" + maxPoints + ")");
            }
            ans.setPointsAwarded(req.pointsAwarded());
            ans.setCorrect(req.pointsAwarded() > 0);
        }
        if (req.feedback() != null) {
            ans.setInstructorFeedback(req.feedback().trim());
        }
        answers.save(ans);

        // Recalculate submission score
        int totalScore = sub.getAnswers().stream().mapToInt(Answer::getPointsAwarded).sum();
        sub.setScore(totalScore);
        submissions.save(sub);

        // Recalculate student mastery
        recalculateStudentMastery(sub.getStudent());
        auditLog.log("GRADE_ANSWER", instructor.getEmail(), "ANSWER", "Graded answer #" + answerId + " on submission #" + sub.getId());

        return toResponse(sub, true);
    }

    private List<SkillMasteryResponse> toMastery(List<Object[]> rows, double masteryThreshold) {
        return rows.stream().map(r -> {
            long earned = ((Number) r[2]).longValue(), possible = ((Number) r[3]).longValue();
            double p = pct(earned, possible);
            String level = CompetencyMastery.computeLevel(p, masteryThreshold);
            return new SkillMasteryResponse((Long) r[0], (String) r[1], earned, possible, p, level);
        }).sorted(Comparator.comparingDouble(SkillMasteryResponse::percent)).toList();
    }

    private static double pct(long earned, long possible) {
        return possible == 0 ? 0 : Math.round(earned * 1000.0 / possible) / 10.0;
    }

    private SubmissionResponse toResponse(Submission s, boolean withReview) {
        List<ReviewItem> review = withReview
                ? s.getAnswers().stream().map(x -> new ReviewItem(
                        x.getQuestion().getId(),
                        x.getQuestion().getText(),
                        x.getQuestion().getSkill().getName(),
                        x.getSelectedIndex(),
                        x.getQuestion().getCorrectIndex(),
                        x.isCorrect(),
                        x.getPointsAwarded(),
                        x.getQuestion().getPoints(),
                        x.getStudentResponseText(),
                        x.getInstructorFeedback(),
                        x.getId(),
                        x.getQuestion().getQuestionType())).toList()
                : null;
        return new SubmissionResponse(s.getId(), s.getAssessment().getId(), s.getAssessment().getTitle(), s.getScore(),
                s.getMaxScore(), pct(s.getScore(), s.getMaxScore()), s.getSubmittedAt(), review);
    }
}
