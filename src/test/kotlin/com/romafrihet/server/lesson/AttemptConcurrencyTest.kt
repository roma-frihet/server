package com.romafrihet.server.lesson

import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.lesson.command.AttemptCommand
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit

/** 같은 학생의 요청이 겹쳐도 응시 상태가 깨지지 않는지 실제 DB로 본다. */
class AttemptConcurrencyTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var attemptService: AttemptService

    @Autowired
    private lateinit var attemptFinalizer: AttemptFinalizer

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Test
    fun `임시 저장과 제출이 겹쳐도 확정된 응답이 되돌아가지 않는다`() {
        val classroomId = openedClassroom()
        repeat(OVERLAPS) { round ->
            val userId = newStudent(classroomId, round)
            val command = AttemptCommand.Answer(userId, classroomId, 1, 0, startFirst(classroomId, userId), null)
            // 어느 쪽이 먼저 도착해도 되도록 간격을 -5ms부터 5ms까지 바꿔 가며 겹친다.
            val offset = round % 11 - 5L

            val (_, submitted) =
                overlap(
                    { pause(offset) { attemptService.saveDraft(command) } },
                    { pause(-offset) { attemptService.submit(command) } },
                )

            assertThat(submitted.exceptionOrNull()).isNull()
            val attempt = findAttempt(classroomId, userId)
            assertThat(attempt.nextIndex).isEqualTo(1)
            assertThat(answers(attempt).single().isFinalized).isTrue()
        }
    }

    @Test
    fun `첫 문제를 동시에 두 번 시작해도 둘 다 같은 문제를 받는다`() {
        val classroomId = openedClassroom()
        repeat(DOUBLE_STARTS) { round ->
            val userId = newStudent(classroomId, round)
            val start = { attemptService.start(AttemptCommand.Start(userId, classroomId, 1, 0)) }

            val (first, second) = overlap(start, start)

            assertThat(first.getOrThrow().phase).isEqualTo(AttemptPhase.IN_QUESTION)
            assertThat(second.getOrThrow().current?.question?.id).isEqualTo(first.getOrThrow().current?.question?.id)
            assertThat(answers(findAttempt(classroomId, userId))).hasSize(1)
        }
    }

    /** 교사 화면이 응시를 읽은 뒤 확정하기 전에, 학생이 돌아와 다음 문제를 시작한 경우다. */
    @Test
    fun `오래된 응시로 만료를 확정해도 그 사이 학생이 진행한 상태를 되돌리지 않는다`() {
        val classroomId = openedClassroom()
        val userId = newStudent(classroomId, 0)
        startFirst(classroomId, userId)
        expire(userId, questionIndex = 0)

        TransactionTemplate(transactionManager).executeWithoutResult {
            val stale = findAttempt(classroomId, userId)
            CompletableFuture.runAsync {
                attemptService.start(AttemptCommand.Start(userId, classroomId, 1, 1))
                expire(userId, questionIndex = 1)
            }.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)

            attemptFinalizer.finalizeExpired(listOf(stale), mapOf(1 to QUESTION_COUNT))
        }

        val attempt = findAttempt(classroomId, userId)
        assertThat(attempt.nextIndex).isEqualTo(2)
        assertThat(attempt.phase).isEqualTo(AttemptPhase.READY)
        assertThat(answers(attempt)).hasSize(2).allMatch { it.isFinalized }
    }

    private fun openedClassroom(): Long {
        repeat(QUESTION_COUNT) { createQuestion(lessonNumber = 1) }
        return createClassroom().also { openLesson(it, 1) }
    }

    private fun newStudent(classroomId: Long, round: Int): UUID =
        UUID.randomUUID().also { request(classroomId, it, "학생$round", "2%04d".format(round)) }

    /** 첫 문제를 시작하고 첫 보기의 id를 돌려준다. */
    private fun startFirst(classroomId: Long, userId: UUID): Long {
        val attempt = attemptService.start(AttemptCommand.Start(userId, classroomId, 1, 0))
        return requireNotNull(requireNotNull(attempt.current).question.options.first().id)
    }

    private fun expire(userId: UUID, questionIndex: Int) {
        jdbcTemplate.update(
            """
            update attempt_answers set deadline = ?
            where question_index = ? and attempt_id in (select id from attempts where user_id = ?)
            """,
            LocalDateTime.now().minusMinutes(1),
            questionIndex,
            userId,
        )
    }

    private fun findAttempt(classroomId: Long, userId: UUID): Attempt =
        requireNotNull(attemptRepository.findByClassroomIdAndLessonNumberAndUserId(classroomId, 1, userId))

    private fun answers(attempt: Attempt): List<AttemptAnswer> =
        attemptAnswerRepository.findAllByAttemptIdOrderByQuestionIndexAsc(requireNotNull(attempt.id))

    private fun <T> pause(millis: Long, block: () -> T): T {
        if (millis > 0) Thread.sleep(millis)
        return block()
    }

    private fun <T> overlap(first: () -> T, second: () -> T): List<Result<T>> {
        val barrier = CyclicBarrier(2)
        return listOf(first, second)
            .map { block ->
                CompletableFuture.supplyAsync {
                    barrier.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    runCatching(block)
                }
            }.map { it.get(TIMEOUT_SECONDS, TimeUnit.SECONDS) }
    }

    private companion object {
        const val QUESTION_COUNT = 3
        const val OVERLAPS = 110
        const val DOUBLE_STARTS = 20
        const val TIMEOUT_SECONDS = 10L
    }
}
