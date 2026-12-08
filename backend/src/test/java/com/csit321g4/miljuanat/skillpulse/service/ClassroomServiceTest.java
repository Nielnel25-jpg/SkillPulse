package com.csit321g4.miljuanat.skillpulse.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.csit321g4.miljuanat.skillpulse.dto.ClassroomDtos.*;
import com.csit321g4.miljuanat.skillpulse.entity.*;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.repository.AssessmentRepository;
import com.csit321g4.miljuanat.skillpulse.repository.ClassroomRepository;
import com.csit321g4.miljuanat.skillpulse.repository.EnrollmentRepository;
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
class ClassroomServiceTest {

    @Mock private ClassroomRepository classrooms;
    @Mock private EnrollmentRepository enrollments;
    @Mock private AssessmentRepository assessments;
    @Mock private AuditLogService auditLog;

    private ClassroomService service;

    @BeforeEach
    void setUp() {
        service = new ClassroomService(classrooms, enrollments, assessments, auditLog);
    }

    @Test
    void instructorCanCreateMultipleClassesAndDuplicateCodeIsRejected() {
        Instructor owner = new Instructor();
        ReflectionTestUtils.setField(owner, "id", 2L);
        owner.setFullName("Prof. Turing");
        owner.setEmail("prof@skillpulse.edu");

        when(classrooms.existsByCodeIgnoreCase("CS101")).thenReturn(false);
        when(classrooms.existsByCodeIgnoreCase(argThat(c -> !"CS101".equalsIgnoreCase(c)))).thenReturn(false);
        when(classrooms.save(any(Classroom.class))).thenAnswer(inv -> {
            Classroom c = inv.getArgument(0);
            ReflectionTestUtils.setField(c, "id", c.getCode().equals("CS101") ? 10L : 11L);
            return c;
        });

        ClassroomResponse first = service.create(owner, new CreateClassroomRequest("CS 101", "cs101", "Intro"));
        assertEquals("CS101", first.code());
        assertEquals(10L, first.id());

        ClassroomResponse second = service.create(owner, new CreateClassroomRequest("CS 202", null, "Advanced"));
        assertNotNull(second.code());
        assertEquals(6, second.code().length());

        when(classrooms.existsByCodeIgnoreCase("CS101")).thenReturn(true);
        ApiException dup = assertThrows(ApiException.class,
                () -> service.create(owner, new CreateClassroomRequest("Duplicate", "CS101", null)));
        assertEquals(HttpStatus.CONFLICT, dup.getStatus());
    }

    @Test
    void studentCanEnrollByCodeAndUnenrollWithGuards() {
        Instructor owner = new Instructor();
        ReflectionTestUtils.setField(owner, "id", 2L);
        owner.setFullName("Prof");

        Classroom active = new Classroom();
        ReflectionTestUtils.setField(active, "id", 10L);
        active.setName("CS 101");
        active.setCode("CS101");
        active.setInstructor(owner);
        active.setActive(true);

        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 5L);
        student.setEmail("ada@skillpulse.edu");

        when(classrooms.findByCodeIgnoreCase("CS101")).thenReturn(Optional.of(active));
        when(classrooms.findById(10L)).thenReturn(Optional.of(active));
        when(enrollments.existsByClassroomIdAndStudentId(10L, 5L)).thenReturn(false);
        when(enrollments.save(any(Enrollment.class))).thenAnswer(inv -> inv.getArgument(0));

        when(classrooms.findByActiveTrueOrderByCreatedAtDesc()).thenReturn(List.of(active));
        List<ClassroomResponse> beforeJoin = service.listAvailable(student);
        assertEquals(1, beforeJoin.size());
        assertNull(beforeJoin.get(0).code());

        ApiException wrongCode = assertThrows(ApiException.class, () -> service.enrollById(student, 10L, "WRONG"));
        assertEquals(HttpStatus.BAD_REQUEST, wrongCode.getStatus());

        ClassroomResponse joined = service.enrollByCode(student, " cs101 ");
        assertEquals(Boolean.TRUE, joined.enrolled());
        assertEquals("CS101", joined.code());

        when(enrollments.existsByClassroomIdAndStudentId(10L, 5L)).thenReturn(true);
        ApiException dup = assertThrows(ApiException.class, () -> service.enrollById(student, 10L, "CS101"));
        assertEquals(HttpStatus.CONFLICT, dup.getStatus());

        active.setActive(false);
        ApiException archived = assertThrows(ApiException.class, () -> service.enrollByCode(student, "CS101"));
        assertEquals(HttpStatus.CONFLICT, archived.getStatus());

        Enrollment existing = new Enrollment();
        existing.setClassroom(active);
        existing.setStudent(student);
        when(enrollments.findByClassroomIdAndStudentId(10L, 5L)).thenReturn(Optional.of(existing));
        service.unenroll(student, 10L);
        verify(enrollments).delete(existing);
    }

    @Test
    void nonOwnerCannotManageClassAndDeleteDetachesAssessments() {
        Instructor owner = new Instructor();
        ReflectionTestUtils.setField(owner, "id", 2L);
        owner.setEmail("owner@skillpulse.edu");

        Instructor other = new Instructor();
        ReflectionTestUtils.setField(other, "id", 99L);

        Classroom c = new Classroom();
        ReflectionTestUtils.setField(c, "id", 10L);
        c.setCode("CS101");
        c.setInstructor(owner);

        when(classrooms.findById(10L)).thenReturn(Optional.of(c));

        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.getDetail(other, 10L)).getStatus());
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.update(other, 10L, new UpdateClassroomRequest("X", null, null))).getStatus());
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.removeStudent(other, 10L, 5L)).getStatus());

        Assessment linked = new Assessment();
        linked.setClassroom(c);
        when(assessments.findByClassroomId(10L)).thenReturn(List.of(linked));

        service.delete(owner, 10L);
        assertNull(linked.getClassroom());
        verify(assessments).save(linked);
        verify(enrollments).deleteByClassroomId(10L);
        verify(classrooms).delete(c);
    }
}
