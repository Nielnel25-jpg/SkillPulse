package com.csit321g4.miljuanat.skillpulse.controller;

import com.csit321g4.miljuanat.skillpulse.entity.AuditLog;
import com.csit321g4.miljuanat.skillpulse.enums.Role;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.service.AuditLogService;
import com.csit321g4.miljuanat.skillpulse.service.AuthGuard;
import com.csit321g4.miljuanat.skillpulse.service.SystemSettingService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminSystemController {

    private final AuditLogService auditLogService;
    private final SystemSettingService settingService;
    private final AuthGuard guard;

    public AdminSystemController(AuditLogService auditLogService, SystemSettingService settingService, AuthGuard guard) {
        this.auditLogService = auditLogService;
        this.settingService = settingService;
        this.guard = guard;
    }

    @GetMapping("/audit-logs")
    public List<AuditLog> getAuditLogs(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String performedBy,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) Integer limit) {
        guard.require(auth, Role.ADMIN);
        Instant fromTs = parseInstant(from, false);
        Instant toTs = parseInstant(to, true);
        return auditLogService.filter(action, performedBy, entityType, fromTs, toTs, limit);
    }

    @GetMapping("/settings")
    public Map<String, String> getSettings(@RequestHeader(value = "Authorization", required = false) String auth) {
        guard.require(auth, Role.ADMIN);
        return settingService.getAllWithDefaults();
    }

    @PutMapping("/settings")
    public Map<String, String> updateSettings(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @RequestBody Map<String, String> newSettings) {
        var user = guard.require(auth, Role.ADMIN);
        Map<String, String> updated = settingService.updateSettings(newSettings);
        auditLogService.log("SETTINGS_UPDATE", user.getEmail(), "SYSTEM", "Updated thresholds/settings: " + newSettings);
        return updated;
    }

    private static Instant parseInstant(String raw, boolean endOfDay) {
        if (raw == null || raw.isBlank()) return null;
        String trimmed = raw.trim();
        try {
            return Instant.parse(trimmed);
        } catch (DateTimeParseException ignored) {
            try {
                LocalDate date = LocalDate.parse(trimmed);
                return endOfDay
                        ? date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusNanos(1)
                        : date.atStartOfDay(ZoneOffset.UTC).toInstant();
            } catch (DateTimeParseException ex) {
                throw ApiException.badRequest("Invalid date/timestamp format: " + raw);
            }
        }
    }
}
