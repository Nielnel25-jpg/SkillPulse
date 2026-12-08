package com.csit321g4.miljuanat.skillpulse.service;

import com.csit321g4.miljuanat.skillpulse.dto.ClassroomDtos.*;
import com.csit321g4.miljuanat.skillpulse.entity.*;
import com.csit321g4.miljuanat.skillpulse.enums.Role;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.repository.AssessmentRepository;
import com.csit321g4.miljuanat.skillpulse.repository.ClassroomRepository;
import com.csit321g4.miljuanat.skillpulse.repository.EnrollmentRepository;
import java.security.SecureRandom;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ClassroomService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]{3,32}$");
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ClassroomRepository classrooms;
    private final EnrollmentRepository enrollments;
    private final AssessmentRepository assessments;
    private final AuditLogService auditLog;

    public ClassroomService(
            ClassroomRepository classrooms,
            EnrollmentRepository enrollments,
            AssessmentRepository assessments,
            AuditLogService auditLog) {
        this.classrooms = classrooms;
        this.enrollments = enrollments;
        this.assessments = assessments;
        this.auditLog = auditLog;
    }

    public ClassroomResponse create(Instructor owner, CreateClassroomRequest req) {
        if (req.name() == null || req.name().isBlank()) {
            throw ApiException.badRequest("Class name is required");
        }
        String code;
        if (req.code() != null && !req.code().isBlank()) {
            code = req.code().trim().toUpperCase();
            if (!CODE_PATTERN.matcher(code).matches()) {
                throw ApiException.badRequest("Class code must be 3-32 uppercase letters, numbers, '-' or '_'");
            }
            if (classrooms.existsByCodeIgnoreCase(code)) {
                throw ApiException.conflict("Class code already in use: " + code);
            }
        } else {
            code = generateUniqueCode();
        }

        Classroom c = new Classroom();
        c.setName(req.name().trim());
        c.setCode(code);
        c.setDescription(req.description() != null && !req.description().isBlank() ? req.description().trim() : null);
        c.setInstructor(owner);
        Classroom saved = classrooms.save(c);
        auditLog.log("CLASS_CREATE", owner.getEmail(), "CLASS", "Created class: " + saved.getName() + " (" + saved.getCode() + ")");
        return toResponse(saved, null, null);
    }

    @Transactional(readOnly = true)
    public List<ClassroomResponse> listMine(Instructor owner) {
        return classrooms.findByInstructorIdOrderByCreatedAtDesc(owner.getId()).stream()
                .map(c -> toResponse(c, null, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ClassroomResponse> listAvailable(Student student) {
        return classrooms.findByActiveTrueOrderByCreatedAtDesc().stream()
                .map(c -> toResponse(c, enrollments.existsByClassroomIdAndStudentId(c.getId(), student.getId()), null))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ClassroomResponse> listEnrolled(Student student) {
        return enrollments.findByStudentIdOrderByEnrolledAtDesc(student.getId()).stream()
                .map(e -> toResponse(e.getClassroom(), true, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public ClassroomResponse getDetail(User viewer, Long id) {
        Classroom c = find(id);
        if (viewer.getRole() == Role.STUDENT) {
            boolean isEnrolled = enrollments.existsByClassroomIdAndStudentId(id, viewer.getId());
            return toResponse(c, isEnrolled, null);
        }
        if (viewer.getRole() == Role.INSTRUCTOR) {
            requireOwner(viewer, c);
        }
        List<EnrolledStudentResponse> roster = enrollments.findByClassroomIdOrderByEnrolledAtAsc(id).stream()
                .map(e -> new EnrolledStudentResponse(
                        e.getStudent().getId(),
                        e.getStudent().getFullName(),
                        e.getStudent().getEmail(),
                        e.getStudent().getStudentNumber(),
                        e.getEnrolledAt()))
                .toList();
        return toResponse(c, null, roster);
    }

    public ClassroomResponse update(Instructor owner, Long id, UpdateClassroomRequest req) {
        Classroom c = find(id);
        requireOwner(owner, c);
        if (req.name() != null) {
            if (req.name().isBlank()) {
                throw ApiException.badRequest("Class name must not be blank");
            }
            c.setName(req.name().trim());
        }
        if (req.description() != null) {
            String desc = req.description().trim();
            c.setDescription(desc.isEmpty() ? null : desc);
        }
        if (req.active() != null) {
            c.setActive(req.active());
        }
        Classroom saved = classrooms.save(c);
        auditLog.log("CLASS_UPDATE", owner.getEmail(), "CLASS", "Updated class #" + id);
        return toResponse(saved, null, null);
    }

    public void delete(Instructor owner, Long id) {
        Classroom c = find(id);
        requireOwner(owner, c);
        for (Assessment a : assessments.findByClassroomId(id)) {
            a.setClassroom(null);
            assessments.save(a);
        }
        enrollments.deleteByClassroomId(id);
        classrooms.delete(c);
        auditLog.log("CLASS_DELETE", owner.getEmail(), "CLASS", "Deleted class #" + id + " (" + c.getCode() + ")");
    }

    public ClassroomResponse enrollById(Student student, Long classroomId, String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            throw ApiException.badRequest("Class code is required");
        }
        Classroom c = find(classroomId);
        if (!c.getCode().equalsIgnoreCase(rawCode.trim())) {
            throw ApiException.badRequest("Invalid class join code");
        }
        return enroll(student, c);
    }

    public ClassroomResponse enrollByCode(Student student, String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            throw ApiException.badRequest("Class code is required");
        }
        String code = rawCode.trim().toUpperCase();
        Classroom c = classrooms.findByCodeIgnoreCase(code)
                .orElseThrow(() -> ApiException.notFound("No class found with code: " + code));
        return enroll(student, c);
    }

    private ClassroomResponse enroll(Student student, Classroom c) {
        if (!c.isActive()) {
            throw ApiException.conflict("This class is not open for enrollment");
        }
        if (enrollments.existsByClassroomIdAndStudentId(c.getId(), student.getId())) {
            throw ApiException.conflict("You are already enrolled in this class");
        }
        Enrollment e = new Enrollment();
        e.setClassroom(c);
        e.setStudent(student);
        enrollments.save(e);
        auditLog.log("CLASS_ENROLL", student.getEmail(), "CLASS", "Enrolled in class #" + c.getId() + " (" + c.getCode() + ")");
        return toResponse(c, true, null);
    }

    public void unenroll(Student student, Long classroomId) {
        Enrollment e = enrollments.findByClassroomIdAndStudentId(classroomId, student.getId())
                .orElseThrow(() -> ApiException.notFound("You are not enrolled in this class"));
        enrollments.delete(e);
        auditLog.log("CLASS_UNENROLL", student.getEmail(), "CLASS", "Unenrolled from class #" + classroomId);
    }

    public void removeStudent(Instructor owner, Long classroomId, Long studentId) {
        Classroom c = find(classroomId);
        requireOwner(owner, c);
        Enrollment e = enrollments.findByClassroomIdAndStudentId(classroomId, studentId)
                .orElseThrow(() -> ApiException.notFound("Student is not enrolled in this class"));
        enrollments.delete(e);
        auditLog.log("ENROLLMENT_REMOVE", owner.getEmail(), "CLASS", "Removed student #" + studentId + " from class #" + classroomId);
    }

    private Classroom find(Long id) {
        return classrooms.findById(id).orElseThrow(() -> ApiException.notFound("Class not found"));
    }

    private static void requireOwner(User viewer, Classroom c) {
        if (viewer.getRole() != Role.INSTRUCTOR || !c.getInstructor().getId().equals(viewer.getId())) {
            throw ApiException.forbidden("You do not own this class");
        }
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            }
            String candidate = sb.toString();
            if (!classrooms.existsByCodeIgnoreCase(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Failed to generate unique class code");
    }

    private ClassroomResponse toResponse(Classroom c, Boolean enrolled, List<EnrolledStudentResponse> students) {
        String visibleCode = Boolean.FALSE.equals(enrolled) ? null : c.getCode();
        return new ClassroomResponse(
                c.getId(),
                c.getName(),
                visibleCode,
                c.getDescription(),
                c.getInstructor().getId(),
                c.getInstructor().getFullName(),
                c.isActive(),
                c.getCreatedAt(),
                enrollments.countByClassroomId(c.getId()),
                assessments.countByClassroomId(c.getId()),
                enrolled,
                students);
    }
}
