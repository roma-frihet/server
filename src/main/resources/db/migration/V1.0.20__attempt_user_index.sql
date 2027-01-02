-- 계정을 지울 때 attempts를 user_id만으로 찾는다. 이미 나간 반에 남은 응시도 지워야 해서 반으로 좁힐 수 없다.
-- uk_attempts_classroom_id_lesson_number_user_id는 user_id가 마지막 컬럼이라 이 조회에 쓰이지 못하고 풀스캔이 난다.
-- 한 학생의 응시는 푼 차시 수만큼이라 user_id 하나로 충분히 좁혀진다.
CREATE INDEX idx_attempts_user_id ON attempts (user_id);
