-- 로그인 아이디 대신 남에게 알려 줄 수 있는 학생의 공개용 코드다.
ALTER TABLE student_profiles
    ADD COLUMN student_code varchar(6);

-- 백필 중 겹침 확인에도 이 유일 인덱스를 쓴다.
ALTER TABLE student_profiles
    ADD CONSTRAINT uk_student_profiles_student_code UNIQUE (student_code);

-- 문자는 StudentCodeGenerator와 같다. 겹치면 다시 뽑는다.
DO $$
DECLARE
    alphabet constant text := 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
    profile record;
    code text;
BEGIN
    FOR profile IN SELECT id FROM student_profiles LOOP
        LOOP
            SELECT string_agg(substr(alphabet, 1 + floor(random() * length(alphabet))::int, 1), '')
            INTO code
            FROM generate_series(1, 6);
            EXIT WHEN NOT EXISTS (SELECT 1 FROM student_profiles WHERE student_code = code);
        END LOOP;
        UPDATE student_profiles SET student_code = code WHERE id = profile.id;
    END LOOP;
END $$;

ALTER TABLE student_profiles
    ALTER COLUMN student_code SET NOT NULL;
