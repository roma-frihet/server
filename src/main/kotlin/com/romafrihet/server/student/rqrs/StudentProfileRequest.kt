package com.romafrihet.server.student.rqrs

import com.romafrihet.server.student.StudentName
import com.romafrihet.server.student.command.StudentProfileCommand
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.AssertTrue
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.util.UUID

/** 초등학교까지 받는다. 학교마다의 상한(중·고 3)은 Service가 학교종류로 본다. */
private const val MAX_GRADE = 6L
private const val MAX_CLASS_NUMBER = 99L
private const val MAX_SEAT_NUMBER = 99L

class StudentProfileRequest private constructor() {
    @Schema(name = "StudentProfileRequestCreate")
    data class Create(
        @field:NotNull
        val schoolId: Long?,
        @field:NotNull
        @field:Min(1)
        @field:Max(MAX_GRADE)
        val grade: Int?,
        @field:NotNull
        @field:Min(1)
        @field:Max(MAX_CLASS_NUMBER)
        val classNumber: Int?,
        @field:NotNull
        @field:Min(1)
        @field:Max(MAX_SEAT_NUMBER)
        val seatNumber: Int?,
        @field:Schema(description = "이름 또는 별칭. 실명이 아니어도 됩니다.")
        @field:NotNull
        @field:Pattern(regexp = StudentName.PATTERN, message = StudentName.MESSAGE)
        @field:Size(max = 50)
        val name: String?,
        @field:Schema(description = "만 14세 이상이라는 확인. true여야 합니다.")
        @field:NotNull
        @field:AssertTrue
        val ageConfirmed: Boolean?,
    ) {
        fun toCommand(userId: UUID, loginEmail: String?) = StudentProfileCommand.Create(
            userId = userId,
            loginEmail = loginEmail,
            schoolId = requireNotNull(schoolId),
            grade = requireNotNull(grade),
            classNumber = requireNotNull(classNumber),
            seatNumber = requireNotNull(seatNumber),
            name = StudentName.normalize(requireNotNull(name)),
        )
    }

    /** 새 학년도에 바뀌는 값만 받는다. 학교, 이름, 아이디는 고칠 수 없다. */
    @Schema(name = "StudentProfileRequestUpdate")
    data class Update(
        @field:NotNull
        @field:Min(1)
        @field:Max(MAX_GRADE)
        val grade: Int?,
        @field:NotNull
        @field:Min(1)
        @field:Max(MAX_CLASS_NUMBER)
        val classNumber: Int?,
        @field:NotNull
        @field:Min(1)
        @field:Max(MAX_SEAT_NUMBER)
        val seatNumber: Int?,
    ) {
        fun toCommand(userId: UUID) = StudentProfileCommand.Update(
            userId = userId,
            grade = requireNotNull(grade),
            classNumber = requireNotNull(classNumber),
            seatNumber = requireNotNull(seatNumber),
        )
    }
}
