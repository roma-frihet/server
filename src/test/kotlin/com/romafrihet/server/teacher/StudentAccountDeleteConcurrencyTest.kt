package com.romafrihet.server.teacher

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.classroom.command.ClassroomCommand
import com.romafrihet.server.classroom.command.ClassroomMembershipCommand
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.lesson.AttemptService
import com.romafrihet.server.lesson.command.AttemptCommand
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.teacher.command.StudentAccountCommand
import io.mockk.every
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 학생이 풀거나 반에 들어가는 중에 교사가 계정을 지워도 주인 없는 기록이나 교착이 생기지 않는지 실제 DB로 본다. */
class StudentAccountDeleteConcurrencyTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var accountService: StudentAccountService

    @Autowired
    private lateinit var deletionService: StudentAccountDeletionService

    @Autowired
    private lateinit var attemptService: AttemptService

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @MockkBean(relaxUnitFun = true)
    private lateinit var supabaseAuthClient: SupabaseAuthClient

    private val classroomId by lazy {
        repeat(2) { createQuestion(lessonNumber = 1) }
        createClassroom().also { openLesson(it, 1) }
    }

    @BeforeEach
    fun acceptEveryUser() {
        every { supabaseAuthClient.createUser(any(), any(), any()) } answers { firstArg() }
        every { supabaseAuthClient.deleteUser(any()) } returns true
    }

    @Test
    fun `첫 문제를 시작하는 중에 지우면 시작이 끝나길 기다렸다가 함께 지운다`() {
        val student = createStudent()

        val (started, deleted) = overlap(
            first = { attemptService.start(student.start(0)) },
            second = { deletionService.delete(student.delete()) },
        )

        assertThat(started.exceptionOrNull()).isNull()
        assertThat(deleted.exceptionOrNull()).isNull()
        assertNothingLeft(student)
    }

    @Test
    fun `지우는 중에 첫 문제를 시작하면 권한이 없고 응시가 생기지 않는다`() {
        val student = createStudent()

        val (deleted, started) = overlap(
            first = { deletionService.delete(student.delete()) },
            second = { attemptService.start(student.start(0)) },
        )

        assertThat(deleted.exceptionOrNull()).isNull()
        assertFailedWith(ErrorCode.FORBIDDEN, started)
        assertNothingLeft(student)
    }

    /** 제출은 응시를 잠근 뒤 응답을 고친다. 삭제가 응답부터 지우면 서로 기다린다. */
    @Test
    fun `제출하는 중에 지워도 교착 없이 둘 다 끝난다`() {
        val student = createStudent()
        val optionId = startFirst(student)

        val (submitted, deleted) = overlap(
            beforeOverlap = { attemptRepository.queryForUpdate(classroomId, 1, student.userId) },
            first = { attemptService.submit(student.answer(optionId)) },
            second = { deletionService.delete(student.delete()) },
        )

        assertThat(submitted.exceptionOrNull()).isNull()
        assertThat(deleted.exceptionOrNull()).isNull()
        assertNothingLeft(student)
    }

    @Test
    fun `다음 문제를 시작하는 중에 지워도 새 응답까지 지운다`() {
        val student = createStudent()
        attemptService.submit(student.answer(startFirst(student)))

        val (started, deleted) = overlap(
            beforeOverlap = { attemptRepository.queryForUpdate(classroomId, 1, student.userId) },
            first = { attemptService.start(student.start(1)) },
            second = { deletionService.delete(student.delete()) },
        )

        assertThat(started.exceptionOrNull()).isNull()
        assertThat(deleted.exceptionOrNull()).isNull()
        assertNothingLeft(student)
    }

    @Test
    fun `반에 들어가는 중에 지우면 들어가기를 기다렸다가 그 멤버십도 지운다`() {
        val student = createStudent()
        val joinCode = joinCodeOfOtherCourse()

        val (joined, deleted) = overlap(
            first = { membershipService.join(student.join(joinCode)) },
            second = { deletionService.delete(student.delete()) },
        )

        assertThat(joined.exceptionOrNull()).isNull()
        assertThat(deleted.exceptionOrNull()).isNull()
        assertNothingLeft(student)
    }

    @Test
    fun `지우는 중에 반에 들어가면 SP003이고 가입 정보 없는 멤버십이 생기지 않는다`() {
        val student = createStudent()
        val joinCode = joinCodeOfOtherCourse()

        val (deleted, joined) = overlap(
            first = { deletionService.delete(student.delete()) },
            second = { membershipService.join(student.join(joinCode)) },
        )

        assertThat(deleted.exceptionOrNull()).isNull()
        assertFailedWith(ErrorCode.STUDENT_PROFILE_REQUIRED, joined)
        assertNothingLeft(student)
    }

    /** 계정 삭제는 멤버십을 잠근 뒤 응시를 잠근다. 내보내기가 응시부터 잠그면 서로 기다린다. */
    @Test
    fun `계정을 지우는 중에 내보내도 교착 없이 지우고 내보내기는 404다`() {
        val student = createStudent()
        startFirst(student)

        val (deleted, removed) = overlap(
            beforeOverlap = { membershipRepository.queryAllForUpdate(student.userId) },
            first = { deletionService.delete(student.delete()) },
            second = { membershipService.removeStudent(student.remove()) },
        )

        assertThat(deleted.exceptionOrNull()).isNull()
        assertFailedWith(ErrorCode.NOT_FOUND, removed)
        assertNothingLeft(student)
    }

    @Test
    fun `첫 문제를 시작하는 중에 내보내면 그 응시도 지운다`() {
        val student = createStudent()

        val (started, removed) = overlap(
            first = { attemptService.start(student.start(0)) },
            second = { membershipService.removeStudent(student.remove()) },
        )

        assertThat(started.exceptionOrNull()).isNull()
        assertThat(removed.exceptionOrNull()).isNull()
        assertThat(countOf("classroom_memberships", student)).isZero()
        assertThat(countOf("attempts", student)).isZero()
    }

    /**
     * first의 트랜잭션을 열어 둔 채 second를 시작하고, second가 락을 기다리거나 끝난 뒤에 first를 커밋한다.
     * beforeOverlap을 주면 그것만 먼저 하고 first는 second가 시작된 뒤에 부른다.
     */
    private fun overlap(
        beforeOverlap: (() -> Unit)? = null,
        first: () -> Unit,
        second: () -> Unit,
    ): List<Result<Unit>> {
        val opened = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val firstResult = CompletableFuture.supplyAsync {
            runCatching {
                TransactionTemplate(transactionManager).executeWithoutResult {
                    (beforeOverlap ?: first)()
                    opened.countDown()
                    check(resume.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) { "second가 시작되지 않았다" }
                    if (beforeOverlap != null) first()
                }
            }
        }
        check(opened.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) { "first가 시작되지 않았다" }
        val secondResult = CompletableFuture.supplyAsync { runCatching(second) }
        waitUntilBlockedOrDone(secondResult)
        resume.countDown()
        return listOf(firstResult, secondResult).map { it.get(TIMEOUT_SECONDS, TimeUnit.SECONDS) }
    }

    private fun waitUntilBlockedOrDone(future: CompletableFuture<*>) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS)
        while (!future.isDone && lockWaits() == 0) {
            check(System.nanoTime() < deadline) { "second가 끝나지도 기다리지도 않는다" }
            Thread.sleep(POLL_MILLIS)
        }
    }

    private fun lockWaits(): Int = requireNotNull(
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() AND wait_event_type = 'Lock'",
            Int::class.java,
        ),
    )

    private fun createStudent(): Student {
        val created = accountService.create(
            StudentAccountCommand.Create(
                teacherId,
                classroomId,
                StudentConsentForm.CURRENT_VERSION,
                listOf(StudentAccountCommand.Student(2, 1, 1, "학생")),
            ),
        ).created.single()
        val membership = membershipRepository.findById(created.membershipId).orElseThrow()
        return Student(membership.userId, created.membershipId)
    }

    /** 첫 문제를 시작하고 첫 보기의 id를 돌려준다. */
    private fun startFirst(student: Student): Long {
        val attempt = attemptService.start(student.start(0))
        return requireNotNull(requireNotNull(attempt.current).question.options.first().id)
    }

    /** 같은 수업에는 다시 들어갈 수 없어 다른 수업의 반을 쓴다. */
    private fun joinCodeOfOtherCourse(): String {
        val otherClassroomId =
            classroomService.create(ClassroomCommand.Create(teacherId, createCourse("수학"), 1)).id
        return requireNotNull(
            classroomService.issueJoinCode(ClassroomCommand.IssueJoinCode(teacherId, otherClassroomId)).joinCode,
        )
    }

    private fun assertFailedWith(errorCode: ErrorCode, result: Result<Unit>) {
        assertThat(result.exceptionOrNull()).isInstanceOfSatisfying(BusinessException::class.java) {
            assertThat(it.errorCode).isEqualTo(errorCode)
        }
    }

    private fun assertNothingLeft(student: Student) {
        listOf("student_profiles", "classroom_memberships", "attempts").forEach { table ->
            assertThat(countOf(table, student)).`as`(table).isZero()
        }
    }

    private fun countOf(table: String, student: Student): Int = requireNotNull(
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM $table WHERE user_id = ?",
            Int::class.java,
            student.userId,
        ),
    )

    private inner class Student(val userId: UUID, val membershipId: Long) {
        fun start(questionIndex: Int) = AttemptCommand.Start(userId, classroomId, 1, questionIndex)

        fun answer(optionId: Long) = AttemptCommand.Answer(userId, classroomId, 1, 0, optionId, null)

        fun join(joinCode: String) = ClassroomMembershipCommand.Join(userId, joinCode)

        fun remove() = ClassroomMembershipCommand.RemoveStudent(teacherId, classroomId, membershipId)

        fun delete() = StudentAccountCommand.Delete(teacherId, classroomId, membershipId)
    }

    private companion object {
        const val TIMEOUT_SECONDS = 10L
        const val POLL_MILLIS = 20L
    }
}
