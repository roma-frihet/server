package com.romafrihet.server.teacher

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.admin.AccountSuspensionService
import com.romafrihet.server.admin.command.AdminCommand
import com.romafrihet.server.classroom.command.ClassroomCommand
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.course.command.CourseCommand
import com.romafrihet.server.lesson.AttemptOverrideService
import com.romafrihet.server.lesson.QuestionResult
import com.romafrihet.server.lesson.command.AttemptOverrideCommand
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.student.StudentProfileService
import com.romafrihet.server.teacher.command.StudentAccountCommand
import io.mockk.every
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.util.UUID

class StudentAccountDeleteFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var accountService: StudentAccountService

    @Autowired
    private lateinit var deletionService: StudentAccountDeletionService

    @Autowired
    private lateinit var profileService: StudentProfileService

    @Autowired
    private lateinit var overrideService: AttemptOverrideService

    @Autowired
    private lateinit var suspensionService: AccountSuspensionService

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @MockkBean(relaxUnitFun = true)
    private lateinit var supabaseAuthClient: SupabaseAuthClient

    @BeforeEach
    fun acceptEveryUser() {
        every { supabaseAuthClient.createUser(any(), any(), any()) } answers { firstArg() }
        every { supabaseAuthClient.deleteUser(any()) } returns true
    }

    @Test
    fun `계정을 지우면 모든 반의 기록이 사라지고 다른 학생 것은 남는다`() {
        val first = createClassroom(1)
        val second = createClassroom(2)
        val (student, other) = createStudents(first, 2)
        request(second, student.userId, "학생", "20101")
        val question = createQuestion(lessonNumber = 1)
        listOf(first, second).forEach { leaveRecord(it, student.userId, question) }
        leaveRecord(first, other.userId, question)
        suspensionService.suspend(AdminCommand.Suspend(UUID.randomUUID(), student.userId, "확인 필요"))
        assertThat(recordCounts(student.userId)).isEqualTo(Records(1, 2, 2, 2, 2, 1))

        deletionService.delete(StudentAccountCommand.Delete(teacherId, first, student.membershipId))

        assertThat(recordCounts(student.userId)).isEqualTo(Records(0, 0, 0, 0, 0, 0))
        assertThat(recordCounts(other.userId)).isEqualTo(Records(1, 1, 1, 1, 1, 0))
        verify(exactly = 1) { supabaseAuthClient.deleteUser(student.userId) }
        verify(exactly = 0) { supabaseAuthClient.deleteUser(other.userId) }
    }

    /** 예전에 내보내기와 응시가 겹쳐 멤버십 없이 남은 기록이다. 반으로 찾으면 놓친다. */
    @Test
    fun `멤버십이 없는 반에 남은 응시도 지운다`() {
        val first = createClassroom(1)
        val second = createClassroom(2)
        val (student, other) = createStudents(first, 2)
        val question = createQuestion(lessonNumber = 1)
        listOf(student, other).forEach { leaveRecord(second, it.userId, question) }

        deletionService.delete(StudentAccountCommand.Delete(teacherId, first, student.membershipId))

        assertThat(recordCounts(student.userId)).isEqualTo(Records(0, 0, 0, 0, 0, 0))
        assertThat(recordCounts(other.userId)).isEqualTo(Records(1, 1, 1, 1, 1, 0))
    }

    @Test
    fun `Supabase 삭제는 트랜잭션 밖에서 한다`() {
        val classroomId = createClassroom()
        val student = createStudents(classroomId, 1).single()
        val active = mutableListOf<Boolean>()
        every { supabaseAuthClient.deleteUser(any()) } answers {
            active += TransactionSynchronizationManager.isActualTransactionActive()
            true
        }

        deletionService.delete(StudentAccountCommand.Delete(teacherId, classroomId, student.membershipId))

        assertThat(active).containsExactly(false)
    }

    @Test
    fun `Supabase가 실패하면 아무것도 지우지 않는다`() {
        val classroomId = createClassroom()
        val student = createStudents(classroomId, 1).single()
        every { supabaseAuthClient.deleteUser(any()) } throws BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)

        assertErrorCode(ErrorCode.AUTH_PROVIDER_UNAVAILABLE) {
            deletionService.delete(StudentAccountCommand.Delete(teacherId, classroomId, student.membershipId))
        }

        assertThat(recordCounts(student.userId)).isEqualTo(Records(1, 1, 0, 0, 0, 0))
    }

    /** 첫 시도에서 Supabase 계정은 이미 지워졌으므로 두 번째는 없는 계정(false)이라고 답한다. */
    @Test
    fun `정리가 실패해도 다시 부르면 끝난다`() {
        val classroomId = createClassroom()
        val student = createStudents(classroomId, 1).single()
        leaveRecord(classroomId, student.userId, createQuestion(lessonNumber = 1))
        val command = StudentAccountCommand.Delete(teacherId, classroomId, student.membershipId)
        every { supabaseAuthClient.deleteUser(student.userId) } returnsMany listOf(true, false)

        // 마지막에 지우는 프로필을 외래 키로 붙잡아, 앞서 지운 기록까지 되돌아가는지 본다.
        jdbcTemplate.execute("CREATE TABLE test_profile_holders (id bigint REFERENCES student_profiles (id))")
        try {
            jdbcTemplate.update(
                "INSERT INTO test_profile_holders SELECT id FROM student_profiles WHERE user_id = ?",
                student.userId,
            )
            assertThatThrownBy { deletionService.delete(command) }
                .isInstanceOf(DataIntegrityViolationException::class.java)
        } finally {
            jdbcTemplate.execute("DROP TABLE test_profile_holders")
        }
        assertThat(recordCounts(student.userId)).isEqualTo(Records(1, 1, 1, 1, 1, 0))

        deletionService.delete(command)

        assertThat(recordCounts(student.userId)).isEqualTo(Records(0, 0, 0, 0, 0, 0))
    }

    @Test
    fun `스스로 가입한 학생과 다른 교사가 만든 학생은 SA003이다`() {
        val classroomId = createClassroom()
        profileService.create(studentCommand(studentId, schoolId, 3, 1, 1, "홍길동"))
        val selfSignedUp = request(classroomId, studentId, "홍길동", "30101")
        val otherTeacherId = UUID.randomUUID()
        val othersStudent = createStudents(classroomOf(otherTeacherId), 1, otherTeacherId).single()
        val joined = request(classroomId, othersStudent.userId, "학생", "20101")

        listOf(selfSignedUp, joined).forEach { membership ->
            assertErrorCode(ErrorCode.STUDENT_ACCOUNT_NOT_CREATED_BY_TEACHER) {
                deletionService.delete(
                    StudentAccountCommand.Delete(teacherId, classroomId, requireNotNull(membership.id)),
                )
            }
        }

        assertThat(recordCounts(studentId)).isEqualTo(Records(1, 1, 0, 0, 0, 0))
        verify(exactly = 0) { supabaseAuthClient.deleteUser(any()) }
    }

    @Test
    fun `다른 교사의 반에도 있으면 SA004다`() {
        val classroomId = createClassroom()
        val student = createStudents(classroomId, 1).single()
        request(classroomOf(UUID.randomUUID()), student.userId, "학생", "20101")

        assertErrorCode(ErrorCode.STUDENT_ACCOUNT_IN_OTHER_CLASSROOM) {
            deletionService.delete(StudentAccountCommand.Delete(teacherId, classroomId, student.membershipId))
        }

        assertThat(recordCounts(student.userId)).isEqualTo(Records(1, 2, 0, 0, 0, 0))
        verify(exactly = 0) { supabaseAuthClient.deleteUser(any()) }
    }

    @Test
    fun `다른 교사의 반이나 그 반에 없는 멤버십은 404다`() {
        val classroomId = createClassroom(1)
        val student = createStudents(classroomId, 1).single()
        val command = StudentAccountCommand.Delete(teacherId, classroomId, student.membershipId)

        listOf(
            command.copy(userId = UUID.randomUUID()),
            command.copy(classroomId = createClassroom(2)),
            command.copy(membershipId = Long.MAX_VALUE),
        ).forEach { assertErrorCode(ErrorCode.NOT_FOUND) { deletionService.delete(it) } }

        assertThat(recordCounts(student.userId)).isEqualTo(Records(1, 1, 0, 0, 0, 0))
        verify(exactly = 0) { supabaseAuthClient.deleteUser(any()) }
    }

    private fun createStudents(classroomId: Long, count: Int, userId: UUID = teacherId): List<Student> {
        val students = List(count) { StudentAccountCommand.Student(2, 1, it + 1, "학생$it") }
        return accountService
            .create(StudentAccountCommand.Create(userId, classroomId, StudentConsentForm.CURRENT_VERSION, students))
            .created
            .map {
                val membership = membershipRepository.findById(it.membershipId).orElseThrow()
                Student(membership.userId, it.membershipId)
            }
    }

    private fun classroomOf(userId: UUID): Long {
        val courseId = courseService.create(CourseCommand.Create(userId, schoolId, 2, subjectId("과학"))).id
        return classroomService.create(ClassroomCommand.Create(userId, courseId, 1)).id
    }

    /** 응시와 응답, 교사의 재채점을 남긴다. */
    private fun leaveRecord(classroomId: Long, userId: UUID, questionId: Long) {
        submit(classroomId, userId, questionId, correct = false)
        val attempt =
            requireNotNull(attemptRepository.findByClassroomIdAndLessonNumberAndUserId(classroomId, 1, userId))
        val answer = attemptAnswerRepository.findAllByAttemptIdOrderByQuestionIndexAsc(requireNotNull(attempt.id))
        overrideService.override(
            AttemptOverrideCommand.Update(teacherId, requireNotNull(answer.single().id), QuestionResult.RIGHT),
        )
    }

    private fun recordCounts(userId: UUID) = Records(
        profiles = count("student_profiles p WHERE p.user_id = ?", userId),
        memberships = count("classroom_memberships m WHERE m.user_id = ?", userId),
        attempts = count("attempts t WHERE t.user_id = ?", userId),
        answers = count("attempt_answers a JOIN attempts t ON t.id = a.attempt_id WHERE t.user_id = ?", userId),
        overrides = count(
            "result_overrides r JOIN attempt_answers a ON a.id = r.attempt_answer_id " +
                "JOIN attempts t ON t.id = a.attempt_id WHERE t.user_id = ?",
            userId,
        ),
        suspensions = count("account_suspensions s WHERE s.user_id = ?", userId),
    )

    private fun count(fromWhere: String, vararg args: Any): Int =
        requireNotNull(jdbcTemplate.queryForObject("SELECT count(*) FROM $fromWhere", Int::class.java, *args))

    private class Student(val userId: UUID, val membershipId: Long)

    private data class Records(
        val profiles: Int,
        val memberships: Int,
        val attempts: Int,
        val answers: Int,
        val overrides: Int,
        val suspensions: Int,
    )
}
