package com.csit321g4.miljuanat.skillpulse.dto;

import com.csit321g4.miljuanat.skillpulse.dto.AssessmentDtos;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.List;

public final class ClassroomDtos {
    private ClassroomDtos() {}

    public record CreateClassroomRequest(@NotBlank String name, String code, String description) {}

    public record UpdateClassroomRequest(String name, String description, Boolean active) {}

    public record EnrollByCodeRequest(@NotBlank String code) {}

    public record EnrolledStudentResponse(
            Long studentId, String fullName, String email, String studentNumber, Instant enrolledAt) {}

    public record ClassroomResponse(
            Long id,
            String name,
            String code,
            String description,
            Long instructorId,
            String instructorName,
            boolean active,
            Instant createdAt,
            long studentCount,
            long assessmentCount,
            Boolean enrolled,
            List<EnrolledStudentResponse> students) {}

    public record StudentClassDashboardResponse(
            ClassroomResponse classroom,
            long pointsEarned,
            long pointsPossible,
            double overallPercent,
            int completedQuizzes,
            int totalPublishedQuizzes,
            List<AssessmentDtos.AssessmentResponse> quizzes,
            List<AssessmentDtos.SkillMasteryResponse> mastery,
            List<AssessmentDtos.RecommendationResponse> recommendations,
            List<AssessmentDtos.TrendItem> trends) {}
}
