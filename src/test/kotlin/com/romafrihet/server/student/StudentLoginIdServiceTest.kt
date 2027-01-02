package com.romafrihet.server.student

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.student.command.StudentLoginIdCommand
import com.romafrihet.server.student.dto.StudentProfileDto
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionSystemException
import java.util.UUID

@ExtendWith(OutputCaptureExtension::class)
class StudentLoginIdServiceTest {
    private val userId = UUID.randomUUID()
    private val profileRepository = mockk<StudentProfileRepository>()
    private val profileService = mockk<StudentProfileService>()
    private val supabaseAuthClient = mockk<SupabaseAuthClient>()
    private val transactionManager = mockk<PlatformTransactionManager>(relaxed = true)
    private val service = StudentLoginIdService(
        studentProfileRepository = profileRepository,
        studentProfileService = profileService,
        studentLoginEmailPolicy = mockk { every { emailOf(any()) } answers { "${firstArg<String>()}@example.com" } },
        supabaseAuthClient = supabaseAuthClient,
        transactionManager = transactionManager,
    )

    /** DB에 저장된 아이디다. 커밋된 값만 담고, 읽을 때마다 새 엔티티를 준다. */
    private var savedLoginId = OLD

    @BeforeEach
    fun setUp() {
        every { profileRepository.findByUserId(userId) } answers {
            val current = savedLoginId
            mockk(relaxUnitFun = true) { every { loginId } returns current }
        }
        every { profileRepository.existsByLoginId(any()) } returns false
        every { profileService.find(userId) } returns dto
        justRun { supabaseAuthClient.updateEmail(any(), any()) }
    }

    /** 겹친 요청 때문에 이메일만 어긋났을 수 있다. 건너뛰면 같은 아이디로 다시 요청해도 고쳐지지 않는다. */
    @Test
    fun `지금 아이디와 같아도 이메일을 그 아이디로 맞춘다`() {
        assertThat(service.change(StudentLoginIdCommand.Change(userId, OLD))).isEqualTo(dto)

        verify(exactly = 1) { supabaseAuthClient.updateEmail(any(), any()) }
        verify(exactly = 1) { supabaseAuthClient.updateEmail(userId, OLD_EMAIL) }
    }

    @Test
    fun `같은 아이디로 맞추는 사이 다른 요청이 바꿨으면 바뀐 아이디에 이메일을 맞춘다`() {
        every { supabaseAuthClient.updateEmail(userId, OLD_EMAIL) } answers { savedLoginId = NEW }

        assertThatThrownBy { service.change(StudentLoginIdCommand.Change(userId, OLD)) }
            .isInstanceOfSatisfying(BusinessException::class.java) {
                assertThat(it.errorCode).isEqualTo(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED)
            }

        verifyOrder {
            supabaseAuthClient.updateEmail(userId, OLD_EMAIL)
            supabaseAuthClient.updateEmail(userId, NEW_EMAIL)
        }
    }

    @Test
    fun `이미 쓰는 아이디면 SP005이고 Supabase를 부르지 않는다`() {
        every { profileRepository.existsByLoginId(NEW) } returns true

        assertFails(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED)

        verify(exactly = 0) { supabaseAuthClient.updateEmail(any(), any()) }
    }

    /** Supabase가 거절했으므로 되돌릴 것도 없다. */
    @Test
    fun `가입 정보 없이 계정만 있는 아이디도 SP005다`() {
        every { supabaseAuthClient.updateEmail(userId, NEW_EMAIL) } throws
            BusinessException(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED)

        assertFails(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED)

        verify(exactly = 1) { supabaseAuthClient.updateEmail(any(), any()) }
        verify(exactly = 1) { transactionManager.commit(any()) }
    }

    @Test
    fun `저장이 유일 제약에 걸리면 이메일을 되돌리고 SP005다`() {
        failSecondCommit(DataIntegrityViolationException("중복"))

        assertFails(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED)

        verifyOrder {
            supabaseAuthClient.updateEmail(userId, NEW_EMAIL)
            supabaseAuthClient.updateEmail(userId, OLD_EMAIL)
        }
    }

    /** 응답만 못 받고 이메일은 바뀌었을 수 있다. 그대로 두면 학생이 아는 아이디로 로그인하지 못한다. */
    @Test
    fun `인증 서비스의 응답을 못 받아도 이메일을 되돌린다`() {
        every { supabaseAuthClient.updateEmail(userId, NEW_EMAIL) } throws
            BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)

        assertFails(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)

        verify(exactly = 1) { supabaseAuthClient.updateEmail(userId, OLD_EMAIL) }
    }

    /** 커밋된 뒤 응답만 잃었다면 옛 이메일로 되돌려서는 안 된다. */
    @Test
    fun `이미 저장된 뒤에 난 오류면 저장된 아이디에 이메일을 맞춘다`() {
        failSecondCommit(TransactionSystemException("응답 유실")) { savedLoginId = NEW }

        assertThatThrownBy { service.change(StudentLoginIdCommand.Change(userId, NEW)) }
            .isInstanceOf(TransactionSystemException::class.java)

        verify(exactly = 0) { supabaseAuthClient.updateEmail(userId, OLD_EMAIL) }
    }

    /** 두 화면에서 서로 다른 아이디로 바꾼 경우다. 늦은 쪽이 덮어쓰면 이메일과 저장한 아이디가 어긋난다. */
    @Test
    fun `그사이 다른 요청이 아이디를 바꿨으면 그 아이디에 이메일을 맞추고 SP005다`() {
        every { supabaseAuthClient.updateEmail(userId, NEW_EMAIL) } answers { savedLoginId = "other_01" }

        assertFails(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED)

        verify(exactly = 1) { supabaseAuthClient.updateEmail(userId, "other_01@example.com") }
    }

    @Test
    fun `되돌리기가 실패해도 원래 오류를 주고 userId만 남긴다`(output: CapturedOutput) {
        failSecondCommit(DataIntegrityViolationException("중복"))
        every { supabaseAuthClient.updateEmail(userId, OLD_EMAIL) } throws
            BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)

        assertFails(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED)

        assertThat(output.all.lines()).anyMatch { it.contains("ERROR") && it.contains(userId.toString()) }
        assertThat(output.all).doesNotContain(OLD, NEW)
    }

    @Test
    fun `가입 정보가 없으면 SP003이다`() {
        every { profileRepository.findByUserId(userId) } returns null

        assertFails(ErrorCode.STUDENT_PROFILE_REQUIRED)

        verify(exactly = 0) { supabaseAuthClient.updateEmail(any(), any()) }
    }

    /** 첫 커밋은 사전 확인, 두 번째가 저장이다. */
    private fun failSecondCommit(exception: RuntimeException, beforeThrow: () -> Unit = {}) {
        var commits = 0
        every { transactionManager.commit(any()) } answers {
            if (++commits == 2) {
                beforeThrow()
                throw exception
            }
        }
    }

    private fun assertFails(errorCode: ErrorCode) {
        assertThatThrownBy { service.change(StudentLoginIdCommand.Change(userId, NEW)) }
            .isInstanceOfSatisfying(BusinessException::class.java) { assertThat(it.errorCode).isEqualTo(errorCode) }
    }

    private companion object {
        const val OLD = "sky0001"
        const val NEW = "kim_01"
        const val OLD_EMAIL = "$OLD@example.com"
        const val NEW_EMAIL = "$NEW@example.com"
        val dto = StudentProfileDto(
            schoolId = 1L,
            schoolName = "다원중학교",
            grade = 2,
            classNumber = 1,
            seatNumber = 1,
            studentNumber = "20101",
            name = "홍길동",
            loginId = OLD,
            mustChangePassword = true,
            studentCode = "AB23CD",
            isTeacherConfirmed = true,
        )
    }
}
