package com.romafrihet.server.classroom.rqrs

import com.romafrihet.server.classroom.dto.ClassroomDto
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

class ClassroomResponse private constructor() {
    @Schema(name = "ClassroomResponseResult")
    data class Result(
        val id: Long,
        val courseId: Long,
        val schoolYear: Int,
        val grade: Int,
        val subjectName: String,
        val classNo: Int,
        val joinCode: String?,
        val joinCodeExpiresAt: LocalDateTime?,
        val studentCount: Long,
    ) {
        companion object {
            fun of(dto: ClassroomDto) = Result(
                id = dto.id,
                courseId = dto.courseId,
                schoolYear = dto.schoolYear,
                grade = dto.grade,
                subjectName = dto.subjectName,
                classNo = dto.classNo,
                joinCode = dto.joinCode,
                joinCodeExpiresAt = dto.joinCodeExpiresAt,
                studentCount = dto.studentCount,
            )
        }
    }
}
