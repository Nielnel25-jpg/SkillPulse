package com.csit321g4.miljuanat.skillpulse.repository;

import com.csit321g4.miljuanat.skillpulse.entity.Classroom;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassroomRepository extends JpaRepository<Classroom, Long> {
    List<Classroom> findByInstructorIdOrderByCreatedAtDesc(Long instructorId);
    List<Classroom> findByActiveTrueOrderByCreatedAtDesc();
    Optional<Classroom> findByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCase(String code);
}
