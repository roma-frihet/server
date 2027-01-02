package com.romafrihet.server.lesson

import com.romafrihet.server.lesson.dto.LessonScoreQueryDto
import com.romafrihet.server.lesson.projection.LessonAttemptCountProjection
import com.romafrihet.server.lesson.projection.LessonScoreProjection
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import java.util.UUID

interface AttemptRepositoryExtension {
    fun queryScores(query: LessonScoreQueryDto, pageable: Pageable): Page<LessonScoreProjection>

    /**
     * 차시마다 그 수업의 모든 반을 합쳐 푼 적이 있는 학생 수다. 지우면 점수가 바뀌는 인원을
     * 교사에게 미리 알리는 데 쓴다. 차시마다 세면 차시 수만큼 쿼리가 나가므로 한 번에 묶는다.
     */
    fun queryAttemptedStudentCounts(courseId: Long): List<LessonAttemptCountProjection>

    /**
     * 응시를 잠그고 읽는다. 임시 저장과 제출은 거의 동시에 올 수 있어, 잠그지 않으면 늦게 끝난 쪽이
     * 확정된 응답을 되돌린다. 응답을 읽기 전에 불러야 앞 요청이 남긴 상태가 보인다.
     */
    fun queryForUpdate(classroomId: Long, lessonNumber: Int, userId: UUID): Attempt?

    /** 푼 학생이 있는데 아직 마감되지 않은 반이 있는지 본다. 닫기만 한 차시는 다시 열어 이어서 풀 수 있다. */
    fun existsInUnfinishedLesson(courseId: Long, lessonNumber: Int): Boolean

    /**
     * 한 학생이 그 반에서 푼 응시를 지우려고 잠근다.
     * 만료 확정(AttemptFinalizer)과 같은 id 순서로 잠가 서로 교착되지 않게 한다.
     */
    fun queryAllForUpdate(classroomId: Long, userId: UUID): List<Attempt>

    /** 반과 상관없이 한 학생의 모든 응시를 지우려고 같은 순서로 잠근다. */
    fun queryAllForUpdate(userId: UUID): List<Attempt>
}
