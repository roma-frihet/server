package com.romafrihet.server.course.rqrs

import com.romafrihet.server.course.SchoolYear
import com.romafrihet.server.course.command.CourseCommand
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotNull
import java.util.UUID

/** 초등학교까지 받는다. 학교마다의 상한(중·고 3)은 Service가 학교종류로 본다. */
private const val MAX_GRADE = 6L

class CourseRequest private constructor() {
    @Schema(name = "CourseRequestCreate")
    data class Create(
        @field:NotNull
        val schoolId: Long?,
        @field:NotNull
        @field:Min(1)
        @field:Max(MAX_GRADE)
        val grade: Int?,
        @field:NotNull
        val subjectId: Long?,
        @field:Min(SchoolYear.MIN.toLong())
        @field:Max(SchoolYear.MAX.toLong())
        val schoolYear: Int? = null,
    ) {
        fun toCommand(userId: UUID) = CourseCommand.Create(
            userId = userId,
            schoolId = requireNotNull(schoolId),
            grade = requireNotNull(grade),
            subjectId = requireNotNull(subjectId),
            schoolYear = schoolYear,
        )
    }

    @Schema(name = "CourseRequestUpdate")
    data class Update(
        @field:NotNull
        @field:Min(SchoolYear.MIN.toLong())
        @field:Max(SchoolYear.MAX.toLong())
        val schoolYear: Int?,
    ) {
        fun toCommand(userId: UUID, courseId: Long) = CourseCommand.Update(
            userId = userId,
            courseId = courseId,
            schoolYear = requireNotNull(schoolYear),
        )
    }
}
