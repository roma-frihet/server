package com.romafrihet.server.classroom

/**
 * 반마다 지금 열린 차시 번호를 읽는 포트.
 * 열린 차시는 `lesson` 기능이 갖고 `lesson → classroom` 의존이 이미 있어, 구현은 `lesson`에 둔다.
 * `classroom`이 `lesson`을 직접 부르면 패키지 순환이 생긴다.
 *
 * 구현은 시각이 지난 예약을 먼저 반영하므로 쓰기 트랜잭션(readOnly 아님)에서 불러야 한다.
 */
interface OpenLessonReader {
    /** 열린 차시가 있는 반만 담는다. 반 id가 없으면 빈 맵을 돌려준다. */
    fun findOpenLessonNumbers(classroomIds: Collection<Long>): Map<Long, Int>
}
