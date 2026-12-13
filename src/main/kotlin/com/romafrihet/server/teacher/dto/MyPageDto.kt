package com.romafrihet.server.teacher.dto

import com.romafrihet.server.school.SchoolKind

data class MyPageDto(val profile: MyPageProfileDto?, val courses: List<MyPageCourseDto>)

data class MyPageProfileDto(
    val name: String,
    val schoolId: Long,
    val schoolName: String,
    val schoolRegion: String,
    val schoolKind: SchoolKind,
)

data class MyPageCourseDto(
    val id: Long,
    val schoolYear: Int,
    val grade: Int,
    val subjectId: Long,
    val subjectName: String,
    val lessonCount: Int,
    val classrooms: List<MyPageClassroomDto>,
)

data class MyPageClassroomDto(val id: Long, val classNo: Int)
