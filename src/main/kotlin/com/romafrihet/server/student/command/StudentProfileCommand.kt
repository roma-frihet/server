package com.romafrihet.server.student.command

import java.time.LocalDateTime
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

    /** 교사가 동의를 확인하고 만드는 계정이다. 확인한 교사는 만든 교사와 같다. */
    data class CreateByTeacher(
        val userId: UUID,
        val grade: Int,
        val classNumber: Int,
        val seatNumber: Int,
        val name: String,
        val loginId: String,
        val studentCode: String,
        val createdByUserId: UUID,
        val consentConfirmedAt: LocalDateTime,
        val consentFormVersion: String,
    )

    data class Update(val userId: UUID, val grade: Int, val classNumber: Int, val seatNumber: Int)
}
