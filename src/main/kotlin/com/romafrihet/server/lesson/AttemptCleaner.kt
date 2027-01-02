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
        deleteAllOfStudent(AttemptCommand.DeleteAllOfStudent(command.userId, listOf(command.classroomId)))

    /**
     * 학생이 푸는 중일 수 있어 응시부터 잠근다. 제출과 시작은 응시를 잠근 뒤 응답을 쓰므로,
     * 응답부터 지우면 교착되거나 그사이 생긴 응답이 외래 키에 걸린다.
     * 그사이 새 응시가 생기는 것은 막지 못하므로, 막아야 하면 부르는 쪽이 멤버십을 먼저 잠근다.
     */
    @Transactional
    fun deleteAllOfStudent(command: AttemptCommand.DeleteAllOfStudent) {
        if (command.classroomIds.isEmpty()) return
        val attemptIds =
            attemptRepository.queryAllForUpdate(command.classroomIds, command.userId).map { requireNotNull(it.id) }
        if (attemptIds.isEmpty()) return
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
