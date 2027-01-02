package com.romafrihet.server.student

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerInterceptor
import java.util.UUID

/**
 * 비밀번호를 바꿔야 하는 학생은 [AllowedBeforePasswordChange]를 붙인 핸들러만 부를 수 있다.
 * 기본이 막기라서 새로 만든 학생 API는 따로 등록하지 않아도 막힌다.
 */
class StudentPasswordGateInterceptor(private val studentPasswordService: StudentPasswordService) :
    HandlerInterceptor {
    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        if (handler is HandlerMethod && isBlocked(request, handler)) {
            throw BusinessException(ErrorCode.STUDENT_PASSWORD_CHANGE_REQUIRED)
        }
        return true
    }

    private fun isBlocked(request: HttpServletRequest, handler: HandlerMethod): Boolean {
        // 인증이 없는 요청은 보안 필터가 판단한다.
        val userId = userIdOrNull(request) ?: return false
        // 교사와 관리자는 학생 가입 정보가 없으므로 DB를 읽지 않는다. 순서를 바꾸면 조회가 늘어난다.
        return STAFF_ROLES.none(request::isUserInRole) &&
            !handler.hasMethodAnnotation(AllowedBeforePasswordChange::class.java) &&
            studentPasswordService.isChangeRequired(userId)
    }

    private fun userIdOrNull(request: HttpServletRequest): UUID? =
        request.userPrincipal?.name?.let { runCatching { UUID.fromString(it) }.getOrNull() }

    private companion object {
        val STAFF_ROLES = listOf("TEACHER", "ADMIN")
    }
}
