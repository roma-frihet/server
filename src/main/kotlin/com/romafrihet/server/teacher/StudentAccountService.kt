package com.romafrihet.server.teacher

import com.romafrihet.server.classroom.ClassroomMembership
import com.romafrihet.server.classroom.ClassroomMembershipRepository
import com.romafrihet.server.classroom.ClassroomRepository
import com.romafrihet.server.classroom.command.ClassroomMembershipCommand
import com.romafrihet.server.classroom.getOwned
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.common.exception.assertCheck
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.student.StudentCodeGenerator
import com.romafrihet.server.student.StudentLoginEmailPolicy
import com.romafrihet.server.student.StudentLoginIdAllocator
import com.romafrihet.server.student.StudentProfile
import com.romafrihet.server.student.StudentProfileRepository
import com.romafrihet.server.student.TemporaryPasswordGenerator
import com.romafrihet.server.student.command.StudentProfileCommand
import com.romafrihet.server.teacher.command.StudentAccountCommand
import com.romafrihet.server.teacher.dto.CreatedStudentAccountDto
import com.romafrihet.server.teacher.dto.FailedStudentAccountDto
import com.romafrihet.server.teacher.dto.StudentAccountCreationDto
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * 교사가 동의를 확인한 학생의 계정을 만들어 자기 반에 넣는다.
 *
 * 클래스에 @Transactional을 두지 않는다. 두면 학생 수만큼의 Supabase 호출이 그 트랜잭션 안으로 들어간다.
 * 요청이 예외로 끝나면 만든 Supabase 사용자를 모두 지운다. 오류 응답이면 만들어진 학생이 없다.
 * 커밋된 뒤 DB 연결이 끊긴 드문 경우만 예외다. 이때는 저장된 학생의 계정을 지우지 않고 남긴다.
 */
@Service
class StudentAccountService(
    private val classroomRepository: ClassroomRepository,
    private val classroomMembershipRepository: ClassroomMembershipRepository,
    private val studentProfileRepository: StudentProfileRepository,
    private val studentLoginIdAllocator: StudentLoginIdAllocator,
    private val studentLoginEmailPolicy: StudentLoginEmailPolicy,
    private val studentCodeGenerator: StudentCodeGenerator,
    private val temporaryPasswordGenerator: TemporaryPasswordGenerator,
    private val supabaseAuthClient: SupabaseAuthClient,
    private val clock: Clock,
    transactionManager: PlatformTransactionManager,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val transactionTemplate = TransactionTemplate(transactionManager)

    fun create(command: StudentAccountCommand.Create): StudentAccountCreationDto {
        val consentConfirmedAt = LocalDateTime.now(clock)
        val (rows, outOfRange) = inTransaction { prepare(command) }
        val provisioning = Provisioning(deadline = clock.instant() + PROVISION_TIMEOUT)
        var completed = false
        try {
            provision(rows, provisioning)
            provisioning.isSaveStarted = true
            val created = inTransaction { save(command, consentConfirmedAt, provisioning.accounts) }
            completed = true
            return StudentAccountCreationDto(
                created = created,
                failed = (outOfRange + provisioning.failed).sortedBy { it.rowIndex },
            )
        } finally {
            if (!completed) deleteUnsaved(provisioning)
        }
    }

    /** 만들 행과, 학교에 없는 학년이라 만들지 않을 행으로 나눈다. */
    private fun prepare(command: StudentAccountCommand.Create): Pair<List<Row>, List<FailedStudentAccountDto>> {
        val school = classroomRepository.getOwned(command.classroomId, command.userId).course.school
        assertCheck(command.consentFormVersion == StudentConsentForm.CURRENT_VERSION) {
            ErrorCode.STUDENT_ACCOUNT_CONSENT_FORM_OUTDATED
        }
        val (valid, outOfRange) = command.students.withIndex().partition { school.hasGrade(it.value.grade) }
        val loginIds = studentLoginIdAllocator.allocate(valid.size)
        val rows = valid.mapIndexed { position, (rowIndex, student) ->
            Row(rowIndex, student, loginIds.getOrNull(position))
        }
        return rows to outOfRange.map { failure(it.index, ErrorCode.SCHOOL_GRADE_OUT_OF_RANGE) }
    }

    private fun provision(rows: List<Row>, provisioning: Provisioning) {
        for ((position, row) in rows.withIndex()) {
            val errorCode = createUser(row, provisioning) ?: continue
            if (errorCode == ErrorCode.AUTH_PROVIDER_UNAVAILABLE) {
                // 멈춘 서비스를 행마다 기다리면 요청이 끝나지 않는다. 남은 행은 부르지 않는다.
                provisioning.failed += rows.drop(position).map { failure(it.rowIndex, errorCode) }
                return
            }
            provisioning.failed += failure(row.rowIndex, errorCode)
        }
    }

    /** 만들었으면 null, 이 행을 만들지 못했으면 그 이유를 돌려준다. 아이디가 겹치면 새 아이디로 다시 부른다. */
    private fun createUser(row: Row, provisioning: Provisioning): ErrorCode? {
        repeat(MAX_CREATE_ATTEMPTS) { attempt ->
            val loginId = row.loginId.takeIf { attempt == 0 } ?: studentLoginIdAllocator.allocate(1).firstOrNull()
            val errorCode = when {
                // 느린 응답이 학생 수만큼 쌓이면 화면이 먼저 끊겨 비밀번호를 못 받는다. 만든 학생까지만 돌려준다.
                clock.instant() >= provisioning.deadline -> ErrorCode.AUTH_PROVIDER_UNAVAILABLE

                loginId == null -> ErrorCode.STUDENT_ACCOUNT_LOGIN_ID_UNAVAILABLE

                else -> tryCreateUser(row, loginId, provisioning)
            }
            if (errorCode != ErrorCode.STUDENT_LOGIN_ID_DUPLICATED) return errorCode
        }
        return ErrorCode.STUDENT_ACCOUNT_LOGIN_ID_UNAVAILABLE
    }

    private fun tryCreateUser(row: Row, loginId: String, provisioning: Provisioning): ErrorCode? {
        val userId = UUID.randomUUID()
        val password = temporaryPasswordGenerator.generate()
        // 호출 도중 예상 밖 예외가 나도 지울 수 있게 부르기 전에 적어 둔다.
        provisioning.userIds += userId
        return try {
            val createdId = supabaseAuthClient.createUser(userId, studentLoginEmailPolicy.emailOf(loginId), password)
            provisioning.userIds += createdId
            provisioning.accounts += Account(row, createdId, loginId, password)
            null
        } catch (e: BusinessException) {
            if (e.errorCode !in ROW_FAILURES) throw e
            provisioning.userIds -= userId
            // 응답을 못 받았을 뿐 계정은 생겼을 수 있다.
            if (e.errorCode == ErrorCode.AUTH_PROVIDER_UNAVAILABLE) deleteQuietly(userId)
            e.errorCode
        }
    }

    private fun save(
        command: StudentAccountCommand.Create,
        consentConfirmedAt: LocalDateTime,
        accounts: List<Account>,
    ): List<CreatedStudentAccountDto> {
        // Supabase를 부르는 동안 반이 지워졌을 수 있어 다시 읽는다.
        val classroom = classroomRepository.getOwned(command.classroomId, command.userId)
        val school = classroom.course.school
        val studentCodes = studentCodeGenerator.allocate(accounts.size)
        val profiles = studentProfileRepository.saveAll(
            accounts.zip(studentCodes) { account, studentCode ->
                StudentProfile.createByTeacher(
                    school,
                    StudentProfileCommand.CreateByTeacher(
                        userId = account.userId,
                        grade = account.row.student.grade,
                        classNumber = account.row.student.classNumber,
                        seatNumber = account.row.student.seatNumber,
                        name = account.row.student.name,
                        loginId = account.loginId,
                        studentCode = studentCode,
                        createdByUserId = command.userId,
                        consentConfirmedAt = consentConfirmedAt,
                        consentFormVersion = command.consentFormVersion,
                    ),
                )
            },
        )
        val memberships = classroomMembershipRepository.saveAll(
            profiles.map {
                ClassroomMembership.create(
                    classroom,
                    ClassroomMembershipCommand.Create(
                        userId = it.userId,
                        studentName = it.name,
                        studentNumber = it.studentNumber(),
                    ),
                )
            },
        )
        return accounts.mapIndexed { position, account ->
            val profile = profiles[position]
            CreatedStudentAccountDto(
                rowIndex = account.row.rowIndex,
                name = profile.name,
                grade = profile.grade,
                classNumber = profile.classNumber,
                seatNumber = profile.seatNumber,
                loginId = profile.loginId,
                password = account.password,
                studentCode = profile.studentCode,
                membershipId = requireNotNull(memberships[position].id),
            )
        }
    }

    /**
     * 저장 중에 난 예외만으로는 커밋됐는지 알 수 없어 지우기 전에 확인한다.
     * 확인하지 못하면 지우지 않는다. 저장된 학생의 계정을 지우면 로그인할 수 없는 학생이 반에 남는다.
     */
    private fun deleteUnsaved(provisioning: Provisioning) {
        val userIds = provisioning.userIds
        val saved = if (provisioning.isSaveStarted && userIds.isNotEmpty()) findSaved(userIds) else emptySet()
        if (saved == null) {
            userIds.forEach { logger.error("저장됐는지 확인하지 못해 학생 계정을 지우지 않았습니다. user={}", it) }
            return
        }
        (userIds - saved).forEach(::deleteQuietly)
    }

    /** 확인하지 못하면 null이다. 원래 예외를 가리지 않는다. */
    private fun findSaved(userIds: Set<UUID>): Set<UUID>? = runCatching {
        inTransaction { studentProfileRepository.findAccountsByUserIdIn(userIds).map { it.userId }.toSet() }
    }.getOrNull()

    /** 하나를 못 지워도 나머지를 지우고, 원래 결과나 예외를 가리지 않는다. */
    private fun deleteQuietly(userId: UUID) {
        runCatching { supabaseAuthClient.deleteUser(userId) }
            // 늦게 처리된 생성 요청이 지우기보다 나중에 끝나면 계정이 남는다. 지워졌다고 보지 않는다.
            .onSuccess { if (!it) logger.warn("지울 학생 계정이 없어 생성 여부를 알 수 없습니다. user={}", userId) }
            .onFailure { logger.error("만들다 만 학생 계정을 지우지 못했습니다. user={}", userId) }
    }

    private fun failure(rowIndex: Int, errorCode: ErrorCode) =
        FailedStudentAccountDto(rowIndex = rowIndex, code = errorCode.code, message = errorCode.message)

    private fun <T> inTransaction(block: () -> T): T = requireNotNull(transactionTemplate.execute { block() })

    private class Row(val rowIndex: Int, val student: StudentAccountCommand.Student, val loginId: String?)

    /** 비밀번호가 toString으로 새지 않게 data class로 만들지 않는다. */
    private class Account(val row: Row, val userId: UUID, val loginId: String, val password: String)

    private class Provisioning(val deadline: Instant) {
        val accounts = mutableListOf<Account>()
        val failed = mutableListOf<FailedStudentAccountDto>()

        /** 요청이 예외로 끝나면 지울 사용자다. */
        val userIds = linkedSetOf<UUID>()

        var isSaveStarted = false
    }

    private companion object {
        const val MAX_CREATE_ATTEMPTS = 3

        /** 이 시간이 지나면 새로 부르지 않는다. 이미 부른 호출은 클라이언트의 시간 제한까지 기다린다. */
        val PROVISION_TIMEOUT: Duration = Duration.ofSeconds(30)

        /** createUser가 알려 주는 실패다. 요청 전체가 아니라 행의 실패로 다룬다. */
        val ROW_FAILURES = setOf(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED, ErrorCode.AUTH_PROVIDER_UNAVAILABLE)
    }
}
