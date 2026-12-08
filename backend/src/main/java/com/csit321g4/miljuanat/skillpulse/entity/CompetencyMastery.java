package com.csit321g4.miljuanat.skillpulse.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Tracks a student's persistent mastery score and proficiency level for a skill.
 * Auto-recalculated upon each assessment submission.
 */
@Entity
@Table(
    name = "competency_mastery",
    uniqueConstraints = @UniqueConstraint(columnNames = {"student_id", "skill_id"})
)
public class CompetencyMastery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "skill_id", nullable = false)
    private Skill skill;

    @Column(nullable = false)
    private int pointsEarned;

    @Column(nullable = false)
    private int pointsPossible;

    @Column(nullable = false)
    private double masteryPercentage;

    @Column(nullable = false, length = 50)
    private String masteryLevel = "REMEDIAL";

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public CompetencyMastery() {}

    public CompetencyMastery(Student student, Skill skill, int pointsEarned, int pointsPossible) {
        this.student = student;
        this.skill = skill;
        updateScores(pointsEarned, pointsPossible);
    }

    public void updateScores(int pointsEarned, int pointsPossible) {
        updateScores(pointsEarned, pointsPossible, 80.0);
    }

    public void updateScores(int pointsEarned, int pointsPossible, double masteryThreshold) {
        this.pointsEarned = pointsEarned;
        this.pointsPossible = pointsPossible;
        this.masteryPercentage = pointsPossible == 0 ? 0.0 : Math.round(pointsEarned * 1000.0 / pointsPossible) / 10.0;
        this.masteryLevel = computeLevel(this.masteryPercentage, masteryThreshold);
        this.updatedAt = Instant.now();
    }

    public static String computeLevel(double pct) {
        return computeLevel(pct, 80.0);
    }

    public static String computeLevel(double pct, double masteryThreshold) {
        if (pct >= masteryThreshold) return "MASTERED";
        if (pct >= Math.max(0.0, masteryThreshold - 15.0)) return "PROFICIENT";
        if (pct >= Math.max(0.0, masteryThreshold - 30.0)) return "DEVELOPING";
        return "REMEDIAL";
    }

    public Long getId() { return id; }
    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }
    public Skill getSkill() { return skill; }
    public void setSkill(Skill skill) { this.skill = skill; }
    public int getPointsEarned() { return pointsEarned; }
    public void setPointsEarned(int pointsEarned) { this.pointsEarned = pointsEarned; }
    public int getPointsPossible() { return pointsPossible; }
    public void setPointsPossible(int pointsPossible) { this.pointsPossible = pointsPossible; }
    public double getMasteryPercentage() { return masteryPercentage; }
    public void setMasteryPercentage(double masteryPercentage) { this.masteryPercentage = masteryPercentage; }
    public String getMasteryLevel() { return masteryLevel; }
    public void setMasteryLevel(String masteryLevel) { this.masteryLevel = masteryLevel; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
