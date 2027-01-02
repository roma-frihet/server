package com.romafrihet.server.teacher.rqrs

import com.romafrihet.server.teacher.dto.CreatedStudentAccountDto
import com.romafrihet.server.teacher.dto.FailedStudentAccountDto
import com.romafrihet.server.teacher.dto.StudentAccountCreationDto
import io.swagger.v3.oas.annotations.media.Schema

class StudentAccountResponse private constructor() {
    @Schema(name = "StudentAccountResponseCreation")
    data class Creation(val created: List<Created>, val failed: List<Failed>) {
        companion object {
            fun of(dto: StudentAccountCreationDto) =
                Creation(created = dto.created.map(Created::of), failed = dto.failed.map(Failed::of))
        }
    }

    @Schema(name = "StudentAccountResponseCreated")
    data class Created(
        @field:Schema(description = "요청한 students에서 0부터 센 위치")
        val rowIndex: Int,
        val name: String,
        val grade: Int,
        val classNumber: Int,
        val seatNumber: Int,
        @field:Schema(description = "학생이 로그인할 때 쓰는 아이디")
        val loginId: String,
        @field:Schema(description = "임시 비밀번호. 이 응답에만 담기고 다시 조회할 수 없다")
        val password: String,
        @field:Schema(description = "남에게 알려도 되는 학생 고유 코드. 로그인에는 쓰지 않는다")
        val studentCode: String,
        val membershipId: Long,
    ) {
        /** Spring MVC는 DEBUG에서 응답 객체를 로그에 남긴다. 비밀번호와 학생 정보를 뺀다. */
        override fun toString(): String = "Created(rowIndex=$rowIndex, membershipId=$membershipId)"

        companion object {
            fun of(dto: CreatedStudentAccountDto) = Created(
                rowIndex = dto.rowIndex,
                name = dto.name,
                grade = dto.grade,
                classNumber = dto.classNumber,
                seatNumber = dto.seatNumber,
                loginId = dto.loginId,
                password = dto.password,
                studentCode = dto.studentCode,
                membershipId = dto.membershipId,
            )
        }
    }

    @Schema(name = "StudentAccountResponseFailed")
    data class Failed(
        @field:Schema(description = "요청한 students에서 0부터 센 위치")
        val rowIndex: Int,
        @field:Schema(description = "SC002 없는 학년, SA001 아이디를 만들지 못함, AU003 인증 서비스 장애나 30초 초과")
        val code: String,
        val message: String,
    ) {
        companion object {
            fun of(dto: FailedStudentAccountDto) =
                Failed(rowIndex = dto.rowIndex, code = dto.code, message = dto.message)
        }
    }
}
