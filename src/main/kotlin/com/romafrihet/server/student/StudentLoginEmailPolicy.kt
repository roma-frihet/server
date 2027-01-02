package com.romafrihet.server.student

import org.springframework.stereotype.Component

/**
 * 학생은 아이디로 로그인한다. Supabase Auth가 이메일만 받으므로 프론트가 아이디를
 * `{아이디}@{학생 도메인}` 모양으로 바꿔 가입시키고, 서버는 가입 정보를 저장할 때 토큰의 이메일에서
 * 아이디를 읽어 규칙을 확인한다. 교사가 만드는 계정과 아이디 변경은 서버가 같은 모양의 이메일을 만든다.
 * 아이디는 영문 소문자로 시작하는 4~20자의 영문 소문자, 숫자, 밑줄이다.
 */
@Component
class StudentLoginEmailPolicy(private val properties: StudentLoginProperties) {
    /** 아이디를 학생 도메인의 이메일 모양으로 바꾼다. */
    fun emailOf(loginId: String): String = "$loginId@${properties.loginEmailDomain}"

    /** 학생 도메인 이메일이고 소문자로 바꾼 로컬파트가 아이디 규칙에 맞으면 그 아이디를, 아니면 null을 돌려준다. */
    fun loginIdOf(email: String?): String? {
        if (email == null || !isStudentEmail(email)) return null
        val localPart = email.substringBeforeLast("@").lowercase()
        return localPart.takeIf { isValidLoginId(it) }
    }

    /** 도메인만 본다. 아이디 규칙에 안 맞는 옛 계정도 학생 계정으로 취급해 교사 신청을 막는다. */
    fun isStudentEmail(email: String): Boolean =
        email.substringAfterLast("@", "").equals(properties.loginEmailDomain, ignoreCase = true) &&
            email.contains("@")

    fun isValidLoginId(loginId: String): Boolean = LOGIN_ID_REGEX.matches(loginId)

    companion object {
        /** 요청 검증도 같은 값을 쓴다. */
        const val LOGIN_ID_PATTERN = "^[a-z][a-z0-9_]{3,19}$"
        private val LOGIN_ID_REGEX = Regex(LOGIN_ID_PATTERN)
    }
}
