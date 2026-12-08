package com.csit321g4.miljuanat.skillpulse.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.csit321g4.miljuanat.skillpulse.dto.AssessmentDtos.*;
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
class AssessmentServiceTest {

    @Mock private AssessmentRepository assessments;
    @Mock private SkillRepository skills;
    @Mock private SubmissionRepository submissions;
    @Mock private ClassroomRepository classrooms;
    @Mock private EnrollmentRepository enrollments;
    @Mock private AuditLogService auditLog;

    private AssessmentService service;

    @BeforeEach
    void setUp() {
        service = new AssessmentService(assessments, skills, submissions, classrooms, enrollments, auditLog);
    }

    @Test
    void studentCanViewClosedAssessmentOnlyIfSubmitted() {
        Instructor owner = new Instructor();
        owner.setFullName("Prof");

        Assessment closed = new Assessment();
        ReflectionTestUtils.setField(closed, "id", 5L);
        closed.setTitle("Midterm");
        closed.setStatus(AssessmentStatus.CLOSED);
        closed.setInstructor(owner);

        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 10L);

        when(assessments.findById(5L)).thenReturn(Optional.of(closed));
        when(submissions.existsByAssessmentIdAndStudentId(5L, 10L)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class, () -> service.get(student, 5L));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());

        when(submissions.existsByAssessmentIdAndStudentId(5L, 10L)).thenReturn(true);
        AssessmentResponse res = service.get(student, 5L);
        assertTrue(res.submitted());
        assertEquals("Midterm", res.title());
    }

    @Test
    void addQuestionSupportsShortAnswerWithoutOptionsAndValidatesMcq() {
        Instructor owner = new Instructor();
        ReflectionTestUtils.setField(owner, "id", 2L);
        owner.setFullName("Prof");

        Assessment draft = new Assessment();
        ReflectionTestUtils.setField(draft, "id", 5L);
        draft.setTitle("Quiz");
        draft.setStatus(AssessmentStatus.DRAFT);
        draft.setInstructor(owner);

        Skill skill = new Skill();
        ReflectionTestUtils.setField(skill, "id", 3L);
        skill.setName("Loops");

        when(assessments.findById(5L)).thenReturn(Optional.of(draft));
        when(skills.findById(3L)).thenReturn(Optional.of(skill));
        when(assessments.save(any(Assessment.class))).thenAnswer(inv -> inv.getArgument(0));

        AssessmentResponse res = service.addQuestion(owner, 5L,
                new QuestionRequest("Explain while loops", null, null, 3, 3L, "SHORT_ANSWER"));
        assertEquals(1, res.questions().size());
        assertEquals("SHORT_ANSWER", res.questions().get(0).questionType());
        assertTrue(res.questions().get(0).options().isEmpty());

        ApiException badMcq = assertThrows(ApiException.class, () -> service.addQuestion(
                owner, 5L, new QuestionRequest("Pick one", List.of("Only one"), 0, 1, 3L, "MULTIPLE_CHOICE")));
        assertEquals(HttpStatus.BAD_REQUEST, badMcq.getStatus());
    }

    @Test
    void updateQuestionEditsExistingQuestionInDraftAndRejectsPublished() {
        Instructor owner = new Instructor();
        ReflectionTestUtils.setField(owner, "id", 2L);
        owner.setFullName("Prof");

        Skill oldSkill = new Skill();
        ReflectionTestUtils.setField(oldSkill, "id", 3L);
        oldSkill.setName("Loops");

        Skill newSkill = new Skill();
        ReflectionTestUtils.setField(newSkill, "id", 4L);
        newSkill.setName("Recursion");

        Assessment draft = new Assessment();
        ReflectionTestUtils.setField(draft, "id", 5L);
        draft.setTitle("Quiz");
        draft.setStatus(AssessmentStatus.DRAFT);
        draft.setInstructor(owner);

        Question existing = new Question();
        ReflectionTestUtils.setField(existing, "id", 99L);
        existing.setAssessment(draft);
        existing.setText("Old prompt");
        existing.setQuestionType("MULTIPLE_CHOICE");
        existing.setOptions(List.of("A", "B"));
        existing.setCorrectIndex(0);
        existing.setPoints(1);
        existing.setSkill(oldSkill);
        draft.getQuestions().add(existing);

        when(assessments.findById(5L)).thenReturn(Optional.of(draft));
        when(skills.findById(4L)).thenReturn(Optional.of(newSkill));
        when(assessments.save(any(Assessment.class))).thenAnswer(inv -> inv.getArgument(0));

        AssessmentResponse updated = service.updateQuestion(owner, 5L, 99L,
                new QuestionRequest("Updated prompt", List.of("X", "Y", "Z"), 2, 5, 4L, "MULTIPLE_CHOICE"));
        assertEquals(1, updated.questions().size());
        QuestionResponse q = updated.questions().get(0);
        assertEquals(99L, q.id());
        assertEquals("Updated prompt", q.text());
        assertEquals(List.of("X", "Y", "Z"), q.options());
        assertEquals(2, q.correctIndex());
        assertEquals(5, q.points());
        assertEquals(4L, q.skillId());

        AssessmentResponse asShortAnswer = service.updateQuestion(owner, 5L, 99L,
                new QuestionRequest("Explain recursion", null, null, 4, 4L, "SHORT_ANSWER"));
        assertEquals("SHORT_ANSWER", asShortAnswer.questions().get(0).questionType());
        assertTrue(asShortAnswer.questions().get(0).options().isEmpty());
        assertEquals(-1, asShortAnswer.questions().get(0).correctIndex());

        ApiException missing = assertThrows(ApiException.class, () -> service.updateQuestion(
                owner, 5L, 999L, new QuestionRequest("Nope", List.of("A", "B"), 0, 1, 4L, "MULTIPLE_CHOICE")));
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatus());

        draft.setStatus(AssessmentStatus.PUBLISHED);
        ApiException conflict = assertThrows(ApiException.class, () -> service.updateQuestion(
                owner, 5L, 99L, new QuestionRequest("Too late", List.of("A", "B"), 0, 1, 4L, "MULTIPLE_CHOICE")));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatus());
    }

    @Test
    void classScopedAssessmentRequiresStudentEnrollment() {
        Instructor owner = new Instructor();
        ReflectionTestUtils.setField(owner, "id", 2L);
        owner.setFullName("Prof");

        Classroom classroom = new Classroom();
        ReflectionTestUtils.setField(classroom, "id", 7L);
        classroom.setName("CS 101");
        classroom.setInstructor(owner);

        Assessment quiz = new Assessment();
        ReflectionTestUtils.setField(quiz, "id", 5L);
        quiz.setTitle("Class Quiz");
        quiz.setStatus(AssessmentStatus.PUBLISHED);
        quiz.setInstructor(owner);
        quiz.setClassroom(classroom);

        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 10L);

        when(assessments.findById(5L)).thenReturn(Optional.of(quiz));
        when(submissions.existsByAssessmentIdAndStudentId(5L, 10L)).thenReturn(false);
        when(enrollments.existsByClassroomIdAndStudentId(7L, 10L)).thenReturn(false);

        ApiException forbidden = assertThrows(ApiException.class, () -> service.get(student, 5L));
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatus());

        when(enrollments.existsByClassroomIdAndStudentId(7L, 10L)).thenReturn(true);
        AssessmentResponse allowed = service.get(student, 5L);
        assertEquals(7L, allowed.classroomId());
        assertEquals("CS 101", allowed.classroomName());
    }

    @Test
    void createAssessmentRequiresClassAndListAvailableOnlyShowsEnrolledClasses() {
        Instructor owner = new Instructor();
        ReflectionTestUtils.setField(owner, "id", 2L);
        owner.setFullName("Prof");

        ApiException missingClass = assertThrows(ApiException.class, () -> service.create(
                owner, new CreateAssessmentRequest("Global Quiz", null, null, null, null)));
        assertEquals(HttpStatus.BAD_REQUEST, missingClass.getStatus());

        Classroom enrolledClass = new Classroom();
        ReflectionTestUtils.setField(enrolledClass, "id", 7L);
        enrolledClass.setName("CS 101");
        enrolledClass.setInstructor(owner);

        Classroom otherClass = new Classroom();
        ReflectionTestUtils.setField(otherClass, "id", 8L);
        otherClass.setName("CS 202");
        otherClass.setInstructor(owner);

        Assessment classQuiz = new Assessment();
        ReflectionTestUtils.setField(classQuiz, "id", 11L);
        classQuiz.setTitle("CS 101 Quiz");
        classQuiz.setStatus(AssessmentStatus.PUBLISHED);
        classQuiz.setInstructor(owner);
        classQuiz.setClassroom(enrolledClass);

        Assessment otherQuiz = new Assessment();
        ReflectionTestUtils.setField(otherQuiz, "id", 12L);
        otherQuiz.setTitle("CS 202 Quiz");
        otherQuiz.setStatus(AssessmentStatus.PUBLISHED);
        otherQuiz.setInstructor(owner);
        otherQuiz.setClassroom(otherClass);

        Assessment unassignedQuiz = new Assessment();
        ReflectionTestUtils.setField(unassignedQuiz, "id", 13L);
        unassignedQuiz.setTitle("Legacy Quiz");
        unassignedQuiz.setStatus(AssessmentStatus.PUBLISHED);
        unassignedQuiz.setInstructor(owner);

        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 10L);

        Enrollment enrollment = new Enrollment();
        enrollment.setClassroom(enrolledClass);
        enrollment.setStudent(student);

        when(enrollments.findByStudentIdOrderByEnrolledAtDesc(10L)).thenReturn(List.of(enrollment));
        when(assessments.findByStatusOrderByCreatedAtDesc(AssessmentStatus.PUBLISHED))
                .thenReturn(List.of(classQuiz, otherQuiz, unassignedQuiz));
        when(submissions.existsByAssessmentIdAndStudentId(11L, 10L)).thenReturn(false);

        List<AssessmentResponse> available = service.listAvailable(student);
        assertEquals(1, available.size());
        assertEquals(11L, available.get(0).id());
    }

    @Test
    void closedAssessmentCanBeReopenedToPublishedButNotDraft() {
        Instructor owner = new Instructor();
        ReflectionTestUtils.setField(owner, "id", 2L);
        owner.setFullName("Prof");
        owner.setEmail("prof@skillpulse.edu");

        Skill skill = new Skill();
        ReflectionTestUtils.setField(skill, "id", 3L);
        skill.setName("Regression");

        Assessment closed = new Assessment();
        ReflectionTestUtils.setField(closed, "id", 20L);
        closed.setTitle("Regressions");
        closed.setStatus(AssessmentStatus.CLOSED);
        closed.setInstructor(owner);

        Question q = new Question();
        ReflectionTestUtils.setField(q, "id", 50L);
        q.setAssessment(closed);
        q.setText("What is linear regression?");
        q.setQuestionType("SHORT_ANSWER");
        q.setCorrectIndex(-1);
        q.setPoints(2);
        q.setSkill(skill);
        closed.getQuestions().add(q);

        when(assessments.findById(20L)).thenReturn(Optional.of(closed));
        when(assessments.save(any(Assessment.class))).thenAnswer(inv -> inv.getArgument(0));

        ApiException toDraft = assertThrows(ApiException.class,
                () -> service.setStatus(owner, 20L, AssessmentStatus.DRAFT));
        assertEquals(HttpStatus.CONFLICT, toDraft.getStatus());

        AssessmentResponse reopened = service.setStatus(owner, 20L, AssessmentStatus.PUBLISHED);
        assertEquals(AssessmentStatus.PUBLISHED, reopened.status());
    }
}
