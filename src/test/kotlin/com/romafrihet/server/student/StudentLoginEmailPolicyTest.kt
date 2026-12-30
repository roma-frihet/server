package com.romafrihet.server.student

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource

class StudentLoginEmailPolicyTest {
    private val policy = StudentLoginEmailPolicy(StudentLoginProperties(loginEmailDomain = "students.test"))

    @Test
    fun `아이디로 내부 이메일을 만든다`() {
        assertThat(policy.emailOf("kim_01")).isEqualTo("kim_01@students.test")
    }

    @Test
    fun `토큰 이메일에서 아이디를 소문자로 읽는다`() {
        assertThat(policy.loginIdOf("Kim_01@STUDENTS.TEST")).isEqualTo("kim_01")
    }

    @ParameterizedTest
    @ValueSource(strings = ["abcd", "abcdefghijklmnopqrst"])
    fun `경계 길이의 아이디는 통과한다`(loginId: String) {
        assertThat(policy.loginIdOf("$loginId@students.test")).isEqualTo(loginId)
    }

    @ParameterizedTest
    @ValueSource(
        strings = ["abc", "abcdefghijklmnopqrstu", "1abc", "ab-cd", "ab.cd", "a b c d", "s7-20101", ""],
    )
    fun `규칙에 안 맞는 아이디는 null`(loginId: String) {
        assertThat(policy.loginIdOf("$loginId@students.test")).isNull()
        assertThat(policy.isValidLoginId(loginId)).isFalse()
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = ["kim_01@gmail.com", "kim_01@evil.students.test", "a@b@students.test"])
    fun `학생 도메인이 아니거나 이메일이 없으면 null`(email: String?) {
        assertThat(policy.loginIdOf(email)).isNull()
    }

    @Test
    fun `학생 도메인 여부는 아이디 규칙과 무관하게 도메인만 본다`() {
        assertThat(policy.isStudentEmail("x@STUDENTS.TEST")).isTrue()
        assertThat(policy.isStudentEmail("x@gmail.com")).isFalse()
    }
}
