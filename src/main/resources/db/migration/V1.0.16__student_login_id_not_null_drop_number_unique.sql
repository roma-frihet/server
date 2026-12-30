-- 학생 로그인을 아이디로 바꾸는 contract 단계다.
-- 같은 학번의 학생이 해마다 새 아이디로 가입할 수 있어야 하므로 학번 유일 제약을 없앤다.
-- 1.0.15 이후 login_id가 비어 있는 행이 남았다면 같은 규칙으로 채운 뒤 NOT NULL로 조인다.

UPDATE student_profiles
SET login_id = 's' || school_id || '-' || grade || lpad(class_number::text, 2, '0') || lpad(seat_number::text, 2, '0')
WHERE login_id IS NULL;

ALTER TABLE student_profiles
    ALTER COLUMN login_id SET NOT NULL;

ALTER TABLE student_profiles
    DROP CONSTRAINT uk_student_profiles_school_id_grade_class_number_seat_number;

-- 관리자 학생 목록의 학교, 학년, 반, 번호 정렬과 필터가 유일 제약의 인덱스를 쓰고 있었다.
CREATE INDEX idx_student_profiles_school_id_grade_class_number_seat_number
    ON student_profiles (school_id, grade, class_number, seat_number);
