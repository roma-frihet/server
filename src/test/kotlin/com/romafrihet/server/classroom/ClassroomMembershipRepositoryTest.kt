package com.romafrihet.server.classroom

import com.romafrihet.server.TestcontainersConfiguration
import com.romafrihet.server.classroom.command.ClassroomCommand
import com.romafrihet.server.classroom.command.ClassroomMembershipCommand
import com.romafrihet.server.config.JpaConfig
import com.romafrihet.server.course.Course
import com.romafrihet.server.course.CourseRepository
import com.romafrihet.server.course.command.CourseCommand
import com.romafrihet.server.school.SchoolRepository
import com.romafrihet.server.subject.SchoolLevel
import com.romafrihet.server.subject.SubjectRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase
import org.springframework.context.annotation.Import
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration::class, JpaConfig::class)
@Testcontainers(disabledWithoutDocker = true)
class ClassroomMembershipRepositoryTest(
    @Autowired private val membershipRepository: ClassroomMembershipRepository,
    @Autowired private val classroomRepository: ClassroomRepository,
    @Autowired private val courseRepository: CourseRepository,
    @Autowired private val schoolRepository: SchoolRepository,
    @Autowired private val subjectRepository: SubjectRepository,
) {
    private val teacherId = UUID.randomUUID()
    private val studentId = UUID.randomUUID()

    @Test
    fun `학생 반 목록은 학년도 내림차순이고 같은 학년도 안에서는 연결 순이다`() {
        val a = saveClassroom(schoolYear = 2026, grade = 1)
        val b = saveClassroom(schoolYear = 2027, grade = 2)
        val c = saveClassroom(schoolYear = 2026, grade = 3)
        listOf(a, b, c).forEach(::join)

        val result = membershipRepository.findAllByUserIdOrderByClassroomCourseSchoolYearDescIdAsc(studentId)

        assertThat(result.map { it.classroom.id }).containsExactly(b.id, a.id, c.id)
    }

    private fun join(classroom: Classroom) {
        membershipRepository.saveAndFlush(
            ClassroomMembership.create(classroom, ClassroomMembershipCommand.Create(studentId, "홍길동", "20101")),
        )
    }

    private fun saveClassroom(schoolYear: Int, grade: Int): Classroom {
        val school = schoolRepository.findAll().first()
        val subject = subjectRepository
            .findAllBySchoolLevelOrderByDisplayOrderAsc(SchoolLevel.MIDDLE)
            .single { it.name == "과학" }
        val course = courseRepository.saveAndFlush(
            Course.create(
                school,
                subject,
                CourseCommand.Create(teacherId, requireNotNull(school.id), grade, requireNotNull(subject.id)),
                schoolYear,
            ),
        )
        return classroomRepository.saveAndFlush(
            Classroom.create(course, ClassroomCommand.Create(teacherId, requireNotNull(course.id), 1)),
        )
    }
}
