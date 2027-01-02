package com.romafrihet.server.student.projection

import java.util.UUID

/** 반 학생 목록에 붙이는 계정 정보다. createdByUserId는 스스로 가입했으면 null이다. */
data class StudentAccountProjection(
    val userId: UUID,
    val loginId: String,
    val studentCode: String,
    val createdByUserId: UUID?,
)
