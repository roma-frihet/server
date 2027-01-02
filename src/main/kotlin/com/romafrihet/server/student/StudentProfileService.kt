package com.romafrihet.server.student

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.common.exception.assertCheck
import com.romafrihet.server.school.SchoolRepository
import com.romafrihet.server.school.getOrThrow
import com.romafrihet.server.student.command.StudentProfileCommand
import com.romafrihet.server.student.dto.StudentProfileDto
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StudentProfileService(
    private val studentProfileRepository: StudentProfileRepository,
    private val schoolRepository: SchoolRepository,
    private val studentLoginEmailPolicy: StudentLoginEmailPolicy,
    private val studentCodeGenerator: StudentCodeGenerator,
    private val clock: Clock,
) {
    @Transactional
    fun create(command: StudentProfileCommand.Create): StudentProfileDto {
        // 아이디는 요청 값이 아니라 토큰의 이메일에서만 읽는다. 남의 아이디로 프로필을 만들지 못한다.
        val loginId = studentLoginEmailPolicy.loginIdOf(command.loginEmail)
        assertCheck(loginId != null) { ErrorCode.STUDENT_LOGIN_EMAIL_MISMATCH }
        assertCheck(!studentProfileRepository.existsByUserId(command.userId)) {
            ErrorCode.STUDENT_PROFILE_ALREADY_EXISTS
        }
        assertCheck(!studentProfileRepository.existsByLoginId(loginId)) { ErrorCode.STUDENT_LOGIN_ID_DUPLICATED }
        val school = schoolRepository.getOrThrow(command.schoolId)
        assertCheck(school.hasGrade(command.grade)) { ErrorCode.SCHOOL_GRADE_OUT_OF_RANGE }
        assertCheck(school.kind.isSelfSignupAllowed(command.grade)) { ErrorCode.STUDENT_SELF_SIGNUP_NOT_ALLOWED }
        val studentCode = studentCodeGenerator.allocate(1).single()
        val profile =
            StudentProfile.create(school, command, loginId, studentCode, ageConfirmedAt = LocalDateTime.now(clock))
        return toDto(studentProfileRepository.save(profile))
    }

    @Transactional
    fun update(command: StudentProfileCommand.Update): StudentProfileDto {
        val profile = studentProfileRepository.findByUserId(command.userId)
            ?: throw BusinessException(ErrorCode.STUDENT_PROFILE_REQUIRED)
        assertCheck(profile.school.hasGrade(command.grade)) { ErrorCode.SCHOOL_GRADE_OUT_OF_RANGE }
        // 중3으로 가입한 뒤 학년을 낮춰 우회하지 못하게 한다. 확인 시각이 없는 학생은 예전처럼 고친다.
        assertCheck(profile.ageConfirmedAt == null || profile.school.kind.isSelfSignupAllowed(command.grade)) {
            ErrorCode.STUDENT_SELF_SIGNUP_NOT_ALLOWED
        }
        profile.update(command)
        return toDto(profile)
    }

    fun find(userId: UUID): StudentProfileDto? = studentProfileRepository.findByUserId(userId)?.let(::toDto)

    private fun toDto(profile: StudentProfile) = StudentProfileDto(
        schoolId = requireNotNull(profile.school.id),
        schoolName = profile.school.name,
        grade = profile.grade,
        classNumber = profile.classNumber,
        seatNumber = profile.seatNumber,
        studentNumber = profile.studentNumber(),
        name = profile.name,
        loginId = profile.loginId,
        mustChangePassword = profile.mustChangePassword,
        studentCode = profile.studentCode,
        isTeacherConfirmed = profile.createdByUserId != null,
    )
}
