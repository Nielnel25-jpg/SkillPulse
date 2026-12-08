package com.csit321g4.miljuanat.skillpulse.entity;

import jakarta.persistence.*;
import java.time.Instant;

/** Links a student to a class they have enrolled in. */
@Entity
@Table(
    name = "enrollments",
    uniqueConstraints = @UniqueConstraint(columnNames = {"classroom_id", "student_id"})
)
public class Enrollment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Column(nullable = false, updatable = false)
    private Instant enrolledAt = Instant.now();

    public Enrollment() {}

    public Long getId() { return id; }
    public Classroom getClassroom() { return classroom; }
    public void setClassroom(Classroom classroom) { this.classroom = classroom; }
    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }
    public Instant getEnrolledAt() { return enrolledAt; }
}
