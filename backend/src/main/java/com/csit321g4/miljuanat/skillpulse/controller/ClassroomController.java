package com.csit321g4.miljuanat.skillpulse.controller;

import com.csit321g4.miljuanat.skillpulse.dto.ClassroomDtos.*;
import com.csit321g4.miljuanat.skillpulse.entity.Instructor;
import com.csit321g4.miljuanat.skillpulse.entity.Student;
import com.csit321g4.miljuanat.skillpulse.enums.Role;
import com.csit321g4.miljuanat.skillpulse.service.AuthGuard;
import com.csit321g4.miljuanat.skillpulse.service.ClassroomService;
import com.csit321g4.miljuanat.skillpulse.service.SubmissionService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/classes")
public class ClassroomController {

    private static final String AUTH = "Authorization";

    private final ClassroomService service;
    private final SubmissionService submissionService;
    private final AuthGuard guard;

    public ClassroomController(ClassroomService service, SubmissionService submissionService, AuthGuard guard) {
        this.service = service;
        this.submissionService = submissionService;
        this.guard = guard;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClassroomResponse create(
            @RequestHeader(value = AUTH, required = false) String auth,
            @Valid @RequestBody CreateClassroomRequest req) {
        return service.create((Instructor) guard.require(auth, Role.INSTRUCTOR), req);
    }

    @GetMapping("/mine")
    public List<ClassroomResponse> mine(@RequestHeader(value = AUTH, required = false) String auth) {
        return service.listMine((Instructor) guard.require(auth, Role.INSTRUCTOR));
    }

    @GetMapping("/available")
    public List<ClassroomResponse> available(@RequestHeader(value = AUTH, required = false) String auth) {
        return service.listAvailable((Student) guard.require(auth, Role.STUDENT));
    }

    @GetMapping("/enrolled")
    public List<ClassroomResponse> enrolled(@RequestHeader(value = AUTH, required = false) String auth) {
        return service.listEnrolled((Student) guard.require(auth, Role.STUDENT));
    }

    @GetMapping("/{id}")
    public ClassroomResponse get(
            @RequestHeader(value = AUTH, required = false) String auth,
            @PathVariable Long id) {
        return service.getDetail(guard.require(auth, Role.INSTRUCTOR, Role.STUDENT, Role.ADMIN), id);
    }

    @GetMapping("/{id}/dashboard")
    public StudentClassDashboardResponse studentDashboard(
            @RequestHeader(value = AUTH, required = false) String auth,
            @PathVariable Long id) {
        return submissionService.studentClassDashboard((Student) guard.require(auth, Role.STUDENT), id);
    }

    @PutMapping("/{id}")
    public ClassroomResponse update(
            @RequestHeader(value = AUTH, required = false) String auth,
            @PathVariable Long id,
            @Valid @RequestBody UpdateClassroomRequest req) {
        return service.update((Instructor) guard.require(auth, Role.INSTRUCTOR), id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @RequestHeader(value = AUTH, required = false) String auth,
            @PathVariable Long id) {
        service.delete((Instructor) guard.require(auth, Role.INSTRUCTOR), id);
    }

    @PostMapping("/{id}/enroll")
    @ResponseStatus(HttpStatus.CREATED)
    public ClassroomResponse enrollById(
            @RequestHeader(value = AUTH, required = false) String auth,
            @PathVariable Long id,
            @Valid @RequestBody EnrollByCodeRequest req) {
        return service.enrollById((Student) guard.require(auth, Role.STUDENT), id, req.code());
    }

    @PostMapping("/enroll")
    @ResponseStatus(HttpStatus.CREATED)
    public ClassroomResponse enrollByCode(
            @RequestHeader(value = AUTH, required = false) String auth,
            @Valid @RequestBody EnrollByCodeRequest req) {
        return service.enrollByCode((Student) guard.require(auth, Role.STUDENT), req.code());
    }

    @DeleteMapping("/{id}/enroll")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unenroll(
            @RequestHeader(value = AUTH, required = false) String auth,
            @PathVariable Long id) {
        service.unenroll((Student) guard.require(auth, Role.STUDENT), id);
    }

    @DeleteMapping("/{id}/students/{studentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeStudent(
            @RequestHeader(value = AUTH, required = false) String auth,
            @PathVariable Long id,
            @PathVariable Long studentId) {
        service.removeStudent((Instructor) guard.require(auth, Role.INSTRUCTOR), id, studentId);
    }
}
