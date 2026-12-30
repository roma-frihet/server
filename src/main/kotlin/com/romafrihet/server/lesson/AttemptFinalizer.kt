package com.romafrihet.server.lesson

import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDateTime

/**
 * 제한 시간이 지났는데 확정되지 않은 응답을 확정한다.
 * 학생이 브라우저를 닫고 돌아오지 않아도 점수가 맞도록, 읽기 전에 먼저 부른다.
 */
@Component
class AttemptFinalizer(
    private val attemptAnswerRepository: AttemptAnswerRepository,
    private val attemptProperties: AttemptProperties,
    private val clock: Clock,
    private val entityManager: EntityManager,
) {
    /**
     * questionCounts는 차시 번호별 문제 수다. 마지막 문제가 확정되면 응시가 끝난다.
     * 학생이 같은 순간에 제출하거나 다음 문제를 시작할 수 있으므로, 응시를 잠그고 최신 상태를 다시 읽은 뒤 확정한다.
     * 여러 응시를 잠글 때 서로 기다리지 않도록 id 순서로 잠근다.
     */
    fun finalizeExpired(attempts: List<Attempt>, questionCounts: Map<Int, Int>) {
        if (attempts.isEmpty()) return
        val now = LocalDateTime.now(clock)
        val threshold = now.minusSeconds(attemptProperties.graceSeconds)
        val byId = attempts.associateBy { requireNotNull(it.id) }
        val expiredIds = attemptAnswerRepository.queryExpiredAttemptIds(byId.keys, threshold)
        if (expiredIds.isEmpty()) return
        expiredIds.forEach { entityManager.refresh(byId.getValue(it), LockModeType.PESSIMISTIC_WRITE) }
        attemptAnswerRepository
            .findAllByAttemptIdInAndIsFinalizedFalseAndDeadlineLessThan(expiredIds, threshold)
            .forEach { answer ->
                answer.finalizeWith(
                    optionId = answer.optionId,
                    answerText = answer.answerText,
                    byTimeout = true,
                    now = now,
                )
                val attempt = byId.getValue(requireNotNull(answer.attempt.id))
                attempt.completeQuestion(questionCounts[attempt.lessonNumber] ?: 0, now)
            }
    }

    fun isOverDeadline(answer: AttemptAnswer, now: LocalDateTime): Boolean =
        now.isAfter(answer.deadline.plusSeconds(attemptProperties.graceSeconds))
}
