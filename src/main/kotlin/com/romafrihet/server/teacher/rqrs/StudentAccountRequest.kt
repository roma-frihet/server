package com.romafrihet.server.teacher.rqrs

import com.romafrihet.server.student.StudentName
import com.romafrihet.server.teacher.command.StudentAccountCommand
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.Valid
import jakarta.validation.constraints.AssertTrue
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.util.UUID

/** 초등학교까지 받는다. 학교마다의 상한(중·고 3)은 Service가 학교종류로 본다. */
private const val MAX_GRADE = 6L
private const val MAX_CLASS_NUMBER = 99L
private const val MAX_SEAT_NUMBER = 99L
private const val MAX_STUDENT_COUNT = 20

class StudentAccountRequest private constructor() {
    @Schema(name = "StudentAccountRequestCreate")
    data class Create(
        @field:Schema(description = "교사가 확인한 동의서의 버전. 서버의 현재 버전과 다르면 SA002")
        @field:NotBlank
        @field:Size(max = 20)
        val consentFormVersion: String?,
        @field:NotNull
        @field:Size(min = 1, max = MAX_STUDENT_COUNT)
        @field:Valid
        val students: List<Student>?,
    ) {
        fun toCommand(userId: UUID, classroomId: Long) = StudentAccountCommand.Create(
            userId = userId,
            classroomId = classroomId,
            consentFormVersion = requireNotNull(consentFormVersion),
            students = requireNotNull(students).map { it.toCommand() },
        )
    }

    @Schema(name = "StudentAccountRequestStudent")
    data class Student(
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
        @field:Schema(description = "이 학생의 동의서를 확인했으면 true. 한 명이라도 true가 아니면 아무도 만들지 않는다")
        @field:NotNull
        @field:AssertTrue
        val consentConfirmed: Boolean?,
    ) {
        fun toCommand() = StudentAccountCommand.Student(
            grade = requireNotNull(grade),
            classNumber = requireNotNull(classNumber),
            seatNumber = requireNotNull(seatNumber),
            name = StudentName.normalize(requireNotNull(name)),
        )
    }
}
