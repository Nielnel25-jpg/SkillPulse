package com.csit321g4.miljuanat.skillpulse.service;

import com.csit321g4.miljuanat.skillpulse.dto.AuthDtos.*;
import com.csit321g4.miljuanat.skillpulse.dto.UserDtos.CreateUserRequest;
import com.csit321g4.miljuanat.skillpulse.dto.UserDtos.UserResponse;
import com.csit321g4.miljuanat.skillpulse.entity.User;
import com.csit321g4.miljuanat.skillpulse.enums.Role;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final UserService userService;
    private final TokenService tokenService;
    private final SystemSettingService systemSettingService;
    private final AuditLogService auditLogService;

    public AuthService(
            UserRepository users,
            PasswordEncoder encoder,
            UserService userService,
            TokenService tokenService,
            SystemSettingService systemSettingService,
            AuditLogService auditLogService) {
        this.users = users;
        this.encoder = encoder;
        this.userService = userService;
        this.tokenService = tokenService;
        this.systemSettingService = systemSettingService;
        this.auditLogService = auditLogService;
    }

    /** Public self-registration for students and instructors. Admins cannot self-register. */
    public UserResponse register(RegisterRequest req) {
        if (!systemSettingService.isSelfRegistrationAllowed()) {
            throw ApiException.forbidden("Self-registration is currently disabled");
        }
        if (req.role() == Role.ADMIN) {
            throw ApiException.badRequest("Self-registration as ADMIN is not allowed");
        }
        return userService.create(new CreateUserRequest(
                req.fullName() != null ? req.fullName().trim() : "",
                req.email() != null ? req.email().trim().toLowerCase() : "",
                req.password(),
                req.role(),
                req.studentNumber() != null ? req.studentNumber().trim() : null,
                req.department() != null ? req.department().trim() : null));
    }

    /** Verifies email and password, returning an HMAC-signed bearer token. */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest req) {
        String cleanEmail = req.email() == null ? "" : req.email().trim();
        User user = users.findByEmailIgnoreCase(cleanEmail)
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        if (!user.isActive()) throw ApiException.unauthorized("Account is deactivated");
        if (!encoder.matches(req.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid email or password");
        }
        String token = tokenService.issue(user);
        return new LoginResponse(token, user.getId(), user.getFullName(), user.getEmail(), user.getRole());
    }

    /** Forgot password step 1: checks that the email belongs to an active account. */
    @Transactional(readOnly = true)
    public MessageResponse verifyResetEmail(ForgotPasswordVerifyRequest req) {
        findResettableUser(req.email());
        return new MessageResponse("Email verified. You can now set a new password.");
    }

    /** Forgot password step 2: sets a new password for an existing, active account. */
    public MessageResponse resetPassword(ForgotPasswordResetRequest req) {
        User user = findResettableUser(req.email());
        user.setPasswordHash(encoder.encode(req.newPassword()));
        users.save(user);
        auditLogService.log("PASSWORD_RESET", user.getEmail(), "User",
                "Password reset via forgot password for user id " + user.getId());
        return new MessageResponse("Password updated. You can now sign in with your new password.");
    }

    /** Authenticated password change: verifies the user's current password before updating. */
    public MessageResponse changePassword(User user, ChangePasswordRequest req) {
        if (!encoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("Current password is incorrect");
        }
        if (encoder.matches(req.newPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("New password must be different from your current password");
        }
        user.setPasswordHash(encoder.encode(req.newPassword()));
        users.save(user);
        auditLogService.log("PASSWORD_CHANGE", user.getEmail(), "User",
                "Changed account password for user id " + user.getId());
        return new MessageResponse("Password changed successfully.");
    }

    private User findResettableUser(String email) {
        String cleanEmail = email == null ? "" : email.trim();
        User user = users.findByEmailIgnoreCase(cleanEmail)
                .orElseThrow(() -> ApiException.notFound("No account found with this email"));
        if (!user.isActive()) throw ApiException.forbidden("Account is deactivated");
        return user;
    }
}
