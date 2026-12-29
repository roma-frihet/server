package com.romafrihet.server.student

import com.romafrihet.server.student.command.StudentProfileCommand
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource
import java.util.UUID

class StudentLoginEmailPolicyTest {
    private val policy = StudentLoginEmailPolicy(StudentLoginProperties(loginEmailDomain = "students.test"))

    @Test
    fun `학교와 학번을 담아 이메일 모양으로 만든다`() {
        assertThat(policy.of(command(schoolId = 7, grade = 2, classNumber = 1, seatNumber = 1)))
            .isEqualTo("s7-20101@students.test")
    }

    /** 학교가 빠지면 다른 학교의 같은 학번과 겹친다. */
    @Test
    fun `학교가 다르면 학번이 같아도 다른 계정이 된다`() {
        val first = policy.of(command(schoolId = 7, grade = 2, classNumber = 1, seatNumber = 1))
        val second = policy.of(command(schoolId = 8, grade = 2, classNumber = 1, seatNumber = 1))

        assertThat(first).isNotEqualTo(second)
    }

    @Test
    fun `반과 번호는 두 자리로 채운다`() {
        assertThat(policy.of(command(schoolId = 1, grade = 1, classNumber = 12, seatNumber = 3)))
            .isEqualTo("s1-11203@students.test")
    }

    @Test
    fun `GoTrue가 소문자로 저장하므로 대소문자는 무시한다`() {
        val command = command(schoolId = 7, grade = 2, classNumber = 1, seatNumber = 1)

        assertThat(policy.matches("S7-20101@STUDENTS.TEST", command)).isTrue()
    }

    @Test
    fun `학번이 다른 계정과 이메일이 없는 경우를 거른다`() {
        val command = command(schoolId = 7, grade = 2, classNumber = 1, seatNumber = 1)

        assertThat(policy.matches("s7-20102@students.test", command)).isFalse()
        assertThat(policy.matches("teacher@test.com", command)).isFalse()
        assertThat(policy.matches(null, command)).isFalse()
    }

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

    private fun command(schoolId: Long, grade: Int, classNumber: Int, seatNumber: Int) = StudentProfileCommand.Create(
        userId = UUID.randomUUID(),
        schoolId = schoolId,
        grade = grade,
        classNumber = classNumber,
        seatNumber = seatNumber,
        name = "홍길동",
        loginEmail = null,
    )
}
