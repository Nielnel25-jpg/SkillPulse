package com.csit321g4.miljuanat.skillpulse.repository;

import com.csit321g4.miljuanat.skillpulse.entity.Enrollment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {
    boolean existsByClassroomIdAndStudentId(Long classroomId, Long studentId);
    boolean existsByClassroomInstructorIdAndStudentId(Long instructorId, Long studentId);
    Optional<Enrollment> findByClassroomIdAndStudentId(Long classroomId, Long studentId);
    List<Enrollment> findByStudentIdOrderByEnrolledAtDesc(Long studentId);
    List<Enrollment> findByClassroomIdOrderByEnrolledAtAsc(Long classroomId);
    List<Enrollment> findByClassroomInstructorIdOrderByEnrolledAtAsc(Long instructorId);
    long countByClassroomId(Long classroomId);
    void deleteByStudentId(Long studentId);
    void deleteByClassroomId(Long classroomId);
}
