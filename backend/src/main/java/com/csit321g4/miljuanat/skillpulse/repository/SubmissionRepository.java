package com.csit321g4.miljuanat.skillpulse.repository;

import com.csit321g4.miljuanat.skillpulse.entity.Submission;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {
    boolean existsByAssessmentIdAndStudentId(Long assessmentId, Long studentId);
    boolean existsByStudentIdAndAssessmentInstructorId(Long studentId, Long instructorId);
    Optional<Submission> findByAssessmentIdAndStudentId(Long assessmentId, Long studentId);
    List<Submission> findByStudentIdOrderBySubmittedAtDesc(Long studentId);
    List<Submission> findByStudentIdAndAssessmentClassroomIdOrderBySubmittedAtDesc(Long studentId, Long classroomId);
    long countByAssessmentInstructorId(Long instructorId);
    @Query("""
        select count(sub)
        from Submission sub
        where sub.assessment.instructor.id = :instructorId
          and sub.assessment.classroom is not null
          and exists (
              select 1 from Enrollment e
              where e.classroom.id = sub.assessment.classroom.id
                and e.student.id = sub.student.id
          )
        """)
    long countByAssessmentInstructorIdForEnrolledStudents(@Param("instructorId") Long instructorId);
    void deleteByStudentId(Long studentId);
    void deleteByAssessmentId(Long assessmentId);
}
