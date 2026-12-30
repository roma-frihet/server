package com.romafrihet.server.student

import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.classroom.command.ClassroomCommand
import com.romafrihet.server.classroom.command.ClassroomMembershipCommand
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.student.command.StudentProfileCommand
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

class StudentProfileUpdateTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var studentProfileService: StudentProfileService

    @Autowired
    private lateinit var studentProfileRepository: StudentProfileRepository

    private fun saveProfile(userId: UUID = studentId, seatNumber: Int = 7) =
        studentProfileService.create(studentCommand(userId, schoolId, 2, 1, seatNumber, "홍길동"))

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
    fun `다른 학생의 프로필은 바뀌지 않는다`() {
        val otherId = UUID.randomUUID()
        saveProfile(otherId, seatNumber = 9)
        saveProfile()

        studentProfileService.update(StudentProfileCommand.Update(studentId, 3, 2, 5))

        assertThat(requireNotNull(studentProfileService.find(otherId)).studentNumber).isEqualTo("20109")
    }
}
