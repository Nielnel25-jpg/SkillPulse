package com.csit321g4.miljuanat.skillpulse.repository;

import com.csit321g4.miljuanat.skillpulse.entity.Assessment;
import com.csit321g4.miljuanat.skillpulse.enums.AssessmentStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssessmentRepository extends JpaRepository<Assessment, Long> {
    List<Assessment> findByInstructorIdOrderByCreatedAtDesc(Long instructorId);
    List<Assessment> findByStatusOrderByCreatedAtDesc(AssessmentStatus status);
    long countByClassroomId(Long classroomId);
    List<Assessment> findByClassroomId(Long classroomId);
    List<Assessment> findByClassroomIdOrderByCreatedAtDesc(Long classroomId);
}
