package com.romafrihet.server.teacher

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.student.StudentProfile
import com.romafrihet.server.student.StudentProfileRepository
import com.romafrihet.server.teacher.command.StudentAccountCommand
import io.mockk.every
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.tuple
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

class StudentAccountCreateFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var accountService: StudentAccountService

    @Autowired
    private lateinit var profileRepository: StudentProfileRepository

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @MockkBean(relaxUnitFun = true)
    private lateinit var supabaseAuthClient: SupabaseAuthClient

    /** createUser를 부른 순서대로 쌓는다. */
    private val calls = mutableListOf<CreateUserCall>()

    @BeforeEach
    fun acceptEveryUser() = stubCreateUser { }

    @Test
    fun `만든 학생은 바로 반에 들어가고 비밀번호를 바꿔야 한다`() {
        val classroomId = createClassroom()

        val result = accountService.create(command(classroomId, student(7, "홍길동"), student(8, "파란고래")))

        assertThat(result.failed).isEmpty()
        assertThat(result.created)
            .extracting({ it.rowIndex }, { it.name }, { it.grade }, { it.classNumber }, { it.seatNumber })
            .containsExactly(tuple(0, "홍길동", 2, 1, 7), tuple(1, "파란고래", 2, 1, 8))
        assertThat(result.created).allSatisfy { assertThat(it.password).matches("^[a-z2-9]{8}$") }
        assertThat(calls.map { it.email }).isEqualTo(result.created.map { studentLoginEmailPolicy.emailOf(it.loginId) })
        assertThat(calls.map { it.password }).isEqualTo(result.created.map { it.password })

        val memberships = membershipRepository.findAllByClassroomIdOrderByIdAsc(classroomId)
        assertThat(memberships.map { it.id }).isEqualTo(result.created.map { it.membershipId })
        assertThat(memberships.map { it.userId }).isEqualTo(calls.map { it.userId })
        assertThat(memberships.map { it.studentName }).containsExactly("홍길동", "파란고래")
        assertThat(memberships.map { it.studentNumber }).containsExactly("20107", "20108")

        val profiles = calls.map { profileOf(it.userId) }
        assertThat(profiles).allSatisfy {
            assertThat(it.mustChangePassword).isTrue()
            assertThat(it.school.id).isEqualTo(schoolId)
        }
        assertThat(profiles.map { it.loginId }).isEqualTo(result.created.map { it.loginId })
        assertThat(profiles.map { it.studentCode }).isEqualTo(result.created.map { it.studentCode })
        assertThat(profiles.map { it.studentCode }).doesNotHaveDuplicates().allMatch { it.length == 6 }
    }

    @Test
    fun `학생마다 확인한 교사와 시각과 동의서 버전을 남긴다`() {
        val classroomId = createClassroom()
        val before = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS)

        accountService.create(command(classroomId, student(1), student(2)))

        val after = LocalDateTime.now().plus(1, ChronoUnit.MICROS)
        val profiles = calls.map { profileOf(it.userId) }
        assertThat(profiles).hasSize(2).allSatisfy {
            assertThat(it.createdByUserId).isEqualTo(teacherId)
            assertThat(it.consentFormVersion).isEqualTo("1.0")
            assertThat(it.consentConfirmedAt).isBetween(before, after)
        }
        assertThat(profiles.map { it.consentConfirmedAt }.toSet()).hasSize(1)
        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT count(age_confirmed_at) FROM student_profiles WHERE created_by_user_id = ?",
                Int::class.java,
                teacherId,
            ),
        ).isZero()
    }

    @Test
    fun `Supabase 호출은 트랜잭션 밖에서 한다`() {
        val classroomId = createClassroom()
        val active = mutableListOf<Boolean>()
        stubCreateUser {
            active += TransactionSynchronizationManager.isActualTransactionActive()
            if (calls.size == 2) throw BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)
        }
        every { supabaseAuthClient.deleteUser(any()) } answers {
            active += TransactionSynchronizationManager.isActualTransactionActive()
        }

        accountService.create(command(classroomId, student(1), student(2)))

        assertThat(active).containsExactly(false, false, false)
    }

    @Test
    fun `학교에 없는 학년은 그 행만 실패한다`() {
        val classroomId = createClassroom()

        val result = accountService.create(command(classroomId, student(1), student(2, grade = 4)))

        assertThat(result.created.map { it.rowIndex }).containsExactly(0)
        assertThat(result.failed).extracting({ it.rowIndex }, { it.code }, { it.message })
            .containsExactly(tuple(1, "SC002", "이 학교에 없는 학년입니다."))
        assertThat(calls).hasSize(1)
    }

    @Test
    fun `아이디가 겹치면 새 아이디로 다시 만든다`() {
        val classroomId = createClassroom()
        stubCreateUser { if (calls.size == 1) throw BusinessException(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED) }

        val result = accountService.create(command(classroomId, student(1)))

        assertThat(calls).hasSize(2)
        assertThat(calls.map { it.userId }).doesNotHaveDuplicates()
        assertThat(calls.map { it.email }).doesNotHaveDuplicates()
        val created = result.created.single()
        assertThat(studentLoginEmailPolicy.emailOf(created.loginId)).isEqualTo(calls.last().email)
        assertThat(created.password).isEqualTo(calls.last().password)
        assertThat(profileOf(calls.last().userId).loginId).isEqualTo(created.loginId)
        // 거절된 생성은 계정이 없으므로 지우지 않는다.
        verify(exactly = 0) { supabaseAuthClient.deleteUser(any()) }
    }

    @Test
    fun `세 번 겹치면 그 행만 SA001이다`() {
        val classroomId = createClassroom()
        stubCreateUser { if (calls.size <= 3) throw BusinessException(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED) }

        val result = accountService.create(command(classroomId, student(1), student(2)))

        assertThat(calls).hasSize(4)
        assertThat(result.failed).extracting({ it.rowIndex }, { it.code }).containsExactly(tuple(0, "SA001"))
        assertThat(result.created.map { it.rowIndex }).containsExactly(1)
    }

    @Test
    fun `인증 서비스가 멈추면 지우기를 시도하고 남은 행은 부르지 않는다`() {
        val classroomId = createClassroom()
        stubCreateUser { if (calls.size == 2) throw BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE) }
        every { supabaseAuthClient.deleteUser(any()) } throws BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)

        val result = accountService.create(command(classroomId, student(1), student(2), student(3)))

        assertThat(result.created.map { it.rowIndex }).containsExactly(0)
        assertThat(result.failed).extracting({ it.rowIndex }, { it.code })
            .containsExactly(tuple(1, "AU003"), tuple(2, "AU003"))
        assertThat(calls).hasSize(2)
        verify(exactly = 1) { supabaseAuthClient.deleteUser(any()) }
        verify(exactly = 1) { supabaseAuthClient.deleteUser(calls[1].userId) }
        assertThat(membershipRepository.findAllByClassroomIdOrderByIdAsc(classroomId).map { it.userId })
            .containsExactly(calls[0].userId)
    }

    @Test
    fun `실패한 행은 이유가 달라도 요청 순서대로 온다`() {
        val classroomId = createClassroom()
        stubCreateUser { throw BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE) }

        val result = accountService.create(command(classroomId, student(1), student(2, grade = 4), student(3)))

        assertThat(result.created).isEmpty()
        assertThat(result.failed).extracting({ it.rowIndex }, { it.code })
            .containsExactly(tuple(0, "AU003"), tuple(1, "SC002"), tuple(2, "AU003"))
    }

    @Test
    fun `저장이 실패하면 만든 계정을 모두 지운다`() {
        val classroomId = createClassroom()
        stubCreateUser { if (calls.size == 3) classroomRepository.deleteById(classroomId) }
        every { supabaseAuthClient.deleteUser(any()) } answers {
            if (firstArg<UUID>() == calls[0].userId) throw BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)
        }

        assertErrorCode(ErrorCode.NOT_FOUND) {
            accountService.create(command(classroomId, student(1), student(2), student(3)))
        }

        assertEveryCallDeletedAndNothingSaved(3)
    }

    /** DB가 거부한 경우다. 먼저 저장한 프로필도 함께 되돌아가야 한다. */
    @Test
    fun `멤버십 저장이 실패해도 프로필이 남지 않고 만든 계정을 지운다`() {
        val classroomId = createClassroom()

        assertThatThrownBy {
            jdbcTemplate.execute(
                "ALTER TABLE classroom_memberships ADD CONSTRAINT ck_test_reject CHECK (student_name <> '거부')",
            )
            try {
                accountService.create(command(classroomId, student(1), student(2, "거부")))
            } finally {
                jdbcTemplate.execute("ALTER TABLE classroom_memberships DROP CONSTRAINT ck_test_reject")
            }
        }.hasStackTraceContaining("ck_test_reject")

        assertEveryCallDeletedAndNothingSaved(2)
    }

    /** 호출 도중 죽은 행은 계정이 생겼는지 알 수 없으므로 그 행까지 지운다. */
    @Test
    fun `예상 밖 예외면 부르던 계정까지 지우고 원래 예외를 던진다`() {
        val classroomId = createClassroom()
        stubCreateUser { check(calls.size != 2) { "예상 밖" } }

        assertThatThrownBy { accountService.create(command(classroomId, student(1), student(2), student(3))) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("예상 밖")

        assertEveryCallDeletedAndNothingSaved(2)
    }

    @Test
    fun `동의서 버전이 지금과 다르면 SA002이고 Supabase를 부르지 않는다`() {
        val classroomId = createClassroom()

        assertErrorCode(ErrorCode.STUDENT_ACCOUNT_CONSENT_FORM_OUTDATED) {
            accountService.create(command(classroomId, student(1)).copy(consentFormVersion = "0.9"))
        }

        assertThat(calls).isEmpty()
    }

    @Test
    fun `다른 교사의 반이면 404이고 Supabase를 부르지 않는다`() {
        val classroomId = createClassroom()

        assertErrorCode(ErrorCode.NOT_FOUND) {
            accountService.create(command(classroomId, student(1)).copy(userId = UUID.randomUUID()))
        }

        assertThat(calls).isEmpty()
    }

    private fun assertEveryCallDeletedAndNothingSaved(callCount: Int) {
        assertThat(calls).hasSize(callCount)
        calls.forEach { call ->
            verify(exactly = 1) { supabaseAuthClient.deleteUser(call.userId) }
            assertThat(profileRepository.existsByUserId(call.userId)).isFalse()
            assertThat(membershipRepository.findAllByUserIdOrderByClassroomCourseSchoolYearDescIdAsc(call.userId))
                .isEmpty()
        }
    }

    private fun stubCreateUser(onCall: () -> Unit) {
        every { supabaseAuthClient.createUser(any(), any(), any()) } answers {
            calls += CreateUserCall(firstArg(), secondArg(), thirdArg())
            onCall()
            firstArg()
        }
    }

    private fun profileOf(userId: UUID): StudentProfile = requireNotNull(profileRepository.findByUserId(userId))

    private fun student(seatNumber: Int, name: String = "학생$seatNumber", grade: Int = 2) =
        StudentAccountCommand.Student(grade = grade, classNumber = 1, seatNumber = seatNumber, name = name)

    private fun command(classroomId: Long, vararg students: StudentAccountCommand.Student) =
        StudentAccountCommand.Create(teacherId, classroomId, "1.0", students.toList())

    private class CreateUserCall(val userId: UUID, val email: String, val password: String)
}
