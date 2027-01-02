package com.romafrihet.server.school

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class SchoolKindTest {
    @ParameterizedTest
    @CsvSource(
        "ELEMENTARY, 1, false",
        "ELEMENTARY, 6, false",
        "MIDDLE, 1, false",
        "MIDDLE, 2, false",
        "MIDDLE, 3, true",
        "HIGH, 1, true",
        "SPECIAL, 1, true",
        "OTHER, 1, true",
    )
    fun `스스로 가입은 만 14세 이상이 확실한 학년만 된다`(kind: SchoolKind, grade: Int, allowed: Boolean) {
        assertThat(kind.isSelfSignupAllowed(grade)).isEqualTo(allowed)
    }
}
