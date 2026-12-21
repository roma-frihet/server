-- 학년도는 3월에 시작한다. created_at은 hibernate.jdbc.time_zone=Asia/Seoul로 저장된 서울 벽시계 값이다.
ALTER TABLE courses ADD COLUMN school_year integer;

UPDATE courses
SET school_year = CASE
    WHEN EXTRACT(MONTH FROM created_at) >= 3 THEN EXTRACT(YEAR FROM created_at)::integer
    ELSE EXTRACT(YEAR FROM created_at)::integer - 1
END;

ALTER TABLE courses ALTER COLUMN school_year SET NOT NULL;

ALTER TABLE courses DROP CONSTRAINT uk_courses_user_id_grade_subject_id;

ALTER TABLE courses
    ADD CONSTRAINT uk_courses_user_id_school_year_grade_subject_id UNIQUE (user_id, school_year, grade, subject_id),
    ADD CONSTRAINT ck_courses_school_year CHECK (school_year BETWEEN 2000 AND 2100);
