package com.csit321g4.miljuanat.skillpulse.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.csit321g4.miljuanat.skillpulse.dto.AssessmentDtos.*;
import com.csit321g4.miljuanat.skillpulse.dto.ClassroomDtos.StudentClassDashboardResponse;
import com.csit321g4.miljuanat.skillpulse.entity.*;
import com.csit321g4.miljuanat.skillpulse.enums.AssessmentStatus;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.repository.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SubmissionServiceTest {

    @Mock private AssessmentRepository assessments;
    @Mock private SubmissionRepository submissions;
    @Mock private AnswerRepository answers;
    @Mock private CompetencyMasteryRepository masteryRepo;
    @Mock private SkillRepository skillRepo;
    @Mock private StudentRepository studentRepo;
    @Mock private ClassroomRepository classrooms;
    @Mock private EnrollmentRepository enrollments;
    @Mock private AuditLogService auditLog;
    @Mock private SystemSettingService systemSettings;

    private SubmissionService service;

    @BeforeEach
    void setUp() {
        service = new SubmissionService(
                assessments, submissions, answers, masteryRepo, skillRepo, studentRepo,
                classrooms, enrollments, auditLog, systemSettings);
    }

    @Test
    void shortAnswerQuestionIsNotAutoScoredEvenIfSelectedIndexSent() {
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 10L);
        student.setEmail("student@skillpulse.edu");

        Skill skill = new Skill();
        ReflectionTestUtils.setField(skill, "id", 3L);
        skill.setName("Algorithms");

        Classroom classroom = new Classroom();
        ReflectionTestUtils.setField(classroom, "id", 7L);
        classroom.setName("CS 101");

        Assessment assessment = new Assessment();
        ReflectionTestUtils.setField(assessment, "id", 1L);
        assessment.setTitle("Quiz");
        assessment.setStatus(AssessmentStatus.PUBLISHED);
        assessment.setClassroom(classroom);

        Question shortQ = new Question();
        ReflectionTestUtils.setField(shortQ, "id", 100L);
        shortQ.setAssessment(assessment);
        shortQ.setText("Explain Big-O");
        shortQ.setQuestionType("SHORT_ANSWER");
        shortQ.setCorrectIndex(-1);
        shortQ.setPoints(5);
        shortQ.setSkill(skill);
        assessment.getQuestions().add(shortQ);

        when(assessments.findById(1L)).thenReturn(Optional.of(assessment));
        when(enrollments.existsByClassroomIdAndStudentId(7L, 10L)).thenReturn(true);
        when(submissions.existsByAssessmentIdAndStudentId(1L, 10L)).thenReturn(false);
        when(submissions.save(any(Submission.class))).thenAnswer(inv -> inv.getArgument(0));
        when(systemSettings.getMasteryThreshold()).thenReturn(80.0);
        when(answers.masteryByStudent(10L)).thenReturn(List.of());

        SubmissionResponse res = service.submit(
                student, 1L, new SubmitRequest(List.of(new AnswerItem(100L, 0, "O(1) is constant time"))));

        assertEquals(0, res.score());
        assertEquals(5, res.maxScore());
        assertEquals(1, res.review().size());
        ReviewItem item = res.review().get(0);
        assertNull(item.selectedIndex());
        assertFalse(item.correct());
        assertEquals("O(1) is constant time", item.studentResponseText());
        assertEquals("SHORT_ANSWER", item.questionType());
    }

    @Test
    void gradeAnswerRejectsPointsExceedingMax() {
        Instructor owner = new Instructor();
        ReflectionTestUtils.setField(owner, "id", 2L);

        Assessment assessment = new Assessment();
        assessment.setInstructor(owner);

        Question q = new Question();
        q.setAssessment(assessment);
        q.setPoints(3);

        Submission sub = new Submission();
        sub.setAssessment(assessment);

        Answer ans = new Answer();
        ReflectionTestUtils.setField(ans, "id", 55L);
        ans.setSubmission(sub);
        ans.setQuestion(q);

        when(answers.findById(55L)).thenReturn(Optional.of(ans));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.gradeAnswer(owner, 55L, new GradeAnswerRequest(4, "Nice")));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verify(answers, never()).save(any());
    }

    @Test
    void studentDrilldownRequiresClassEnrollmentForInstructorAndUsesScopedMastery() {
        Instructor instructor = new Instructor();
        ReflectionTestUtils.setField(instructor, "id", 2L);

        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 9L);
        student.setFullName("Ada");
        student.setEmail("ada@skillpulse.edu");

        Classroom classroom = new Classroom();
        ReflectionTestUtils.setField(classroom, "id", 7L);
        classroom.setInstructor(instructor);

        Enrollment enrollment = new Enrollment();
        enrollment.setClassroom(classroom);
        enrollment.setStudent(student);

        when(studentRepo.findById(9L)).thenReturn(Optional.of(student));
        when(enrollments.existsByClassroomInstructorIdAndStudentId(2L, 9L)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class, () -> service.studentDrilldown(instructor, 9L));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());

        when(enrollments.existsByClassroomInstructorIdAndStudentId(2L, 9L)).thenReturn(true);
        when(enrollments.findByStudentIdOrderByEnrolledAtDesc(9L)).thenReturn(List.of(enrollment));
        when(systemSettings.getMasteryThreshold()).thenReturn(80.0);
        when(answers.masteryByStudentForInstructor(9L, 2L))
                .thenReturn(List.<Object[]>of(new Object[] { 3L, "Arrays", 4L, 5L }));
        when(submissions.findByStudentIdOrderBySubmittedAtDesc(9L)).thenReturn(List.of());

        StudentDrilldown drilldown = service.studentDrilldown(instructor, 9L);
        assertEquals(1, drilldown.mastery().size());
        assertEquals(80.0, drilldown.mastery().get(0).percent());
        assertEquals("MASTERED", drilldown.mastery().get(0).level());
        verify(answers).masteryByStudentForInstructor(9L, 2L);
    }

    @Test
    void analyticsOnlyShowsEnrolledStudentsAndUsesConfiguredAtRiskThreshold() {
        Instructor instructor = new Instructor();
        ReflectionTestUtils.setField(instructor, "id", 2L);

        Classroom classroom = new Classroom();
        ReflectionTestUtils.setField(classroom, "id", 7L);
        classroom.setInstructor(instructor);

        Student enrolledWithSub = new Student();
        ReflectionTestUtils.setField(enrolledWithSub, "id", 9L);
        enrolledWithSub.setFullName("Ada");

        Student enrolledNoSub = new Student();
        ReflectionTestUtils.setField(enrolledNoSub, "id", 11L);
        enrolledNoSub.setFullName("Grace");

        Enrollment e1 = new Enrollment();
        e1.setClassroom(classroom);
        e1.setStudent(enrolledWithSub);

        Enrollment e2 = new Enrollment();
        e2.setClassroom(classroom);
        e2.setStudent(enrolledNoSub);

        when(systemSettings.getAtRiskThreshold()).thenReturn(75.0);
        when(systemSettings.getMasteryThreshold()).thenReturn(85.0);
        when(enrollments.findByClassroomInstructorIdOrderByEnrolledAtAsc(2L)).thenReturn(List.of(e1, e2));
        when(answers.overallByStudentForInstructor(2L))
                .thenReturn(List.<Object[]>of(
                        new Object[] { 9L, "Ada", 7L, 10L },
                        new Object[] { 99L, "Unenrolled", 10L, 10L }));
        when(answers.masteryByInstructor(2L)).thenReturn(List.of());
        when(submissions.countByAssessmentInstructorIdForEnrolledStudents(2L)).thenReturn(1L);

        ClassAnalytics ca = service.analytics(instructor, null);
        assertEquals(75.0, ca.threshold());
        assertEquals(2, ca.students().size());
        assertEquals(9L, ca.students().get(0).studentId());
        assertTrue(ca.students().get(0).atRisk());
        assertEquals(11L, ca.students().get(1).studentId());
        assertEquals(0L, ca.students().get(1).possible());
        assertFalse(ca.students().get(1).atRisk());
    }

    @Test
    void submitRejectsUnenrolledStudentForClassAssessment() {
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 10L);

        Classroom classroom = new Classroom();
        ReflectionTestUtils.setField(classroom, "id", 7L);
        classroom.setName("CS 101");

        Assessment assessment = new Assessment();
        ReflectionTestUtils.setField(assessment, "id", 1L);
        assessment.setStatus(AssessmentStatus.PUBLISHED);
        assessment.setClassroom(classroom);

        when(assessments.findById(1L)).thenReturn(Optional.of(assessment));
        when(enrollments.existsByClassroomIdAndStudentId(7L, 10L)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class,
                () -> service.submit(student, 1L, new SubmitRequest(List.of())));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void submitRejectsOutOfRangeSelectedIndexForMcq() {
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 10L);

        Classroom classroom = new Classroom();
        ReflectionTestUtils.setField(classroom, "id", 7L);
        classroom.setName("CS 101");

        Assessment assessment = new Assessment();
        ReflectionTestUtils.setField(assessment, "id", 1L);
        assessment.setStatus(AssessmentStatus.PUBLISHED);
        assessment.setClassroom(classroom);

        Question mcq = new Question();
        ReflectionTestUtils.setField(mcq, "id", 101L);
        mcq.setAssessment(assessment);
        mcq.setQuestionType("MULTIPLE_CHOICE");
        mcq.setOptions(List.of("A", "B"));
        mcq.setCorrectIndex(0);
        mcq.setPoints(1);
        assessment.getQuestions().add(mcq);

        when(assessments.findById(1L)).thenReturn(Optional.of(assessment));
        when(enrollments.existsByClassroomIdAndStudentId(7L, 10L)).thenReturn(true);
        when(submissions.existsByAssessmentIdAndStudentId(1L, 10L)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class,
                () -> service.submit(student, 1L, new SubmitRequest(List.of(new AnswerItem(101L, 5, null)))));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verify(submissions, never()).save(any());
    }

    @Test
    void studentClassDashboardEnforcesEnrollmentAndReturnsClassScopedQuizzesAndAnalytics() {
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 10L);

        Instructor prof = new Instructor();
        ReflectionTestUtils.setField(prof, "id", 2L);
        prof.setFullName("Prof. Turing");

        Classroom classroom = new Classroom();
        ReflectionTestUtils.setField(classroom, "id", 7L);
        classroom.setName("CS 101");
        classroom.setCode("CS101A");
        classroom.setInstructor(prof);
        classroom.setActive(true);

        when(classrooms.findById(7L)).thenReturn(Optional.of(classroom));
        when(enrollments.existsByClassroomIdAndStudentId(7L, 10L)).thenReturn(false);

        ApiException forbidden = assertThrows(ApiException.class,
                () -> service.studentClassDashboard(student, 7L));
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatus());

        Assessment draftQuiz = new Assessment();
        ReflectionTestUtils.setField(draftQuiz, "id", 20L);
        draftQuiz.setTitle("Draft Quiz");
        draftQuiz.setStatus(AssessmentStatus.DRAFT);
        draftQuiz.setInstructor(prof);
        draftQuiz.setClassroom(classroom);

        Assessment openQuiz = new Assessment();
        ReflectionTestUtils.setField(openQuiz, "id", 21L);
        openQuiz.setTitle("Open Quiz");
        openQuiz.setStatus(AssessmentStatus.PUBLISHED);
        openQuiz.setInstructor(prof);
        openQuiz.setClassroom(classroom);

        Assessment closedSubmitted = new Assessment();
        ReflectionTestUtils.setField(closedSubmitted, "id", 22L);
        closedSubmitted.setTitle("Closed Done Quiz");
        closedSubmitted.setStatus(AssessmentStatus.CLOSED);
        closedSubmitted.setInstructor(prof);
        closedSubmitted.setClassroom(classroom);

        Assessment closedUnsubmitted = new Assessment();
        ReflectionTestUtils.setField(closedUnsubmitted, "id", 23L);
        closedUnsubmitted.setTitle("Closed Missed Quiz");
        closedUnsubmitted.setStatus(AssessmentStatus.CLOSED);
        closedUnsubmitted.setInstructor(prof);
        closedUnsubmitted.setClassroom(classroom);

        Submission sub = new Submission();
        ReflectionTestUtils.setField(sub, "id", 300L);
        sub.setAssessment(closedSubmitted);
        sub.setStudent(student);
        sub.setScore(3);
        sub.setMaxScore(5);

        when(enrollments.existsByClassroomIdAndStudentId(7L, 10L)).thenReturn(true);
        when(assessments.findByClassroomIdOrderByCreatedAtDesc(7L))
                .thenReturn(List.of(openQuiz, closedSubmitted, closedUnsubmitted, draftQuiz));
        when(submissions.findByStudentIdAndAssessmentClassroomIdOrderBySubmittedAtDesc(10L, 7L))
                .thenReturn(List.of(sub));
        when(systemSettings.getMasteryThreshold()).thenReturn(80.0);
        when(answers.masteryByStudentForClassroom(10L, 7L))
                .thenReturn(List.<Object[]>of(new Object[] { 3L, "Arrays", 3L, 5L }));
        when(enrollments.countByClassroomId(7L)).thenReturn(1L);

        StudentClassDashboardResponse dash = service.studentClassDashboard(student, 7L);
        assertEquals("CS 101", dash.classroom().name());
        assertEquals(3L, dash.pointsEarned());
        assertEquals(5L, dash.pointsPossible());
        assertEquals(60.0, dash.overallPercent());
        assertEquals(1, dash.completedQuizzes());
        assertEquals(3, dash.totalPublishedQuizzes());
        assertEquals(3, dash.quizzes().size());
        assertEquals(List.of(21L, 22L, 23L), dash.quizzes().stream().map(AssessmentResponse::id).toList());
        assertFalse(dash.quizzes().get(0).submitted());
        assertTrue(dash.quizzes().get(1).submitted());
        assertFalse(dash.quizzes().get(2).submitted());
        assertEquals(1, dash.mastery().size());
        assertEquals(1, dash.recommendations().size());
        assertEquals(1, dash.trends().size());
        assertEquals(60.0, dash.trends().get(0).percent());
    }

    @Test
    void studentClassDashboardCountsSubmittedClosedQuizInTotalAssignedQuizzes() {
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 10L);

        Instructor prof = new Instructor();
        ReflectionTestUtils.setField(prof, "id", 2L);
        prof.setFullName("Mary Racaza");

        Classroom classroom = new Classroom();
        ReflectionTestUtils.setField(classroom, "id", 8L);
        classroom.setName("hema101");
        classroom.setCode("HEM321");
        classroom.setInstructor(prof);
        classroom.setActive(true);

        Assessment closedSubmitted = new Assessment();
        ReflectionTestUtils.setField(closedSubmitted, "id", 50L);
        closedSubmitted.setTitle("practice quiz");
        closedSubmitted.setStatus(AssessmentStatus.CLOSED);
        closedSubmitted.setInstructor(prof);
        closedSubmitted.setClassroom(classroom);

        Submission sub = new Submission();
        ReflectionTestUtils.setField(sub, "id", 400L);
        sub.setAssessment(closedSubmitted);
        sub.setStudent(student);
        sub.setScore(1);
        sub.setMaxScore(1);

        when(classrooms.findById(8L)).thenReturn(Optional.of(classroom));
        when(enrollments.existsByClassroomIdAndStudentId(8L, 10L)).thenReturn(true);
        when(assessments.findByClassroomIdOrderByCreatedAtDesc(8L)).thenReturn(List.of(closedSubmitted));
        when(submissions.findByStudentIdAndAssessmentClassroomIdOrderBySubmittedAtDesc(10L, 8L))
                .thenReturn(List.of(sub));
        when(systemSettings.getMasteryThreshold()).thenReturn(80.0);
        when(answers.masteryByStudentForClassroom(10L, 8L))
                .thenReturn(List.<Object[]>of(new Object[] { 3L, "Arrays and Strings", 1L, 1L }));
        when(enrollments.countByClassroomId(8L)).thenReturn(1L);

        StudentClassDashboardResponse dash = service.studentClassDashboard(student, 8L);
        assertEquals(1, dash.completedQuizzes());
        assertEquals(1, dash.totalPublishedQuizzes());
        assertEquals(1, dash.quizzes().size());
        assertTrue(dash.quizzes().get(0).submitted());
        assertEquals(AssessmentStatus.CLOSED, dash.quizzes().get(0).status());
    }
}
