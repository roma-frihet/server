package com.romafrihet.server.student.command

import java.util.UUID

class StudentProfileCommand private constructor() {
    data class Create(
        val userId: UUID,
        val schoolId: Long,
        val grade: Int,
        val classNumber: Int,
        val seatNumber: Int,
        val name: String,
        /** 아이디를 읽는 토큰의 이메일이다. */
        val loginEmail: String?,
    )

    data class Update(val userId: UUID, val grade: Int, val classNumber: Int, val seatNumber: Int)
}
