package com.romafrihet.server.student.dto

data class StudentProfileDto(
    val schoolId: Long,
    val schoolName: String,
    val grade: Int,
    val classNumber: Int,
    val seatNumber: Int,
    val studentNumber: String,
    val name: String,
    val loginId: String,
    /** 교사가 계정을 만들거나 비밀번호를 초기화해 받은 임시 비밀번호 상태다. 프론트가 비밀번호 변경 화면으로 보낸다. */
    val mustChangePassword: Boolean,
    val studentCode: String,
    /** 교사가 동의를 확인하고 만든 계정이다. */
    val isTeacherConfirmed: Boolean,
)
