package com.romafrihet.server.student

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class StudentLoginIdGeneratorTest {
    private val generator = StudentLoginIdGenerator()
    private val policy = StudentLoginEmailPolicy(StudentLoginProperties("students.example.com"))

    @Test
    fun `만든 아이디는 항상 아이디 규칙에 맞는다`() {
        val loginIds = List(1_000) { generator.generate() }

        assertThat(loginIds).allMatch { policy.isValidLoginId(it) && it.matches(Regex("^[a-z]{3,8}[0-9]{4}$")) }
    }
}
