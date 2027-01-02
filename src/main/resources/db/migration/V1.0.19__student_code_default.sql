-- 배포 중이거나 되돌렸을 때 student_code를 모르는 이전 리비전의 학생 가입이 NOT NULL에 걸리지 않게 한다.
-- 문자는 StudentCodeGenerator와 같다. 아주 드물게 겹치면 유일 제약에 걸리고 다시 가입하면 된다.
ALTER TABLE student_profiles
    ALTER COLUMN student_code SET DEFAULT
        substr('ABCDEFGHJKMNPQRSTUVWXYZ23456789', 1 + floor(random() * 31)::int, 1) ||
        substr('ABCDEFGHJKMNPQRSTUVWXYZ23456789', 1 + floor(random() * 31)::int, 1) ||
        substr('ABCDEFGHJKMNPQRSTUVWXYZ23456789', 1 + floor(random() * 31)::int, 1) ||
        substr('ABCDEFGHJKMNPQRSTUVWXYZ23456789', 1 + floor(random() * 31)::int, 1) ||
        substr('ABCDEFGHJKMNPQRSTUVWXYZ23456789', 1 + floor(random() * 31)::int, 1) ||
        substr('ABCDEFGHJKMNPQRSTUVWXYZ23456789', 1 + floor(random() * 31)::int, 1);
