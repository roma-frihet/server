package com.romafrihet.server.course.command

import java.util.UUID

class CourseCommand private constructor() {
    /** schoolYear가 null이면 Service가 서울 기준 오늘의 학년도로 정한다. */
    data class Create(
        val userId: UUID,
        val schoolId: Long,
        val grade: Int,
        val subjectId: Long,
        val schoolYear: Int? = null,
    )

    data class Update(val userId: UUID, val courseId: Long, val schoolYear: Int)
}
