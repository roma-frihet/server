package com.romafrihet.server.teacher

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.student.StudentCodeGenerator
import com.romafrihet.server.student.StudentLoginIdAllocator
import com.romafrihet.server.student.StudentProfile
import com.romafrihet.server.student.StudentProfileRepository
import com.romafrihet.server.student.TemporaryPasswordGenerator
import com.romafrihet.server.teacher.command.StudentAccountCommand
import io.mockk.every
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.tuple
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.CannotCreateTransactionException
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.TransactionStatus
import org.springframework.transaction.TransactionSystemException
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.Clock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

@ExtendWith(OutputCaptureExtension::class)
class StudentAccountCreateFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var accountService: StudentAccountService

    @Autowired
    private lateinit var profileRepository: StudentProfileRepository

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var studentLoginIdAllocator: StudentLoginIdAllocator

    @Autowired
    private lateinit var studentCodeGenerator: StudentCodeGenerator

    @Autowired
    private lateinit var temporaryPasswordGenerator: TemporaryPasswordGenerator

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @MockkBean(relaxUnitFun = true)
    private lateinit var supabaseAuthClient: SupabaseAuthClient

    /** createUser를 부른 순서대로 쌓는다. */
    private val calls = mutableListOf<CreateUserCall>()

    @BeforeEach
    fun acceptEveryUser() {
        stubCreateUser { }
        every { supabaseAuthClient.deleteUser(any()) } returns true
    }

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
            true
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

    /** 늦게 처리된 생성 요청이 지우기보다 나중에 끝날 수 있다. 지워졌다고 믿지 않고 확인할 수 있게 남긴다. */
    @Test
    fun `지우려던 계정이 없으면 생성 여부를 모른다고 userId를 남긴다`(output: CapturedOutput) {
        val classroomId = createClassroom()
        stubCreateUser { throw BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE) }
        every { supabaseAuthClient.deleteUser(any()) } returns false

        accountService.create(command(classroomId, student(1)))

        assertThat(output.all.lines()).anyMatch {
            it.contains("생성 여부") && it.contains(calls.single().userId.toString())
        }
    }

    @Test
    fun `계정을 지웠으면 생성 여부를 모른다고 남기지 않는다`(output: CapturedOutput) {
        val classroomId = createClassroom()
        stubCreateUser { throw BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE) }

        accountService.create(command(classroomId, student(1)))

        assertThat(output.all).doesNotContain("생성 여부")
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
            true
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

    /** 커밋은 됐는데 응답을 받기 전에 DB 연결이 끊긴 경우다. 지우면 로그인할 수 없는 학생이 반에 남는다. */
    @Test
    fun `예외가 났어도 이미 저장된 계정은 지우지 않는다`() {
        val classroomId = createClassroom()
        val service = accountServiceWith(FailAfterCommitTransactionManager(transactionManager, failingCommit = 2))

        assertThatThrownBy { service.create(command(classroomId, student(1), student(2))) }
            .isInstanceOf(TransactionSystemException::class.java)

        assertThat(calls).hasSize(2).allSatisfy { assertThat(profileRepository.existsByUserId(it.userId)).isTrue() }
        verify(exactly = 0) { supabaseAuthClient.deleteUser(any()) }
    }

    /** 저장됐는지 모르는 채로 지우는 것보다 남겨 두고 사람이 확인하는 편이 안전하다. */
    @Test
    fun `저장 여부를 확인하지 못하면 지우지 않고 userId를 남긴다`(output: CapturedOutput) {
        val classroomId = createClassroom()
        val service = accountServiceWith(
            FailAfterCommitTransactionManager(transactionManager, failingCommit = 2, isBrokenAfterwards = true),
        )

        assertThatThrownBy { service.create(command(classroomId, student(1), student(2))) }
            .isInstanceOf(TransactionSystemException::class.java)
            .hasMessage("응답 유실")

        verify(exactly = 0) { supabaseAuthClient.deleteUser(any()) }
        val errors = output.all.lines().filter { it.contains("ERROR") && it.contains("StudentAccountService") }
        assertThat(calls).hasSize(2).allSatisfy { call ->
            assertThat(errors).anyMatch { it.contains(call.userId.toString()) }
        }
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

    private fun accountServiceWith(transactionManager: PlatformTransactionManager) = StudentAccountService(
        classroomRepository = classroomRepository,
        classroomMembershipRepository = membershipRepository,
        studentProfileRepository = profileRepository,
        studentLoginIdAllocator = studentLoginIdAllocator,
        studentLoginEmailPolicy = studentLoginEmailPolicy,
        studentCodeGenerator = studentCodeGenerator,
        temporaryPasswordGenerator = temporaryPasswordGenerator,
        supabaseAuthClient = supabaseAuthClient,
        clock = Clock.systemDefaultZone(),
        transactionManager = transactionManager,
    )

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

    /** 몇 번째 커밋을 실제로 마친 뒤 예외를 던진다. */
    private class FailAfterCommitTransactionManager(
        private val delegate: PlatformTransactionManager,
        private val failingCommit: Int,
        private val isBrokenAfterwards: Boolean = false,
    ) : PlatformTransactionManager by delegate {
        private var commits = 0

        override fun getTransaction(definition: TransactionDefinition?): TransactionStatus {
            if (isBrokenAfterwards && commits >= failingCommit) throw CannotCreateTransactionException("연결 없음")
            return delegate.getTransaction(definition)
        }

        override fun commit(status: TransactionStatus) {
            delegate.commit(status)
            if (++commits == failingCommit) throw TransactionSystemException("응답 유실")
        }
    }
}
