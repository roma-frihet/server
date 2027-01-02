package com.romafrihet.server.student

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.web.method.HandlerMethod
import java.security.Principal
import java.util.UUID

class StudentPasswordGateInterceptorTest {
    private val studentPasswordService = mockk<StudentPasswordService>()
    private val interceptor = StudentPasswordGateInterceptor(studentPasswordService)
    private val userId = UUID.randomUUID()

    @Test
    fun `변경이 필요 없는 학생은 통과한다`() {
        every { studentPasswordService.isChangeRequired(userId) } returns false

        assertThat(preHandle(request(userId.toString()), "blocked")).isTrue()
    }

    @ParameterizedTest
    @ValueSource(strings = ["TEACHER", "ADMIN"])
    fun `교사와 관리자 요청은 DB를 읽지 않고 통과한다`(role: String) {
        val request = request(userId.toString()).apply { addUserRole(role) }

        assertThat(preHandle(request, "blocked")).isTrue()

        verify(exactly = 0) { studentPasswordService.isChangeRequired(any()) }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = ["anonymousUser"])
    fun `인증이 없거나 사용자 id가 UUID가 아니면 통과한다`(name: String?) {
        assertThat(preHandle(request(name), "blocked")).isTrue()

        verify(exactly = 0) { studentPasswordService.isChangeRequired(any()) }
    }

    @Test
    fun `컨트롤러 핸들러가 아니면 통과한다`() {
        val passed = interceptor.preHandle(request(userId.toString()), MockHttpServletResponse(), Any())

        assertThat(passed).isTrue()
        verify(exactly = 0) { studentPasswordService.isChangeRequired(any()) }
    }

    @Test
    fun `허용 표시가 있는 핸들러는 DB를 읽지 않고 통과한다`() {
        assertThat(preHandle(request(userId.toString()), "allowed")).isTrue()

        verify(exactly = 0) { studentPasswordService.isChangeRequired(any()) }
    }

    @Test
    fun `변경이 필요한 학생은 SP007이다`() {
        every { studentPasswordService.isChangeRequired(userId) } returns true

        assertThatThrownBy { preHandle(request(userId.toString()), "blocked") }
            .isInstanceOfSatisfying(BusinessException::class.java) {
                assertThat(it.errorCode).isEqualTo(ErrorCode.STUDENT_PASSWORD_CHANGE_REQUIRED)
            }
    }

    private fun request(principalName: String?) = MockHttpServletRequest().apply {
        userPrincipal = principalName?.let { name -> Principal { name } }
    }

    private fun preHandle(request: MockHttpServletRequest, handlerName: String): Boolean = interceptor.preHandle(
        request,
        MockHttpServletResponse(),
        HandlerMethod(Handlers(), Handlers::class.java.getMethod(handlerName)),
    )

    class Handlers {
        @AllowedBeforePasswordChange
        fun allowed() = Unit

        fun blocked() = Unit
    }
}
