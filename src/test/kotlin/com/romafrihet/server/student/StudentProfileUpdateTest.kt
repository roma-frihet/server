package com.romafrihet.server.student

import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.classroom.command.ClassroomCommand
import com.romafrihet.server.classroom.command.ClassroomMembershipCommand
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.school.NeisSchool
import com.romafrihet.server.school.School
import com.romafrihet.server.school.SchoolKind
import com.romafrihet.server.student.command.StudentProfileCommand
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.random.Random

class StudentProfileUpdateTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var studentProfileService: StudentProfileService

    @Autowired
    private lateinit var studentProfileRepository: StudentProfileRepository

    @Autowired
    private lateinit var studentCodeGenerator: StudentCodeGenerator

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    /** 중학교는 3학년부터만 스스로 가입할 수 있어, 학년이 바뀌는 것을 보려면 고등학교에서 가입한다. */
    private val highSchoolId by lazy {
        val neis = NeisSchool(
            officeCode = "B10",
            officeName = "서울특별시교육청",
            schoolCode = Random.nextInt(1_000_000, 9_999_999).toString(),
            name = "새고등학교",
            kind = SchoolKind.HIGH,
            region = "서울특별시",
            address = null,
        )
        requireNotNull(schoolRepository.save(School.create(neis, LocalDateTime.now())).id)
    }

    private fun saveProfile(userId: UUID = studentId, seatNumber: Int = 7) =
        studentProfileService.create(studentCommand(userId, highSchoolId, 2, 1, seatNumber, "홍길동"))

    private fun joinCode(classNo: Int): String {
        val classroomId = classroomService.create(ClassroomCommand.Create(teacherId, courseId, classNo)).id
        return requireNotNull(
            classroomService.issueJoinCode(ClassroomCommand.IssueJoinCode(teacherId, classroomId)).joinCode,
        )
    }

    @Test
    fun `학년 반 번호를 고치면 응답과 이후 조회에 반영되고 이름 학교 아이디는 그대로다`() {
        val before = saveProfile()

        val updated = studentProfileService.update(StudentProfileCommand.Update(studentId, 3, 2, 5))

        assertThat(updated.grade).isEqualTo(3)
        assertThat(updated.classNumber).isEqualTo(2)
        assertThat(updated.seatNumber).isEqualTo(5)
        assertThat(updated.studentNumber).isEqualTo("30205")
        assertThat(updated.name).isEqualTo(before.name)
        assertThat(updated.schoolId).isEqualTo(before.schoolId)
        assertThat(updated.loginId).isEqualTo(before.loginId)
        assertThat(requireNotNull(studentProfileService.find(studentId)).studentNumber).isEqualTo("30205")
    }

    @Test
    fun `합류한 반의 학번 스냅샷은 그대로고 새로 합류하는 반에는 새 번호가 찍힌다`() {
        saveProfile()
        membershipService.join(ClassroomMembershipCommand.Join(studentId, joinCode(1)))
        val otherCourseId = createCourse("수학")

        studentProfileService.update(StudentProfileCommand.Update(studentId, 3, 2, 5))
        val classroomId = classroomService.create(ClassroomCommand.Create(teacherId, otherCourseId, 1)).id
        val code = requireNotNull(
            classroomService.issueJoinCode(ClassroomCommand.IssueJoinCode(teacherId, classroomId)).joinCode,
        )
        membershipService.join(ClassroomMembershipCommand.Join(studentId, code))

        val numbers = membershipService.findAllForStudent(studentId).map { it.studentNumber }
        assertThat(numbers).containsExactlyInAnyOrder("20107", "30205")
    }

    @Test
    fun `프로필이 없으면 SP003`() {
        assertErrorCode(ErrorCode.STUDENT_PROFILE_REQUIRED) {
            studentProfileService.update(StudentProfileCommand.Update(UUID.randomUUID(), 3, 2, 5))
        }
    }

    @Test
    fun `학교에 없는 학년이면 SC002이고 값은 그대로다`() {
        saveProfile()

        assertErrorCode(ErrorCode.SCHOOL_GRADE_OUT_OF_RANGE) {
            studentProfileService.update(StudentProfileCommand.Update(studentId, 4, 2, 5))
        }

        assertThat(requireNotNull(studentProfileRepository.findByUserId(studentId)).grade).isEqualTo(2)
    }

    @Test
    fun `스스로 가입한 학생은 중2로 낮출 수 없고 값은 그대로다`() {
        studentProfileService.create(studentCommand(studentId, schoolId, 3, 1, 7, "홍길동"))

        assertErrorCode(ErrorCode.STUDENT_SELF_SIGNUP_NOT_ALLOWED) {
            studentProfileService.update(StudentProfileCommand.Update(studentId, 2, 2, 5))
        }

        val kept = requireNotNull(studentProfileService.find(studentId))
        assertThat(kept.studentNumber).isEqualTo("30107")
    }

    @Test
    fun `이 기능 전에 가입한 학생은 중1에서 중2로 고칠 수 있다`() {
        studentProfileService.create(studentCommand(studentId, schoolId, 3, 1, 7, "홍길동"))
        jdbcTemplate.update(
            "update student_profiles set age_confirmed_at = null, grade = 1 where user_id = ?",
            studentId,
        )

        val updated = studentProfileService.update(StudentProfileCommand.Update(studentId, 2, 2, 5))

        assertThat(updated.studentNumber).isEqualTo("20205")
    }

    @Test
    fun `선생님이 만든 학생은 중1에서 중2로 고칠 수 있다`() {
        val command = StudentProfileCommand.CreateByTeacher(
            userId = studentId,
            grade = 1,
            classNumber = 1,
            seatNumber = 7,
            name = "홍길동",
            loginId = "stu" + UUID.randomUUID().toString().replace("-", "").take(12),
            studentCode = studentCodeGenerator.allocate(1).single(),
            createdByUserId = teacherId,
            consentConfirmedAt = LocalDateTime.now(),
            consentFormVersion = "1.0",
        )
        val school = schoolRepository.findById(schoolId).orElseThrow()
        studentProfileRepository.save(StudentProfile.createByTeacher(school, command))

        val updated = studentProfileService.update(StudentProfileCommand.Update(studentId, 2, 2, 5))

        assertThat(updated.studentNumber).isEqualTo("20205")
    }

    @Test
    fun `다른 학생의 프로필은 바뀌지 않는다`() {
        val otherId = UUID.randomUUID()
        saveProfile(otherId, seatNumber = 9)
        saveProfile()

        studentProfileService.update(StudentProfileCommand.Update(studentId, 3, 2, 5))

        assertThat(requireNotNull(studentProfileService.find(otherId)).studentNumber).isEqualTo("20109")
    }
}
