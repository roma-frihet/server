package com.romafrihet.server.report

import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.course.SchoolYear
import com.romafrihet.server.lesson.command.LessonOpeningCommand
import com.romafrihet.server.report.command.ReportCommand
import com.romafrihet.server.report.rqrs.ReportResponse
import com.romafrihet.server.student.StudentCodeGenerator
import com.romafrihet.server.student.StudentProfile
import com.romafrihet.server.student.StudentProfileRepository
import com.romafrihet.server.student.StudentProfileService
import com.romafrihet.server.student.command.StudentProfileCommand
import com.romafrihet.server.teacher.TeacherService
import com.romafrihet.server.teacher.command.TeacherCommand
import com.romafrihet.server.teacher.rqrs.TeacherResponse
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.LocalDateTime
import java.util.UUID

class ReportTeacherFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var clock: Clock

    @Autowired
    private lateinit var reportService: ReportService

    @Autowired
    private lateinit var teacherService: TeacherService

    @Autowired
    private lateinit var studentProfileService: StudentProfileService

    @Autowired
    private lateinit var studentProfileRepository: StudentProfileRepository

    @Autowired
    private lateinit var studentCodeGenerator: StudentCodeGenerator

    @Autowired
    private lateinit var jsonMapper: JsonMapper

    private fun createdByTeacher(creatorId: UUID, userId: UUID): StudentProfile {
        val command = StudentProfileCommand.CreateByTeacher(
            userId = userId,
            grade = 2,
            classNumber = 1,
            seatNumber = 1,
            name = "홍길동",
            loginId = "stu" + UUID.randomUUID().toString().replace("-", "").take(12),
            studentCode = studentCodeGenerator.allocate(1).single(),
            createdByUserId = creatorId,
            consentConfirmedAt = LocalDateTime.now(),
            consentFormVersion = "1.0",
        )
        val school = schoolRepository.findById(schoolId).orElseThrow()
        return studentProfileRepository.save(StudentProfile.createByTeacher(school, command))
    }

    private fun change(classroomId: Long, lessonNumber: Int) =
        LessonOpeningCommand.Change(teacherId, classroomId, lessonNumber)

    @Test
    fun `대시보드와 학생 관리는 점수 하락과 미응답을 알려 준다`() {
        val classroomId = joinedClassroom()
        val first = createQuestion(lessonNumber = 1)
        val second = createQuestion(lessonNumber = 2)
        createQuestion(lessonNumber = 3)
        openingService.open(change(classroomId, 1))
        submit(classroomId, studentId, first, correct = true)
        openingService.finish(change(classroomId, 1))
        openingService.open(change(classroomId, 2))
        submit(classroomId, studentId, second, correct = false)

        val dropped = reportService.findDashboard(ReportCommand.Dashboard(teacherId, courseId))
        assertThat(dropped.droppedStudents.single().latestCorrectCount).isEqualTo(0)
        assertThat(dropped.liveLessons.single().responseCount).isEqualTo(1)
        assertThat(dropped.setup.hasOpenedLesson).isTrue()

        openingService.finish(change(classroomId, 2))
        openingService.open(change(classroomId, 3))
        val students = reportService.findStudents(ReportCommand.Students(teacherId, classroomId, ""))
        assertThat(students.students.single().status).isEqualTo(StudentProgressStatus.NOT_RESPONDED)
        assertThat(students.students.single().totalCorrectCount).isEqualTo(1)
        assertThat(students.students.single().recentScores.map { it.correctCount }).containsExactly(1, 0, null)
        assertThat(reportService.findStudents(ReportCommand.Students(teacherId, classroomId, "없는이름")).students)
            .isEmpty()
    }

    /** 아이디는 로그인 정보의 절반이라 직접 만든 교사에게만 다시 보여 준다. */
    @Test
    fun `아이디는 직접 만든 학생만 보이고 고유 코드는 모두 보인다`() {
        val classroomId = createClassroom()
        val mineId = UUID.randomUUID()
        val othersId = UUID.randomUUID()
        val selfId = UUID.randomUUID()
        val noProfileId = UUID.randomUUID()
        val mine = createdByTeacher(teacherId, mineId)
        val others = createdByTeacher(UUID.randomUUID(), othersId)
        val self = studentProfileService.create(studentCommand(selfId, schoolId, 3, 1, 3, "스스로"))
        listOf(mineId, othersId, selfId, noProfileId).forEachIndexed { index, userId ->
            request(classroomId, userId, "학생$index", "2010${index + 1}")
        }

        val response = ReportResponse.Classroom.of(
            reportService.findStudents(ReportCommand.Students(teacherId, classroomId, "")),
        )

        assertThat(response.students.map { it.isTeacherConfirmed }).containsExactly(true, true, false, false)
        assertThat(response.students.map { it.loginId }).containsExactly(mine.loginId, null, null, null)
        assertThat(response.students.map { it.studentCode })
            .containsExactly(mine.studentCode, others.studentCode, self.studentCode, null)
        assertThat(jsonMapper.writeValueAsString(response.students.first()))
            .contains("\"isTeacherConfirmed\":true")
            .doesNotContain("\"teacherConfirmed\"")
        assertThat(requireNotNull(studentProfileService.find(mineId)).isTeacherConfirmed).isTrue()
        assertThat(requireNotNull(studentProfileService.find(selfId)).isTeacherConfirmed).isFalse()
    }

    @Test
    fun `점수는 반과 차시로 거르고 페이지로 나누며 미제출 학생도 보여 준다`() {
        val classroomId = joinedClassroom()
        val second = UUID.randomUUID()
        request(classroomId, second, "김영희", "20102")
        val first = createQuestion(lessonNumber = 1)
        createQuestion(lessonNumber = 2)
        openingService.open(change(classroomId, 1))
        submit(classroomId, studentId, first, correct = true)
        openingService.finish(change(classroomId, 1))
        openingService.open(change(classroomId, 2))
        val query = ReportCommand.Scores(teacherId, courseId, classroomId, 1, 0, 1)

        val firstPage = reportService.findScores(query)
        val secondPage = reportService.findScores(query.copy(page = 1))
        val lessonRows = firstPage.content + secondPage.content

        assertThat(firstPage.totalElements).isEqualTo(2)
        assertThat(lessonRows.map { it.studentName }).containsExactlyInAnyOrder("홍길동", "김영희")
        assertThat(lessonRows.first { it.studentName == "홍길동" }.correctCount).isEqualTo(1)
        assertThat(lessonRows.first { it.studentName == "김영희" }.correctCount).isNull()
        assertThat(reportService.findScores(query.copy(lessonNumber = null, size = 20)).totalElements).isEqualTo(4)
        assertThat(reportService.findScores(query.copy(classroomId = -1L)).totalElements).isZero()
        assertErrorCode(ErrorCode.NOT_FOUND) { reportService.findScores(query.copy(userId = UUID.randomUUID())) }
    }

    @Test
    fun `마이페이지는 수업과 반을 보여 주고 빈 수업을 지운다`() {
        joinedClassroom()
        teacherService.saveProfile(TeacherCommand.SaveProfile(teacherId, schoolId, "김선생"))
        val emptyCourse = createCourse("미술")

        val myPage = teacherService.findMyPage(teacherId)
        assertThat(myPage.profile?.name).isEqualTo("김선생")
        assertThat(myPage.courses.first { it.id == courseId }.lessonCount).isEqualTo(LESSON_COUNT)
        assertThat(myPage.courses).allSatisfy { assertThat(it.schoolYear).isEqualTo(SchoolYear.current(clock)) }

        teacherService.deleteCourse(TeacherCommand.DeleteCourse(teacherId, emptyCourse))
        assertThat(teacherService.findMyPage(teacherId).courses.map { it.id }).doesNotContain(emptyCourse)
    }

    @Test
    fun `프로필을 저장하기 전 마이페이지는 프로필 없이 수업을 보여 준다`() {
        val course = createCourse("미술")

        val myPage = TeacherResponse.MyPage.of(teacherService.findMyPage(teacherId))

        assertThat(myPage.profile).isNull()
        assertThat(myPage.courses.map { it.id }).containsExactly(course)
    }
}
