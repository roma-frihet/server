package com.romafrihet.server.course

import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.course.command.CourseCommand
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CourseFlowTest : TeacherFlowFixture() {
    @Test
    fun `다음 학년도에는 같은 학년과 과목의 수업을 만들 수 있다`() {
        val thisYear = courseService.create(command(2026))
        val nextYear = courseService.create(command(2027))

        assertThat(nextYear.id).isNotEqualTo(thisYear.id)
        assertThat(nextYear.schoolYear).isEqualTo(2027)
    }

    @Test
    fun `같은 학년도에 같은 수업을 만들면 CO001이다`() {
        courseService.create(command(2026))

        assertErrorCode(ErrorCode.COURSE_DUPLICATED) { courseService.create(command(2026)) }
    }

    @Test
    fun `학년도를 바꾸면 목록에 반영된다`() {
        val course = courseService.create(command(2026))

        courseService.update(CourseCommand.Update(teacherId, course.id, 2027))

        assertThat(courseService.findAll(teacherId).single().schoolYear).isEqualTo(2027)
    }

    @Test
    fun `바꾼 학년도에 같은 수업이 있으면 CO001이다`() {
        courseService.create(command(2026))
        val next = courseService.create(command(2027))

        assertErrorCode(ErrorCode.COURSE_DUPLICATED) {
            courseService.update(CourseCommand.Update(teacherId, next.id, 2026))
        }
    }

    private fun command(schoolYear: Int) = CourseCommand.Create(teacherId, schoolId, 2, subjectId("과학"), schoolYear)
}
