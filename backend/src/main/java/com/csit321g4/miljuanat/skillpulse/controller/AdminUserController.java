package com.csit321g4.miljuanat.skillpulse.controller;

import com.csit321g4.miljuanat.skillpulse.dto.AssessmentDtos.BulkImportResult;
import com.csit321g4.miljuanat.skillpulse.dto.UserDtos.ActiveStatusRequest;
import com.csit321g4.miljuanat.skillpulse.dto.UserDtos.CreateUserRequest;
import com.csit321g4.miljuanat.skillpulse.dto.UserDtos.UpdateUserRequest;
import com.csit321g4.miljuanat.skillpulse.dto.UserDtos.UserResponse;
import com.csit321g4.miljuanat.skillpulse.entity.User;
import com.csit321g4.miljuanat.skillpulse.enums.Role;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.service.AuditLogService;
import com.csit321g4.miljuanat.skillpulse.service.AuthGuard;
import com.csit321g4.miljuanat.skillpulse.service.UserService;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final UserService userService;
    private final AuthGuard guard;
    private final AuditLogService auditLog;

    public AdminUserController(UserService userService, AuthGuard guard, AuditLogService auditLog) {
        this.userService = userService;
        this.guard = guard;
        this.auditLog = auditLog;
    }

    /** POST /api/admin/users - create a Student, Instructor or Admin account. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@RequestHeader(value = "Authorization", required = false) String auth,
                               @Valid @RequestBody CreateUserRequest req) {
        var user = guard.require(auth, Role.ADMIN);
        UserResponse res = userService.create(req);
        auditLog.log("USER_CREATE", user.getEmail(), "USER", "Created " + req.role() + " user: " + req.email());
        return res;
    }

    /** GET /api/admin/users?role=STUDENT - list users, optionally by role. */
    @GetMapping
    public List<UserResponse> list(@RequestHeader(value = "Authorization", required = false) String auth,
                                   @RequestParam(required = false) Role role) {
        guard.require(auth, Role.ADMIN);
        return userService.list(role);
    }

    @GetMapping("/{id}")
    public UserResponse get(@RequestHeader(value = "Authorization", required = false) String auth,
                            @PathVariable Long id) {
        User caller = guard.require(auth);
        requireSelfOrAdmin(caller, id);
        return userService.get(id);
    }

    @PutMapping("/{id}")
    public UserResponse update(@RequestHeader(value = "Authorization", required = false) String auth,
                               @PathVariable Long id, @Valid @RequestBody UpdateUserRequest req) {
        User caller = guard.require(auth);
        requireSelfOrAdmin(caller, id);
        UserResponse res = userService.update(id, req);
        auditLog.log("USER_UPDATE", caller.getEmail(), "USER", "Updated profile for user #" + id);
        return res;
    }

    @PatchMapping("/{id}/active")
    public UserResponse setActive(@RequestHeader(value = "Authorization", required = false) String auth,
                                  @PathVariable Long id,
                                  @Valid @RequestBody ActiveStatusRequest req) {
        User admin = guard.require(auth, Role.ADMIN);
        boolean active = Boolean.TRUE.equals(req.active());
        UserResponse res = userService.setActive(id, active);
        auditLog.log(active ? "USER_ACTIVATE" : "USER_DEACTIVATE", admin.getEmail(), "USER",
                (active ? "Activated" : "Deactivated") + " user #" + id);
        return res;
    }

    /** DELETE = deactivate (soft delete) so historical responses stay intact. */
    @DeleteMapping("/{id}")
    public UserResponse deactivate(@RequestHeader(value = "Authorization", required = false) String auth,
                                   @PathVariable Long id) {
        var user = guard.require(auth, Role.ADMIN);
        UserResponse res = userService.setActive(id, false);
        auditLog.log("USER_DEACTIVATE", user.getEmail(), "USER", "Deactivated user #" + id);
        return res;
    }

    /** DELETE /api/admin/users/{id}/permanent - removes the user completely. */
    @DeleteMapping("/{id}/permanent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePermanently(@RequestHeader(value = "Authorization", required = false) String auth,
                                  @PathVariable Long id) {
        var user = guard.require(auth, Role.ADMIN);
        userService.deletePermanently(id);
        auditLog.log("USER_DELETE_PERMANENT", user.getEmail(), "USER", "Permanently deleted user #" + id);
    }

    /** Bulk CSV Import endpoint (BE-23). */
    @PostMapping("/bulk-import")
    public BulkImportResult bulkImport(@RequestHeader(value = "Authorization", required = false) String auth,
                                       @RequestBody String csvContent) {
        var admin = guard.require(auth, Role.ADMIN);
        int created = 0, skipped = 0;
        List<String> messages = new ArrayList<>();
        String[] lines = csvContent.split("\\r?\\n");

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            List<String> parts = parseCsvLine(line);
            if (i == 0 && !parts.isEmpty() && parts.get(0).equalsIgnoreCase("fullname")) continue;
            if (parts.size() < 4) {
                skipped++;
                messages.add("Line " + (i + 1) + ": insufficient columns (expected: fullName,email,password,role,[extra])");
                continue;
            }
            try {
                String fullName = parts.get(0).trim();
                String email = parts.get(1).trim();
                String password = parts.get(2).trim();
                Role role = Role.valueOf(parts.get(3).trim().toUpperCase());
                String extra = parts.size() > 4 ? parts.get(4).trim() : null;
                String studentNumber = role == Role.STUDENT ? extra : null;
                String department = role == Role.INSTRUCTOR ? extra : null;

                userService.create(new CreateUserRequest(fullName, email, password, role, studentNumber, department));
                created++;
            } catch (Exception e) {
                skipped++;
                messages.add("Line " + (i + 1) + ": " + e.getMessage());
            }
        }
        auditLog.log("USER_BULK_IMPORT", admin.getEmail(), "USER", "Bulk imported " + created + " users (" + skipped + " skipped)");
        return new BulkImportResult(created, skipped, messages);
    }

    private static void requireSelfOrAdmin(User caller, Long targetId) {
        if (caller.getRole() != Role.ADMIN && !caller.getId().equals(targetId)) {
            throw ApiException.forbidden("You do not have access to this user");
        }
    }

    /** Parses a single CSV line respecting double-quoted fields and escaped quotes (""). */
    public static List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else if (ch == '"') {
                inQuotes = true;
            } else if (ch == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        fields.add(current.toString());
        return fields;
    }
}
