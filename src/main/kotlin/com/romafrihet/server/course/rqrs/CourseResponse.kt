package com.romafrihet.server.course.rqrs

import com.romafrihet.server.course.dto.CourseDto
import io.swagger.v3.oas.annotations.media.Schema

class CourseResponse private constructor() {
    @Schema(name = "CourseResponseResult")
    data class Result(
        val id: Long,
        val schoolId: Long,
        val schoolName: String,
        val schoolYear: Int,
        val grade: Int,
        val subjectId: Long,
        val subjectName: String,
    ) {
        companion object {
            fun of(dto: CourseDto) = Result(
                id = dto.id,
                schoolId = dto.schoolId,
                schoolName = dto.schoolName,
                schoolYear = dto.schoolYear,
                grade = dto.grade,
                subjectId = dto.subjectId,
                subjectName = dto.subjectName,
            )
        }
    }
}
