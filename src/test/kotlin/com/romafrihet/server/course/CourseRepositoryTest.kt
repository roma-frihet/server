package com.romafrihet.server.course

import com.romafrihet.server.TestcontainersConfiguration
import com.romafrihet.server.config.JpaConfig
import com.romafrihet.server.course.command.CourseCommand
import com.romafrihet.server.school.SchoolRepository
import com.romafrihet.server.subject.SchoolLevel
import com.romafrihet.server.subject.SubjectRepository
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

/** 학년도별 유일성과 범위는 DB 제약에 걸려 있으므로 실제 스키마에서 확인한다. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration::class, JpaConfig::class)
@Testcontainers(disabledWithoutDocker = true)
class CourseRepositoryTest(
    @Autowired private val courseRepository: CourseRepository,
    @Autowired private val schoolRepository: SchoolRepository,
    @Autowired private val subjectRepository: SubjectRepository,
) {
    private val teacherId = UUID.randomUUID()

    @Test
    fun `학년도가 다르면 같은 학년과 과목의 수업을 저장할 수 있다`() {
        val thisYear = saveCourse(schoolYear = 2026)
        val nextYear = saveCourse(schoolYear = 2027)

        assertThat(thisYear.id).isNotEqualTo(nextYear.id)
        assertThat(nextYear.schoolYear).isEqualTo(2027)
    }

    @Test
    fun `중복 검사는 학년도까지 본다`() {
        val course = saveCourse(schoolYear = 2026)
        val subjectId = requireNotNull(course.subject.id)

        assertThat(courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectId(teacherId, 2026, 2, subjectId))
            .isTrue()
        assertThat(courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectId(teacherId, 2027, 2, subjectId))
            .isFalse()
    }

    @Test
    fun `중복 검사에서 자기 자신은 빼고 본다`() {
        val later = saveCourse(schoolYear = 2027)
        val earlier = saveCourse(schoolYear = 2026)
        val subjectId = requireNotNull(earlier.subject.id)

        assertThat(
            courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectIdAndIdNot(
                teacherId,
                2026,
                2,
                subjectId,
                requireNotNull(earlier.id),
            ),
        ).isFalse()
        assertThat(
            courseRepository.existsByUserIdAndSchoolYearAndGradeAndSubjectIdAndIdNot(
                teacherId,
                2026,
                2,
                subjectId,
                requireNotNull(later.id),
            ),
        ).isTrue()
    }

    @Test
    fun `같은 학년도에 같은 학년과 과목은 저장할 수 없다`() {
        saveCourse(schoolYear = 2026)

        assertThatThrownBy { saveCourse(schoolYear = 2026) }
            .isInstanceOf(DataIntegrityViolationException::class.java)
    }

    @Test
    fun `범위를 벗어난 학년도는 저장할 수 없다`() {
        assertThatThrownBy { saveCourse(schoolYear = 1999) }
            .isInstanceOf(DataIntegrityViolationException::class.java)
    }

    @Test
    fun `내 수업 목록은 학년도 내림차순, 학년, 과목 순이다`() {
        saveCourse(schoolYear = 2026, grade = 2)
        saveCourse(schoolYear = 2027, grade = 3)
        saveCourse(schoolYear = 2027, grade = 1)
        saveCourse(schoolYear = 2026, grade = 1)

        val result = courseRepository.findAllByUserIdOrderBySchoolYearDescGradeAscSubjectDisplayOrderAsc(teacherId)

        assertThat(result.map { it.schoolYear to it.grade })
            .containsExactly(2027 to 1, 2027 to 3, 2026 to 1, 2026 to 2)
    }

    private fun saveCourse(schoolYear: Int, grade: Int = 2): Course {
        val school = schoolRepository.findAll().first()
        val subject = subjectRepository
            .findAllBySchoolLevelOrderByDisplayOrderAsc(SchoolLevel.MIDDLE)
            .single { it.name == "과학" }
        val command = CourseCommand.Create(teacherId, requireNotNull(school.id), grade, requireNotNull(subject.id))
        return courseRepository.saveAndFlush(Course.create(school, subject, command, schoolYear))
    }
}
