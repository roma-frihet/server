package com.romafrihet.server.teacher.rqrs

import com.romafrihet.server.school.SchoolKind
import com.romafrihet.server.subject.SchoolLevel
import com.romafrihet.server.teacher.dto.MyPageClassroomDto
import com.romafrihet.server.teacher.dto.MyPageCourseDto
import com.romafrihet.server.teacher.dto.MyPageDto
import com.romafrihet.server.teacher.dto.MyPageProfileDto
import io.swagger.v3.oas.annotations.media.Schema

class TeacherResponse private constructor() {
    @Schema(name = "TeacherResponseClassroom")
    data class Classroom(val id: Long, val classNo: Int) {
        companion object {
            fun of(dto: MyPageClassroomDto) = Classroom(id = dto.id, classNo = dto.classNo)
        }
    }

    @Schema(name = "TeacherResponseCourse")
    data class Course(
        val id: Long,
        val schoolYear: Int,
        val grade: Int,
        val subjectId: Long,
        val subjectName: String,
        val lessonCount: Int,
        val classrooms: List<Classroom>,
    ) {
        companion object {
            fun of(dto: MyPageCourseDto) = Course(
                id = dto.id,
                schoolYear = dto.schoolYear,
                grade = dto.grade,
                subjectId = dto.subjectId,
                subjectName = dto.subjectName,
                lessonCount = dto.lessonCount,
                classrooms = dto.classrooms.map(Classroom::of),
            )
        }
    }

    @Schema(name = "TeacherResponseProfile")
    data class Profile(
        val name: String,
        val schoolId: Long,
        val schoolName: String,
        val schoolRegion: String,
        @field:Schema(description = "ELEMENTARY 초, MIDDLE 중, HIGH 고, SPECIAL 특수, OTHER 각종학교 등")
        val schoolKind: SchoolKind,
        @field:Schema(description = "과목 목록을 부를 학교급. 특수·각종학교는 null이라 교사가 고른다")
        val schoolLevel: SchoolLevel?,
    ) {
        companion object {
            fun of(dto: MyPageProfileDto) = Profile(
                name = dto.name,
                schoolId = dto.schoolId,
                schoolName = dto.schoolName,
                schoolRegion = dto.schoolRegion,
                schoolKind = dto.schoolKind,
                schoolLevel = dto.schoolKind.schoolLevel,
            )
        }
    }

    @Schema(name = "TeacherResponseMyPage")
    data class MyPage(@Schema(nullable = true) val profile: Profile?, val courses: List<Course>) {
        companion object {
            fun of(dto: MyPageDto) = MyPage(
                profile = dto.profile?.let(Profile::of),
                courses = dto.courses.map(Course::of),
            )
        }
    }

    /** 임시 비밀번호는 이 응답에만 담긴다. 다시 조회할 수 없으니 교사가 바로 알려 줘야 한다. */
    @Schema(name = "TeacherResponseTemporaryPassword")
    data class TemporaryPassword(val temporaryPassword: String)
}
