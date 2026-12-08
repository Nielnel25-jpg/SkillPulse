package com.csit321g4.miljuanat.skillpulse.service;

import com.csit321g4.miljuanat.skillpulse.dto.UserDtos.CreateUserRequest;
import com.csit321g4.miljuanat.skillpulse.dto.UserDtos.UpdateUserRequest;
import com.csit321g4.miljuanat.skillpulse.dto.UserDtos.UserResponse;
import com.csit321g4.miljuanat.skillpulse.entity.Admin;
import com.csit321g4.miljuanat.skillpulse.entity.Assessment;
import com.csit321g4.miljuanat.skillpulse.entity.Classroom;
import com.csit321g4.miljuanat.skillpulse.entity.Instructor;
import com.csit321g4.miljuanat.skillpulse.entity.Student;
import com.csit321g4.miljuanat.skillpulse.entity.User;
import com.csit321g4.miljuanat.skillpulse.enums.Role;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.repository.AssessmentRepository;
import com.csit321g4.miljuanat.skillpulse.repository.ClassroomRepository;
import com.csit321g4.miljuanat.skillpulse.repository.CompetencyMasteryRepository;
import com.csit321g4.miljuanat.skillpulse.repository.EnrollmentRepository;
import com.csit321g4.miljuanat.skillpulse.repository.SubmissionRepository;
import com.csit321g4.miljuanat.skillpulse.repository.UserRepository;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UserService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final SubmissionRepository submissions;
    private final CompetencyMasteryRepository masteries;
    private final AssessmentRepository assessments;
    private final ClassroomRepository classrooms;
    private final EnrollmentRepository enrollments;

    public UserService(
            UserRepository users,
            PasswordEncoder encoder,
            SubmissionRepository submissions,
            CompetencyMasteryRepository masteries,
            AssessmentRepository assessments,
            ClassroomRepository classrooms,
            EnrollmentRepository enrollments) {
        this.users = users;
        this.encoder = encoder;
        this.submissions = submissions;
        this.masteries = masteries;
        this.assessments = assessments;
        this.classrooms = classrooms;
        this.enrollments = enrollments;
    }

    public UserResponse create(CreateUserRequest req) {
        if (req.fullName() == null || req.fullName().isBlank()) {
            throw ApiException.badRequest("Full name is required");
        }
        String email = normalizeAndValidateEmail(req.email());
        validatePassword(req.password());
        if (req.role() == null) {
            throw ApiException.badRequest("Role is required");
        }
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("Email already in use");
        }
        User user = switch (req.role()) {
            case STUDENT -> {
                Student s = new Student();
                s.setStudentNumber(trimOrNull(req.studentNumber()));
                yield s;
            }
            case INSTRUCTOR -> {
                Instructor i = new Instructor();
                i.setDepartment(trimOrNull(req.department()));
                yield i;
            }
            case ADMIN -> new Admin();
        };
        user.setFullName(req.fullName().trim());
        user.setEmail(email);
        user.setPasswordHash(encoder.encode(req.password()));
        return toResponse(users.save(user));
    }

    @Transactional(readOnly = true)
    public List<UserResponse> list(Role role) {
        List<User> found = role == null ? users.findAll() : users.findByRoleOrderByFullNameAsc(role);
        return found.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return toResponse(find(id));
    }

    public UserResponse update(Long id, UpdateUserRequest req) {
        User user = find(id);
        if (req.fullName() != null) {
            if (req.fullName().isBlank()) {
                throw ApiException.badRequest("Full name must not be blank");
            }
            user.setFullName(req.fullName().trim());
        }
        if (req.email() != null) {
            String email = normalizeAndValidateEmail(req.email());
            if (!email.equalsIgnoreCase(user.getEmail())) {
                if (users.existsByEmailIgnoreCase(email)) {
                    throw ApiException.conflict("Email already in use");
                }
                user.setEmail(email);
            }
        }
        if (req.password() != null) {
            validatePassword(req.password());
            user.setPasswordHash(encoder.encode(req.password()));
        }
        if (user instanceof Student s && req.studentNumber() != null) {
            s.setStudentNumber(req.studentNumber().trim());
        }
        if (user instanceof Instructor i && req.department() != null) {
            i.setDepartment(req.department().trim());
        }
        return toResponse(user);
    }

    public UserResponse setActive(Long id, boolean active) {
        User user = find(id);
        user.setActive(active);
        return toResponse(user);
    }

    /** Removes the user and dependent records completely. Cannot be undone. */
    public void deletePermanently(Long id) {
        User user = find(id);
        if (user instanceof Student) {
            masteries.deleteByStudentId(id);
            submissions.deleteByStudentId(id);
            enrollments.deleteByStudentId(id);
        } else if (user instanceof Instructor) {
            List<Assessment> owned = assessments.findByInstructorIdOrderByCreatedAtDesc(id);
            for (Assessment a : owned) {
                submissions.deleteByAssessmentId(a.getId());
                assessments.delete(a);
            }
            for (Classroom c : classrooms.findByInstructorIdOrderByCreatedAtDesc(id)) {
                enrollments.deleteByClassroomId(c.getId());
                classrooms.delete(c);
            }
        }
        users.delete(user);
    }

    private String normalizeAndValidateEmail(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw ApiException.badRequest("Email is required");
        }
        String email = rawEmail.trim().toLowerCase();
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw ApiException.badRequest("Email must be a valid email address");
        }
        return email;
    }

    private void validatePassword(String password) {
        if (password == null || password.isBlank() || password.length() < 8) {
            throw ApiException.badRequest("Password must be at least 8 non-blank characters");
        }
    }

    private static String trimOrNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private User find(Long id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("User " + id + " not found"));
    }

    private UserResponse toResponse(User u) {
        String studentNumber = u instanceof Student s ? s.getStudentNumber() : null;
        String department = u instanceof Instructor i ? i.getDepartment() : null;
        return new UserResponse(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.isActive(),
                u.getCreatedAt(), studentNumber, department);
    }
}
