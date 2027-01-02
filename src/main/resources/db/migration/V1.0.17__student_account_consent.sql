-- 교사가 만든 계정의 동의 확인 기록과, 스스로 가입한 학생의 나이 확인 기록이다.
-- NULL은 이 기능 전에 가입했거나 해당이 없다는 뜻이라 기존 행은 채우지 않는다.
ALTER TABLE student_profiles
    ADD COLUMN created_by_user_id uuid,
    ADD COLUMN consent_confirmed_at timestamp(6),
    ADD COLUMN consent_form_version varchar(20),
    ADD COLUMN age_confirmed_at timestamp(6);

-- 동의 기록 없이 교사가 만든 계정이 생기지 않게 한다.
ALTER TABLE student_profiles
    ADD CONSTRAINT ck_student_profiles_consent
        CHECK (num_nulls(created_by_user_id, consent_confirmed_at, consent_form_version) IN (0, 3));
