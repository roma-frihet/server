-- 학교를 마이그레이션으로 하나씩 넣지 않고 NEIS 학교기본정보에서 찾아, 누군가 고를 때 저장한다.
-- 학교는 교육청 코드와 학교코드로 하나다. 같은 이름의 학교가 지역마다 있으므로 이름 유일 제약은 지운다.
-- 학생 로그인 이메일이 우리 학교 id를 쓰므로 id는 그대로 두고 NEIS 코드를 덧붙인다.

ALTER TABLE schools
    ADD COLUMN office_code varchar(10),
    ADD COLUMN office_name varchar(50),
    ADD COLUMN school_code varchar(10),
    ADD COLUMN kind        varchar(20),
    ADD COLUMN region      varchar(20),
    ADD COLUMN address     varchar(200);

-- 지금까지 등록한 학교는 V1.0.0의 다원중학교 하나다.
UPDATE schools
SET office_code = 'J10',
    office_name = '경기도교육청',
    school_code = '7679399',
    kind        = 'MIDDLE',
    region      = '경기도',
    address     = '경기도 화성시 동탄순환대로 754-12',
    updated_at  = now()
WHERE name = '다원중학교';

ALTER TABLE schools
    ALTER COLUMN office_code SET NOT NULL,
    ALTER COLUMN office_name SET NOT NULL,
    ALTER COLUMN school_code SET NOT NULL,
    ALTER COLUMN kind SET NOT NULL,
    ALTER COLUMN region SET NOT NULL,
    DROP CONSTRAINT uk_schools_name,
    ADD CONSTRAINT uk_schools_office_code_school_code UNIQUE (office_code, school_code),
    ADD CONSTRAINT ck_schools_kind CHECK (kind IN ('ELEMENTARY', 'MIDDLE', 'HIGH', 'SPECIAL', 'OTHER'));

-- NEIS가 응답하지 않을 때 저장된 학교에서 이름으로 찾는다. 부분 일치라 인덱스는 두지 않는다(행이 적다).

-- 초등학교 과목을 더한다. 2022 개정 교육과정 기준이다.
-- 1~2학년은 국어, 수학, 통합교과(바른 생활, 슬기로운 생활, 즐거운 생활)이고 3~6학년은 교과(군)를 배운다.
ALTER TABLE subjects
    DROP CONSTRAINT ck_subjects_school_level,
    ADD CONSTRAINT ck_subjects_school_level CHECK (school_level IN ('ELEMENTARY', 'MIDDLE', 'HIGH'));

INSERT INTO subjects (id, school_level, subject_group, name, display_order, created_at, updated_at)
VALUES
    (nextval('subjects_seq'), 'ELEMENTARY', '국어', '국어', 1, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '사회/도덕', '사회', 2, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '사회/도덕', '도덕', 3, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '수학', '수학', 4, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '과학/실과', '과학', 5, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '과학/실과', '실과', 6, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '체육', '체육', 7, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '예술', '음악', 8, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '예술', '미술', 9, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '영어', '영어', 10, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '통합교과', '바른 생활', 11, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '통합교과', '슬기로운 생활', 12, now(), now()),
    (nextval('subjects_seq'), 'ELEMENTARY', '통합교과', '즐거운 생활', 13, now(), now());
