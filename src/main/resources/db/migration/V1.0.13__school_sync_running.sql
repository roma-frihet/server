-- 동기화를 시작할 때 RUNNING으로 먼저 남긴다. 관리자 화면이 다른 관리자가 돌리는 중인지 알 수 있고,
-- 두 번째 요청은 NEIS를 받기 전에 바로 막는다. 끝나지 않은 동안은 끝난 시각과 수가 비어 있다.

ALTER TABLE school_sync_runs
    DROP CONSTRAINT ck_school_sync_runs_status,
    ADD CONSTRAINT ck_school_sync_runs_status CHECK (status IN ('RUNNING', 'SUCCEEDED', 'FAILED')),
    ALTER COLUMN finished_at DROP NOT NULL;

-- 돌고 있는 동기화를 찾는다. 행이 거의 없어 상태 단독 인덱스는 두지 않는다.
