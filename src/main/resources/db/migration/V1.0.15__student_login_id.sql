-- 학생 로그인을 학번 이메일에서 학생이 정한 아이디로 바꾸는 expand 단계다.
-- 옛 학번 계정의 이메일 로컬파트를 그대로 옮긴다. 하이픈이 있어 새 아이디 규칙과 겹치지 않는다.
-- 다음 마이그레이션에서 NOT NULL로 조인다.

ALTER TABLE student_profiles
    ADD COLUMN login_id varchar(50);

UPDATE student_profiles
SET login_id = 's' || school_id || '-' || grade || lpad(class_number::text, 2, '0') || lpad(seat_number::text, 2, '0');

ALTER TABLE student_profiles
    ADD CONSTRAINT uk_student_profiles_login_id UNIQUE (login_id);
