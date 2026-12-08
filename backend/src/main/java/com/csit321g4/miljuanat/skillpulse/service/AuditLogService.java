package com.csit321g4.miljuanat.skillpulse.service;

import com.csit321g4.miljuanat.skillpulse.entity.AuditLog;
import com.csit321g4.miljuanat.skillpulse.repository.AuditLogRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

@Service
@Transactional
public class AuditLogService {

    public static final String AUDIT_LOGGED_ATTR = "skillpulse.auditLogged";

    private final AuditLogRepository auditLogs;

    public AuditLogService(AuditLogRepository auditLogs) {
        this.auditLogs = auditLogs;
    }

    public void log(String action, String performedBy, String entityType, String details) {
        try {
            AuditLog log = new AuditLog(action, performedBy, entityType, details);
            auditLogs.save(log);
            RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                attrs.setAttribute(AUDIT_LOGGED_ATTR, Boolean.TRUE, RequestAttributes.SCOPE_REQUEST);
            }
        } catch (Exception e) {
            // Keep business operation safe from logging errors
        }
    }

    @Transactional(readOnly = true)
    public List<AuditLog> listRecent() {
        return auditLogs.findTop100ByOrderByTimestampDesc();
    }

    @Transactional(readOnly = true)
    public List<AuditLog> filter(
            String action,
            String performedBy,
            String entityType,
            Instant from,
            Instant to,
            Integer limit) {
        int safeLimit = limit == null ? 100 : Math.max(1, Math.min(limit, 500));
        return auditLogs.findFiltered(
                blankToNull(action),
                blankToNull(performedBy),
                blankToNull(entityType),
                from,
                to,
                PageRequest.of(0, safeLimit));
    }

    private static String blankToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
