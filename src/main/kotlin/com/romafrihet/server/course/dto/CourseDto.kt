package com.romafrihet.server.course.dto

data class CourseDto(
    val id: Long,
    val schoolId: Long,
    val schoolName: String,
    val schoolYear: Int,
    val grade: Int,
    val subjectId: Long,
    val subjectName: String,
)
