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
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StudentProfileService(
    private val studentProfileRepository: StudentProfileRepository,
    private val schoolRepository: SchoolRepository,
    private val studentLoginEmailPolicy: StudentLoginEmailPolicy,
    private val studentCodeGenerator: StudentCodeGenerator,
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
        val studentCode = studentCodeGenerator.allocate(1).single()
        return toDto(studentProfileRepository.save(StudentProfile.create(school, command, loginId, studentCode)))
    }

    @Transactional
    fun update(command: StudentProfileCommand.Update): StudentProfileDto {
        val profile = studentProfileRepository.findByUserId(command.userId)
            ?: throw BusinessException(ErrorCode.STUDENT_PROFILE_REQUIRED)
        assertCheck(profile.school.hasGrade(command.grade)) { ErrorCode.SCHOOL_GRADE_OUT_OF_RANGE }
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
    )
}
