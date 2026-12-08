package com.csit321g4.miljuanat.skillpulse.repository;

import com.csit321g4.miljuanat.skillpulse.entity.Answer;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Mastery = SUM(points awarded) / SUM(points possible), aggregated in the database. */
public interface AnswerRepository extends JpaRepository<Answer, Long> {

    /** rows: [skillId, skillName, earned, possible] for one student. */
    @Query("""
        select q.skill.id, q.skill.name, sum(a.pointsAwarded), sum(q.points)
        from Answer a join a.question q
        where a.submission.student.id = :studentId
        group by q.skill.id, q.skill.name
        """)
    List<Object[]> masteryByStudent(@Param("studentId") Long studentId);

    /** rows: [skillId, skillName, earned, possible] for one student within one class. */
    @Query("""
        select q.skill.id, q.skill.name, sum(a.pointsAwarded), sum(q.points)
        from Answer a join a.question q
        where a.submission.student.id = :studentId
          and q.assessment.classroom.id = :classroomId
        group by q.skill.id, q.skill.name
        """)
    List<Object[]> masteryByStudentForClassroom(@Param("studentId") Long studentId, @Param("classroomId") Long classroomId);

    /** rows: [skillId, skillName, earned, possible] for one enrolled student within one instructor's class assessments. */
    @Query("""
        select q.skill.id, q.skill.name, sum(a.pointsAwarded), sum(q.points)
        from Answer a join a.question q join a.submission sub
        where sub.student.id = :studentId
          and q.assessment.instructor.id = :instructorId
          and q.assessment.classroom is not null
          and exists (
              select 1 from Enrollment e
              where e.classroom.id = q.assessment.classroom.id
                and e.student.id = sub.student.id
          )
        group by q.skill.id, q.skill.name
        """)
    List<Object[]> masteryByStudentForInstructor(@Param("studentId") Long studentId, @Param("instructorId") Long instructorId);

    /** rows: [skillId, skillName, earned, possible] across enrolled students of an instructor's class assessments. */
    @Query("""
        select q.skill.id, q.skill.name, sum(a.pointsAwarded), sum(q.points)
        from Answer a join a.question q join a.submission sub
        where q.assessment.instructor.id = :instructorId
          and q.assessment.classroom is not null
          and exists (
              select 1 from Enrollment e
              where e.classroom.id = q.assessment.classroom.id
                and e.student.id = sub.student.id
          )
        group by q.skill.id, q.skill.name
        """)
    List<Object[]> masteryByInstructor(@Param("instructorId") Long instructorId);

    /** rows: [studentId, fullName, earned, possible] per enrolled student of an instructor's class assessments. */
    @Query("""
        select s.id, s.fullName, sum(a.pointsAwarded), sum(q.points)
        from Answer a join a.question q join a.submission sub join sub.student s
        where q.assessment.instructor.id = :instructorId
          and q.assessment.classroom is not null
          and exists (
              select 1 from Enrollment e
              where e.classroom.id = q.assessment.classroom.id
                and e.student.id = s.id
          )
        group by s.id, s.fullName
        """)
    List<Object[]> overallByStudentForInstructor(@Param("instructorId") Long instructorId);

    /**
     * Anonymized aggregate mastery per skill across all enrolled students in the classrooms
     * that :studentId is enrolled in. rows: [skillId, skillName, earned, possible, studentCount].
     */
    @Query("""
        select q.skill.id, q.skill.name, sum(a.pointsAwarded), sum(q.points), count(distinct sub.student.id)
        from Answer a join a.question q join a.submission sub
        where q.assessment.classroom is not null
          and exists (
              select 1 from Enrollment myE
              where myE.classroom.id = q.assessment.classroom.id
                and myE.student.id = :studentId
          )
          and exists (
              select 1 from Enrollment peerE
              where peerE.classroom.id = q.assessment.classroom.id
                and peerE.student.id = sub.student.id
          )
        group by q.skill.id, q.skill.name
        """)
    List<Object[]> anonymizedClassAverageForStudent(@Param("studentId") Long studentId);
}
