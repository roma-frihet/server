package com.romafrihet.server.student

/** 학생이 직접 쓰거나 교사가 대신 쓰는 이름 또는 별칭의 규칙이다. */
object StudentName {
    /**
     * 공백이 아닌 글자가 하나는 있어야 하고 제어 문자는 받지 않는다. U+0000은 PostgreSQL이 저장하지 못한다.
     * `@NotBlank`는 NBSP를 글자로 보지만 [normalize]의 trim은 공백으로 지워, 빈 이름이 저장될 수 있어 쓰지 않는다.
     */
    const val PATTERN = """\p{Z}*[^\p{Z}\p{Cc}]\P{Cc}*"""
    const val MESSAGE = "공백이 아닌 글자가 있어야 하고 제어 문자는 쓸 수 없습니다."

    fun normalize(name: String): String = name.trim()
}
