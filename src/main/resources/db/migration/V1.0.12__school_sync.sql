-- 전국 학교 목록을 NEIS에서 통째로 받아 둔다. 관리자가 누르거나 Cloud Scheduler가 매달 부른다.
-- 동기화에서 빠진 학교는 지우지 않고 폐교로 표시한다. 그 학교의 학생과 수업 기록이 학교를 참조하기 때문이다.

ALTER TABLE schools
    ADD COLUMN is_closed boolean NOT NULL DEFAULT false,
    ADD COLUMN synced_at timestamp(6);

CREATE SEQUENCE school_sync_runs_seq INCREMENT BY 50;

-- 동기화 한 번의 결과다. 관리자 화면에 마지막 동기화 시각과 결과를 보여 준다.
CREATE TABLE school_sync_runs (
    id            bigint       PRIMARY KEY,
    trigger       varchar(20)  NOT NULL,
    requested_by  uuid,
    status        varchar(20)  NOT NULL,
    fetched_count integer      NOT NULL,
    created_count integer      NOT NULL,
    closed_count  integer      NOT NULL,
    error_message varchar(200),
    started_at    timestamp(6) NOT NULL,
    finished_at   timestamp(6) NOT NULL,
    created_at    timestamp(6) NOT NULL,
    updated_at    timestamp(6) NOT NULL,
    CONSTRAINT ck_school_sync_runs_trigger CHECK (trigger IN ('ADMIN', 'SCHEDULER')),
    CONSTRAINT ck_school_sync_runs_status CHECK (status IN ('SUCCEEDED', 'FAILED'))
);

-- 마지막 동기화를 찾는다.
CREATE INDEX idx_school_sync_runs_started_at ON school_sync_runs (started_at);

ALTER TABLE school_sync_runs ENABLE ROW LEVEL SECURITY;
