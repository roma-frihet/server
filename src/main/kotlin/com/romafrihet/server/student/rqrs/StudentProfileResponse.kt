package com.romafrihet.server.student.rqrs

import com.fasterxml.jackson.annotation.JsonProperty
import com.romafrihet.server.student.dto.StudentProfileDto
import io.swagger.v3.oas.annotations.media.Schema

class StudentProfileResponse private constructor() {
    @Schema(name = "StudentProfileResponseResult")
    data class Result(
        val schoolId: Long,
        val schoolName: String,
        val grade: Int,
        val classNumber: Int,
        val seatNumber: Int,
        val studentNumber: String,
        val name: String,
        val loginId: String,
        /** true면 교사가 만들었거나 초기화한 임시 비밀번호 상태다. 비밀번호 변경 화면으로 보낸다. */
        val mustChangePassword: Boolean,
        @Schema(description = "남에게 알려도 되는 공개용 고유 코드 6자. 학년이나 아이디를 바꿔도 그대로다.")
        val studentCode: String,
        @Schema(description = "선생님이 동의를 확인하고 만든 계정이면 true")
        @get:JsonProperty("isTeacherConfirmed")
        val isTeacherConfirmed: Boolean,
    ) {
        companion object {
            fun of(dto: StudentProfileDto) = Result(
                schoolId = dto.schoolId,
                schoolName = dto.schoolName,
                grade = dto.grade,
                classNumber = dto.classNumber,
                seatNumber = dto.seatNumber,
                studentNumber = dto.studentNumber,
                name = dto.name,
                loginId = dto.loginId,
                mustChangePassword = dto.mustChangePassword,
                studentCode = dto.studentCode,
                isTeacherConfirmed = dto.isTeacherConfirmed,
            )
        }
    }

    @Schema(name = "StudentProfileResponseMine")
    data class Mine(@Schema(nullable = true) val profile: Result?) {
        companion object {
            fun of(dto: StudentProfileDto?) = Mine(profile = dto?.let(Result::of))
        }
    }
}
