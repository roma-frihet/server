package com.romafrihet.server.lesson

import com.romafrihet.server.lesson.command.AttemptCommand
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 응시와 그에 딸린 기록을 지운다. 되돌리는 기능이라 흔적을 남기지 않는다.
 *
 * 지우는 순서는 재채점 → 응답 → 응시다. 거꾸로 하면 외래 키에 걸린다.
 */
@Service
@Transactional(readOnly = true)
class AttemptCleaner(
    private val attemptRepository: AttemptRepository,
    private val attemptAnswerRepository: AttemptAnswerRepository,
    private val resultOverrideRepository: ResultOverrideRepository,
) {
    @Transactional
    fun deleteAllInClassroom(command: AttemptCommand.DeleteAllInClassroom) =
        deleteLocked(attemptRepository.queryAllForUpdate(command.classroomId, command.userId))

    /** 멤버십이 아니라 학생으로 찾는다. 이미 나간 반에 남은 응시도 지워야 한다. */
    @Transactional
    fun deleteAllOfStudent(command: AttemptCommand.DeleteAllOfStudent) =
        deleteLocked(attemptRepository.queryAllForUpdate(command.userId))

    /**
     * 학생이 푸는 중일 수 있어 응시부터 잠근 뒤에 부른다. 제출과 시작은 응시를 잠근 뒤 응답을 쓰므로,
     * 응답부터 지우면 교착되거나 그사이 생긴 응답이 외래 키에 걸린다.
     * 그사이 새 응시가 생기는 것은 막지 못하므로, 막아야 하면 부르는 쪽이 멤버십을 먼저 잠근다.
     */
    private fun deleteLocked(attempts: List<Attempt>) {
        if (attempts.isEmpty()) return
        val attemptIds = attempts.map { requireNotNull(it.id) }
        resultOverrideRepository.deleteAllByAttemptIdIn(attemptIds)
        attemptAnswerRepository.deleteAllByAttemptIdIn(attemptIds)
        attemptRepository.deleteAllByIdInBatch(attemptIds)
    }

    @Transactional
    fun deleteAllInClassrooms(command: AttemptCommand.DeleteAllInClassrooms) {
        if (command.classroomIds.isEmpty()) return
        resultOverrideRepository.deleteAllByClassroomIdIn(command.classroomIds)
        attemptAnswerRepository.deleteAllByClassroomIdIn(command.classroomIds)
        attemptRepository.deleteAllByClassroomIdIn(command.classroomIds)
    }

    @Transactional
    fun deleteAllInLesson(command: AttemptCommand.DeleteAllInLesson) {
        resultOverrideRepository.deleteAllByCourseIdAndLessonNumber(command.courseId, command.lessonNumber)
        attemptAnswerRepository.deleteAllByCourseIdAndLessonNumber(command.courseId, command.lessonNumber)
        attemptRepository.deleteAllByCourseIdAndLessonNumber(command.courseId, command.lessonNumber)
    }
}
