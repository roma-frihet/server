package com.romafrihet.server.course

import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.common.exception.assertCheck
import com.romafrihet.server.course.command.CourseCommand
import com.romafrihet.server.course.dto.CourseDto
import com.romafrihet.server.school.SchoolRepository
import com.romafrihet.server.school.getOrThrow
import com.romafrihet.server.subject.SubjectRepository
import com.romafrihet.server.subject.getOrThrow
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@Service
@Transactional(readOnly = true)
class CourseService(
    private val courseRepository: CourseRepository,
    private val schoolRepository: SchoolRepository,
    private val subjectRepository: SubjectRepository,
    private val clock: Clock,
) {
    @Transactional
    fun create(command: CourseCommand.Create): CourseDto {
        val schoolYear = command.schoolYear ?: SchoolYear.current(clock)
        assertCheck(
            !courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectId(
                command.userId,
                schoolYear,
                command.grade,
                command.subjectId,
            ),
        ) { ErrorCode.COURSE_DUPLICATED }
        val school = schoolRepository.getOrThrow(command.schoolId)
        assertCheck(school.hasGrade(command.grade)) { ErrorCode.SCHOOL_GRADE_OUT_OF_RANGE }
        val subject = subjectRepository.getOrThrow(command.subjectId)
        return toDto(courseRepository.save(Course.create(school, subject, command, schoolYear)))
    }

    @Transactional
    fun update(command: CourseCommand.Update): CourseDto {
        val course = courseRepository.getOwned(command.courseId, command.userId)
        assertCheck(
            !courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectIdAndIdNot(
                command.userId,
                command.schoolYear,
                course.grade,
                requireNotNull(course.subject.id),
                command.courseId,
            ),
        ) { ErrorCode.COURSE_DUPLICATED }
        course.update(command)
        return toDto(course)
    }

    fun findAll(userId: UUID): List<CourseDto> =
        courseRepository.findAllByUserIdOrderBySchoolYearDescGradeAscSubjectDisplayOrderAsc(userId).map(::toDto)

    private fun toDto(course: Course) = CourseDto(
        id = requireNotNull(course.id),
        schoolId = requireNotNull(course.school.id),
        schoolName = course.school.name,
        schoolYear = course.schoolYear,
        grade = course.grade,
        subjectId = requireNotNull(course.subject.id),
        subjectName = course.subject.name,
    )
}
