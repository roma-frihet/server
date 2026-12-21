package com.romafrihet.server.course

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.course.command.CourseCommand
import com.romafrihet.server.school.School
import com.romafrihet.server.school.SchoolRepository
import com.romafrihet.server.subject.Subject
import com.romafrihet.server.subject.SubjectRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.test.util.ReflectionTestUtils
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

class CourseServiceTest {
    private val courseRepository = mockk<CourseRepository>()
    private val schoolRepository = mockk<SchoolRepository>()
    private val subjectRepository = mockk<SubjectRepository>()

    /** KST 2026-03-01 00:00을 UTC 시계로 둔다. 서버 zone이 UTC여도 2026 학년도여야 한다. */
    private val clock = Clock.fixed(Instant.parse("2026-02-28T15:00:00Z"), ZoneOffset.UTC)
    private val service = CourseService(courseRepository, schoolRepository, subjectRepository, clock)

    private val teacherId = UUID.randomUUID()

    private val school = mockk<School> {
        every { id } returns SCHOOL_ID
        every { name } returns "다원중학교"
        every { hasGrade(any()) } answers { firstArg<Int>() in 1..3 }
    }
    private val subject = mockk<Subject> {
        every { id } returns SUBJECT_ID
        every { name } returns "과학"
    }

    @Test
    fun `수업은 과목 id로 만들고 과목 이름을 함께 돌려준다`() {
        givenNoDuplicate()
        every { schoolRepository.findById(SCHOOL_ID) } returns Optional.of(school)
        every { subjectRepository.findById(SUBJECT_ID) } returns Optional.of(subject)
        every { courseRepository.save(any()) } answers {
            firstArg<Course>().apply { ReflectionTestUtils.setField(this, "id", COURSE_ID) }
        }

        val result = service.create(command())

        assertThat(result.subjectId).isEqualTo(SUBJECT_ID)
        assertThat(result.subjectName).isEqualTo("과학")
        assertThat(result.grade).isEqualTo(2)
        assertThat(result.id).isEqualTo(COURSE_ID)
    }

    @Test
    fun `학년도를 비우면 서울 기준 지금 학년도로 만든다`() {
        givenCreatable()

        val result = service.create(command())

        assertThat(result.schoolYear).isEqualTo(2026)
        verify { courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectId(teacherId, 2026, 2, SUBJECT_ID) }
    }

    @Test
    fun `학년도를 주면 그 값으로 만든다`() {
        every {
            courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectId(teacherId, 2027, 2, SUBJECT_ID)
        } returns false
        givenCreatable()

        val result = service.create(command().copy(schoolYear = 2027))

        assertThat(result.schoolYear).isEqualTo(2027)
    }

    @Test
    fun `같은 학년도에 같은 학년과 과목의 수업이 있으면 거절한다`() {
        every {
            courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectId(teacherId, 2026, 2, SUBJECT_ID)
        } returns true

        assertThatThrownBy { service.create(command()) }
            .isInstanceOf(BusinessException::class.java)
            .extracting("errorCode")
            .isEqualTo(ErrorCode.COURSE_DUPLICATED)
    }

    @Test
    fun `없는 과목으로는 수업을 만들 수 없다`() {
        givenNoDuplicate()
        every { schoolRepository.findById(SCHOOL_ID) } returns Optional.of(school)
        every { subjectRepository.findById(SUBJECT_ID) } returns Optional.empty()

        assertThatThrownBy { service.create(command()) }
            .isInstanceOf(BusinessException::class.java)
            .extracting("errorCode")
            .isEqualTo(ErrorCode.NOT_FOUND)
    }

    @Test
    fun `없는 학교로는 수업을 만들 수 없다`() {
        givenNoDuplicate()
        every { schoolRepository.findById(SCHOOL_ID) } returns Optional.empty()

        assertThatThrownBy { service.create(command()) }
            .isInstanceOf(BusinessException::class.java)
            .extracting("errorCode")
            .isEqualTo(ErrorCode.NOT_FOUND)
    }

    @Test
    fun `수업의 학년도를 바꾼다`() {
        val course = course(2026)
        every { courseRepository.findByIdAndUserId(COURSE_ID, teacherId) } returns course
        givenNoOtherDuplicate(2027)

        val result = service.update(CourseCommand.Update(teacherId, COURSE_ID, 2027))

        assertThat(result.schoolYear).isEqualTo(2027)
        assertThat(course.schoolYear).isEqualTo(2027)
        verify(exactly = 0) { courseRepository.save(any()) }
    }

    @Test
    fun `같은 학년도로 바꾸면 그대로 성공한다`() {
        every { courseRepository.findByIdAndUserId(COURSE_ID, teacherId) } returns course(2026)
        givenNoOtherDuplicate(2026)

        val result = service.update(CourseCommand.Update(teacherId, COURSE_ID, 2026))

        assertThat(result.schoolYear).isEqualTo(2026)
    }

    @Test
    fun `바꾼 학년도에 같은 학년과 과목의 수업이 있으면 거절한다`() {
        every { courseRepository.findByIdAndUserId(COURSE_ID, teacherId) } returns course(2026)
        every {
            courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectIdAndIdNot(
                teacherId,
                2027,
                2,
                SUBJECT_ID,
                COURSE_ID,
            )
        } returns true

        assertThatThrownBy { service.update(CourseCommand.Update(teacherId, COURSE_ID, 2027)) }
            .isInstanceOf(BusinessException::class.java)
            .extracting("errorCode")
            .isEqualTo(ErrorCode.COURSE_DUPLICATED)
    }

    @Test
    fun `다른 교사의 수업은 바꿀 수 없다`() {
        every { courseRepository.findByIdAndUserId(COURSE_ID, teacherId) } returns null

        assertThatThrownBy { service.update(CourseCommand.Update(teacherId, COURSE_ID, 2027)) }
            .isInstanceOf(BusinessException::class.java)
            .extracting("errorCode")
            .isEqualTo(ErrorCode.NOT_FOUND)
    }

    private fun course(schoolYear: Int): Course {
        val command = CourseCommand.Create(teacherId, SCHOOL_ID, 2, SUBJECT_ID)
        return Course.create(school, subject, command, schoolYear).apply {
            ReflectionTestUtils.setField(this, "id", COURSE_ID)
        }
    }

    private fun givenNoOtherDuplicate(schoolYear: Int) {
        every {
            courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectIdAndIdNot(
                teacherId,
                schoolYear,
                2,
                SUBJECT_ID,
                COURSE_ID,
            )
        } returns false
    }

    private fun givenNoDuplicate() {
        every {
            courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectId(teacherId, 2026, 2, SUBJECT_ID)
        } returns false
    }

    private fun givenCreatable() {
        givenNoDuplicate()
        every { schoolRepository.findById(SCHOOL_ID) } returns Optional.of(school)
        every { subjectRepository.findById(SUBJECT_ID) } returns Optional.of(subject)
        every { courseRepository.save(any()) } answers {
            firstArg<Course>().apply { ReflectionTestUtils.setField(this, "id", COURSE_ID) }
        }
    }

    private fun command() = CourseCommand.Create(teacherId, SCHOOL_ID, 2, SUBJECT_ID)

    private companion object {
        const val COURSE_ID = 7L
        const val SCHOOL_ID = 1L
        const val SUBJECT_ID = 12L
    }
}
