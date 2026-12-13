-- 차시별 공개 설정이다. 반 평균은 기본 비공개, 정답과 채점 결과는 기본 마감 후 공개다.

ALTER TABLE lesson_openings
    ADD COLUMN is_class_average_visible boolean NOT NULL DEFAULT false,
    ADD COLUMN answer_reveal varchar(20) NOT NULL DEFAULT 'AFTER_FINISH',
    ADD CONSTRAINT ck_lesson_openings_answer_reveal CHECK (answer_reveal IN ('IMMEDIATELY', 'AFTER_FINISH', 'NEVER'));
