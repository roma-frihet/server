package com.romafrihet.server.teacher.dto

/** rowIndex는 요청 목록에서 0부터 센 위치다. 두 목록 모두 rowIndex 순서다. */
data class StudentAccountCreationDto(
    val created: List<CreatedStudentAccountDto>,
    val failed: List<FailedStudentAccountDto>,
)

data class CreatedStudentAccountDto(
    val rowIndex: Int,
    val name: String,
    val grade: Int,
    val classNumber: Int,
    val seatNumber: Int,
    val loginId: String,
    val password: String,
    val studentCode: String,
    val membershipId: Long,
) {
    /** 로그에 비밀번호와 학생 정보가 남지 않게 한다. */
    override fun toString(): String = "CreatedStudentAccountDto(rowIndex=$rowIndex, membershipId=$membershipId)"
}

data class FailedStudentAccountDto(val rowIndex: Int, val code: String, val message: String)
