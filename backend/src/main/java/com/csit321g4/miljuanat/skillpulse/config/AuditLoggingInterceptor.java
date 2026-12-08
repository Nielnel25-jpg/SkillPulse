package com.csit321g4.miljuanat.skillpulse.config;

import com.csit321g4.miljuanat.skillpulse.entity.User;
import com.csit321g4.miljuanat.skillpulse.repository.UserRepository;
import com.csit321g4.miljuanat.skillpulse.service.AuditLogService;
import com.csit321g4.miljuanat.skillpulse.service.TokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Set;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Automatically records an audit log entry for successful mutating API calls
 * that did not already record a more specific domain audit event.
 */
@Component
public class AuditLoggingInterceptor implements HandlerInterceptor {

    private static final Set<String> MUTATING_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final AuditLogService auditLogService;
    private final TokenService tokenService;
    private final UserRepository users;

    public AuditLoggingInterceptor(
            AuditLogService auditLogService,
            TokenService tokenService,
            UserRepository users) {
        this.auditLogService = auditLogService;
        this.tokenService = tokenService;
        this.users = users;
    }

    @Override
    public void afterCompletion(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull Object handler,
            @Nullable Exception ex) {
        String method = request.getMethod();
        if (!MUTATING_METHODS.contains(method)) return;
        if (ex != null || response.getStatus() >= 400) return;
        if (Boolean.TRUE.equals(request.getAttribute(AuditLogService.AUDIT_LOGGED_ATTR))) return;

        String path = request.getRequestURI();
        if (path == null || path.startsWith("/api/auth/login") || path.startsWith("/api/auth/forgot-password/verify")) {
            return;
        }

        String actor = resolveActor(request.getHeader("Authorization"));
        String entityType = resolveEntityType(path);
        String action = entityType + "_" + method;
        String details = method + " " + path + " (HTTP " + response.getStatus() + ")";
        auditLogService.log(action, actor, entityType, details);
    }

    private String resolveActor(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return "anonymous";
        }
        try {
            long userId = tokenService.verifyAndExtractUserId(authHeader.substring(7).trim());
            return users.findById(userId).map(User::getEmail).orElse("user#" + userId);
        } catch (Exception e) {
            return "anonymous";
        }
    }

    private static String resolveEntityType(String path) {
        String stripped = path.startsWith("/api/") ? path.substring(5) : path;
        if (stripped.startsWith("admin/users")) return "USER";
        if (stripped.startsWith("admin/settings")) return "SYSTEM";
        if (stripped.startsWith("admin/")) return "ADMIN";
        int slash = stripped.indexOf('/');
        String segment = slash > 0 ? stripped.substring(0, slash) : stripped;
        return segment.isEmpty() ? "SYSTEM" : segment.toUpperCase();
    }
}
