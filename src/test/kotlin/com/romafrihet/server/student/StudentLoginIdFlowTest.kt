package com.romafrihet.server.student

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.student.command.StudentLoginIdCommand
import io.mockk.every
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.util.UUID

class StudentLoginIdFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var loginIdService: StudentLoginIdService

    @Autowired
    private lateinit var profileService: StudentProfileService

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @MockkBean(relaxUnitFun = true)
    private lateinit var supabaseAuthClient: SupabaseAuthClient

    private val oldLoginId = newLoginId()
    private val loginId = newLoginId()

    @BeforeEach
    fun signUp() {
        profileService.create(studentCommand(studentId, schoolId, 3, 1, 1, "홍길동", oldLoginId))
        jdbcTemplate.update("UPDATE student_profiles SET must_change_password = true WHERE user_id = ?", studentId)
    }

    @Test
    fun `아이디를 바꾸면 이메일과 저장한 아이디가 함께 바뀐다`() {
        val result = loginIdService.change(StudentLoginIdCommand.Change(studentId, loginId))

        assertThat(result.loginId).isEqualTo(loginId)
        val saved = requireNotNull(profileService.find(studentId))
        assertThat(saved.loginId).isEqualTo(loginId)
        assertThat(saved.mustChangePassword).isTrue()
        verify(exactly = 1) { supabaseAuthClient.updateEmail(any(), any()) }
        verify(exactly = 1) { supabaseAuthClient.updateEmail(studentId, studentLoginEmailPolicy.emailOf(loginId)) }
    }

    @Test
    fun `Supabase 호출은 트랜잭션 밖에서 한다`() {
        val active = mutableListOf<Boolean>()
        every { supabaseAuthClient.updateEmail(any(), any()) } answers {
            active += TransactionSynchronizationManager.isActualTransactionActive()
        }

        loginIdService.change(StudentLoginIdCommand.Change(studentId, loginId))

        assertThat(active).containsExactly(false)
    }

    /** 확인과 저장 사이에 다른 학생이 같은 아이디로 가입한 경우다. 실제 유일 제약이 거부한다. */
    @Test
    fun `그사이 다른 학생이 가져간 아이디면 이메일을 되돌리고 SP005다`() {
        every { supabaseAuthClient.updateEmail(studentId, studentLoginEmailPolicy.emailOf(loginId)) } answers {
            profileService.create(studentCommand(UUID.randomUUID(), schoolId, 3, 1, 2, "다른 학생", loginId))
        }

        assertErrorCode(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED) {
            loginIdService.change(StudentLoginIdCommand.Change(studentId, loginId))
        }

        verify(exactly = 1) { supabaseAuthClient.updateEmail(studentId, studentLoginEmailPolicy.emailOf(oldLoginId)) }
        assertThat(requireNotNull(profileService.find(studentId)).loginId).isEqualTo(oldLoginId)
    }

    private fun newLoginId() = "stu" + UUID.randomUUID().toString().replace("-", "").take(12)
}
