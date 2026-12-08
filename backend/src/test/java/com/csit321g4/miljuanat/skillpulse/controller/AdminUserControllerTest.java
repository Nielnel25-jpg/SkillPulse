package com.csit321g4.miljuanat.skillpulse.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.csit321g4.miljuanat.skillpulse.dto.AssessmentDtos.BulkImportResult;
import com.csit321g4.miljuanat.skillpulse.dto.UserDtos.*;
import com.csit321g4.miljuanat.skillpulse.entity.Admin;
import com.csit321g4.miljuanat.skillpulse.entity.Student;
import com.csit321g4.miljuanat.skillpulse.enums.Role;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.service.AuditLogService;
import com.csit321g4.miljuanat.skillpulse.service.AuthGuard;
import com.csit321g4.miljuanat.skillpulse.service.UserService;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AdminUserControllerTest {

    @Mock private UserService userService;
    @Mock private AuthGuard guard;
    @Mock private AuditLogService auditLog;

    private AdminUserController controller;

    @BeforeEach
    void setUp() {
        controller = new AdminUserController(userService, guard, auditLog);
    }

    @Test
    void nonAdminCannotReadOrUpdateAnotherUser() {
        Student caller = new Student();
        ReflectionTestUtils.setField(caller, "id", 10L);
        caller.setEmail("s1@skillpulse.edu");
        when(guard.require("Bearer tok")).thenReturn(caller);

        ApiException getEx = assertThrows(ApiException.class, () -> controller.get("Bearer tok", 1L));
        assertEquals(HttpStatus.FORBIDDEN, getEx.getStatus());

        ApiException putEx = assertThrows(ApiException.class,
                () -> controller.update("Bearer tok", 1L, new UpdateUserRequest("Hacker", null, null, null, null)));
        assertEquals(HttpStatus.FORBIDDEN, putEx.getStatus());
        verify(userService, never()).update(any(), any());
    }

    @Test
    void userCanReadAndUpdateSelfAndAdminCanAccessAnyone() {
        Student self = new Student();
        ReflectionTestUtils.setField(self, "id", 10L);
        self.setEmail("s1@skillpulse.edu");
        when(guard.require("Bearer self")).thenReturn(self);

        UserResponse expected = new UserResponse(10L, "Ada", "s1@skillpulse.edu", Role.STUDENT, true, Instant.now(), "2024", null);
        when(userService.get(10L)).thenReturn(expected);
        when(userService.update(eq(10L), any())).thenReturn(expected);

        assertEquals(expected, controller.get("Bearer self", 10L));
        assertEquals(expected, controller.update("Bearer self", 10L, new UpdateUserRequest("Ada", null, null, null, null)));

        Admin admin = new Admin();
        ReflectionTestUtils.setField(admin, "id", 1L);
        admin.setEmail("admin@skillpulse.edu");
        when(guard.require("Bearer admin")).thenReturn(admin);
        when(userService.get(10L)).thenReturn(expected);

        assertEquals(expected, controller.get("Bearer admin", 10L));
    }

    @Test
    void setActiveTogglesStatusAndLogs() {
        Admin admin = new Admin();
        ReflectionTestUtils.setField(admin, "id", 1L);
        admin.setEmail("admin@skillpulse.edu");
        when(guard.require("Bearer admin", Role.ADMIN)).thenReturn(admin);

        UserResponse reactivated = new UserResponse(5L, "Bob", "bob@skillpulse.edu", Role.STUDENT, true, Instant.now(), null, null);
        when(userService.setActive(5L, true)).thenReturn(reactivated);

        UserResponse res = controller.setActive("Bearer admin", 5L, new ActiveStatusRequest(true));
        assertTrue(res.active());
        verify(auditLog).log(eq("USER_ACTIVATE"), eq("admin@skillpulse.edu"), eq("USER"), contains("#5"));
    }

    @Test
    void bulkImportParsesQuotedCommasAndSkipsInvalidRows() {
        Admin admin = new Admin();
        ReflectionTestUtils.setField(admin, "id", 1L);
        admin.setEmail("admin@skillpulse.edu");
        when(guard.require("Bearer admin", Role.ADMIN)).thenReturn(admin);
        when(userService.create(any())).thenAnswer(inv -> {
            CreateUserRequest req = inv.getArgument(0);
            if ("bad-email".equals(req.email())) {
                throw ApiException.badRequest("Email must be a valid email address");
            }
            return new UserResponse(2L, req.fullName(), req.email(), req.role(), true, Instant.now(), req.studentNumber(), req.department());
        });

        String csv = """
                fullName,email,password,role,extra
                "Doe, Jane",jane@skillpulse.edu,password123,INSTRUCTOR,"Computer Science, AI"
                Bad Row,bad-email,password123,STUDENT
                OnlyTwo,cols
                """;

        BulkImportResult result = controller.bulkImport("Bearer admin", csv);
        assertEquals(1, result.createdCount());
        assertEquals(2, result.skippedCount());
        verify(userService).create(argThat(r ->
                "Doe, Jane".equals(r.fullName()) && "Computer Science, AI".equals(r.department())));
    }
}
