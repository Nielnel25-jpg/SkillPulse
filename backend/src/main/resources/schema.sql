-- =====================================================================
-- SkillPulse Database Schema (DB-01 / DB-02)
-- MySQL 8+ / MariaDB 10+ DDL (Hibernate manages PostgreSQL DDL when postgres profile is active)
-- =====================================================================

-- 1. Base User table
CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 2. Student subtype table (Joined inheritance)
CREATE TABLE IF NOT EXISTS students (
    id BIGINT PRIMARY KEY,
    student_number VARCHAR(100),
    CONSTRAINT fk_students_user FOREIGN KEY (id) REFERENCES users(id) ON DELETE CASCADE
);

-- 3. Instructor subtype table (Joined inheritance)
CREATE TABLE IF NOT EXISTS instructors (
    id BIGINT PRIMARY KEY,
    department VARCHAR(255),
    CONSTRAINT fk_instructors_user FOREIGN KEY (id) REFERENCES users(id) ON DELETE CASCADE
);

-- 4. Admin subtype table (Joined inheritance)
CREATE TABLE IF NOT EXISTS admins (
    id BIGINT PRIMARY KEY,
    CONSTRAINT fk_admins_user FOREIGN KEY (id) REFERENCES users(id) ON DELETE CASCADE
);

-- 5. Skills taxonomy (hierarchical with self-referencing parent)
CREATE TABLE IF NOT EXISTS skills (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL UNIQUE,
    description TEXT,
    parent_id BIGINT NULL,
    CONSTRAINT fk_skills_parent FOREIGN KEY (parent_id) REFERENCES skills(id) ON DELETE SET NULL
);

-- 5.5. Classes & Enrollments
CREATE TABLE IF NOT EXISTS classes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    code VARCHAR(32) NOT NULL UNIQUE,
    description TEXT,
    instructor_id BIGINT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_classes_instructor FOREIGN KEY (instructor_id) REFERENCES instructors(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS enrollments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    classroom_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    enrolled_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_enrollment_class_student UNIQUE (classroom_id, student_id),
    CONSTRAINT fk_enrollments_class FOREIGN KEY (classroom_id) REFERENCES classes(id) ON DELETE CASCADE,
    CONSTRAINT fk_enrollments_student FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE
);

-- 6. Assessments
CREATE TABLE IF NOT EXISTS assessments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    instructor_id BIGINT NOT NULL,
    classroom_id BIGINT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'DRAFT',
    due_at TIMESTAMP NULL,
    time_limit_minutes INT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_assessments_instructor FOREIGN KEY (instructor_id) REFERENCES instructors(id) ON DELETE CASCADE,
    CONSTRAINT fk_assessments_classroom FOREIGN KEY (classroom_id) REFERENCES classes(id) ON DELETE SET NULL
);

-- 7. Questions
CREATE TABLE IF NOT EXISTS questions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    assessment_id BIGINT NOT NULL,
    text VARCHAR(1000) NOT NULL,
    correct_index INT NOT NULL,
    points INT NOT NULL DEFAULT 1,
    question_type VARCHAR(50) NOT NULL DEFAULT 'MULTIPLE_CHOICE',
    skill_id BIGINT NOT NULL,
    CONSTRAINT fk_questions_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(id) ON DELETE CASCADE,
    CONSTRAINT fk_questions_skill FOREIGN KEY (skill_id) REFERENCES skills(id) ON DELETE RESTRICT
);

-- 8. Question Options
CREATE TABLE IF NOT EXISTS question_options (
    question_id BIGINT NOT NULL,
    position INT NOT NULL,
    option_text VARCHAR(1000) NOT NULL,
    PRIMARY KEY (question_id, position),
    CONSTRAINT fk_options_question FOREIGN KEY (question_id) REFERENCES questions(id) ON DELETE CASCADE
);

-- 9. Submissions
CREATE TABLE IF NOT EXISTS submissions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    assessment_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    score INT NOT NULL DEFAULT 0,
    max_score INT NOT NULL DEFAULT 0,
    CONSTRAINT uq_submission_assessment_student UNIQUE (assessment_id, student_id),
    CONSTRAINT fk_submissions_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(id) ON DELETE CASCADE,
    CONSTRAINT fk_submissions_student FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE
);

-- 10. Answers
CREATE TABLE IF NOT EXISTS answers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    submission_id BIGINT NOT NULL,
    question_id BIGINT NOT NULL,
    selected_index INT NULL,
    student_response_text VARCHAR(2000) NULL,
    instructor_feedback VARCHAR(2000) NULL,
    correct BOOLEAN NOT NULL DEFAULT FALSE,
    points_awarded INT NOT NULL DEFAULT 0,
    CONSTRAINT fk_answers_submission FOREIGN KEY (submission_id) REFERENCES submissions(id) ON DELETE CASCADE,
    CONSTRAINT fk_answers_question FOREIGN KEY (question_id) REFERENCES questions(id) ON DELETE CASCADE
);

-- 11. Competency Mastery (Persistent student-skill mastery calculation)
CREATE TABLE IF NOT EXISTS competency_mastery (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    student_id BIGINT NOT NULL,
    skill_id BIGINT NOT NULL,
    points_earned INT NOT NULL DEFAULT 0,
    points_possible INT NOT NULL DEFAULT 0,
    mastery_percentage DOUBLE NOT NULL DEFAULT 0.0,
    mastery_level VARCHAR(50) NOT NULL DEFAULT 'REMEDIAL',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_competency_mastery_student_skill UNIQUE (student_id, skill_id),
    CONSTRAINT fk_mastery_student FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE,
    CONSTRAINT fk_mastery_skill FOREIGN KEY (skill_id) REFERENCES skills(id) ON DELETE CASCADE
);

-- 12. Audit Logs
CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    action VARCHAR(100) NOT NULL,
    performed_by VARCHAR(255) NOT NULL,
    entity_type VARCHAR(100),
    details VARCHAR(2000),
    timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 13. System Settings
CREATE TABLE IF NOT EXISTS system_settings (
    setting_key VARCHAR(255) PRIMARY KEY,
    setting_value VARCHAR(255) NOT NULL,
    description VARCHAR(255),
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
