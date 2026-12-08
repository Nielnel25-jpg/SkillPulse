package com.csit321g4.miljuanat.skillpulse.controller;

import com.csit321g4.miljuanat.skillpulse.dto.AssessmentDtos.*;
import com.csit321g4.miljuanat.skillpulse.enums.Role;
import com.csit321g4.miljuanat.skillpulse.service.AuditLogService;
import com.csit321g4.miljuanat.skillpulse.service.AuthGuard;
import com.csit321g4.miljuanat.skillpulse.service.SkillService;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/skills")
public class SkillController {
    private final SkillService skills;
    private final AuthGuard guard;
    private final AuditLogService auditLog;

    public SkillController(SkillService skills, AuthGuard guard, AuditLogService auditLog) {
        this.skills = skills;
        this.guard = guard;
        this.auditLog = auditLog;
    }

    @GetMapping
    public List<SkillResponse> list(@RequestHeader(value = "Authorization", required = false) String auth) {
        guard.require(auth);
        return skills.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SkillResponse create(@RequestHeader(value = "Authorization", required = false) String auth,
                                @Valid @RequestBody SkillRequest req) {
        var user = guard.require(auth, Role.ADMIN, Role.INSTRUCTOR);
        SkillResponse res = skills.create(req);
        auditLog.log("SKILL_CREATE", user.getEmail(), "SKILL", "Created skill: " + req.name());
        return res;
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestHeader(value = "Authorization", required = false) String auth, @PathVariable Long id) {
        var user = guard.require(auth, Role.ADMIN);
        skills.delete(id);
        auditLog.log("SKILL_DELETE", user.getEmail(), "SKILL", "Deleted skill #" + id);
    }

    /** Bulk CSV Import for Skill Taxonomy (BE-23). format: Name,Description,ParentName */
    @PostMapping("/bulk-import")
    public BulkImportResult bulkImport(@RequestHeader(value = "Authorization", required = false) String auth,
                                       @RequestBody String csvContent) {
        var admin = guard.require(auth, Role.ADMIN);
        int created = 0, skipped = 0;
        List<String> messages = new ArrayList<>();
        String[] lines = csvContent.split("\\r?\\n");

        Map<String, Long> skillMap = new HashMap<>();
        for (SkillResponse s : skills.list()) {
            skillMap.put(s.name().toLowerCase(), s.id());
        }

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            List<String> parts = AdminUserController.parseCsvLine(line);
            if (i == 0 && !parts.isEmpty() && parts.get(0).trim().equalsIgnoreCase("name")) continue;
            if (parts.isEmpty()) continue;
            try {
                String name = parts.get(0).trim();
                String desc = parts.size() > 1 ? parts.get(1).trim() : null;
                String rawParentName = parts.size() > 2 ? parts.get(2).trim() : null;
                Long parentId = null;
                if (rawParentName != null && !rawParentName.isEmpty()) {
                    parentId = skillMap.get(rawParentName.toLowerCase());
                    if (parentId == null) {
                        skipped++;
                        messages.add("Line " + (i + 1) + ": parent skill not found: " + rawParentName);
                        continue;
                    }
                }

                SkillResponse s = skills.create(new SkillRequest(name, desc, parentId));
                skillMap.put(name.toLowerCase(), s.id());
                created++;
            } catch (Exception e) {
                skipped++;
                messages.add("Line " + (i + 1) + ": " + e.getMessage());
            }
        }
        auditLog.log("SKILL_BULK_IMPORT", admin.getEmail(), "SKILL", "Bulk imported " + created + " skills");
        return new BulkImportResult(created, skipped, messages);
    }
}
