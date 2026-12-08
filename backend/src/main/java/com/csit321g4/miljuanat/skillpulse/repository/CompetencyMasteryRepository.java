package com.csit321g4.miljuanat.skillpulse.repository;

import com.csit321g4.miljuanat.skillpulse.entity.CompetencyMastery;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CompetencyMasteryRepository extends JpaRepository<CompetencyMastery, Long> {
    Optional<CompetencyMastery> findByStudentIdAndSkillId(Long studentId, Long skillId);
    List<CompetencyMastery> findByStudentIdOrderByMasteryPercentageAsc(Long studentId);
    List<CompetencyMastery> findBySkillId(Long skillId);
    void deleteByStudentId(Long studentId);
}
