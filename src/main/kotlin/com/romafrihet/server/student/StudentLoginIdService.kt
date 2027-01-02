package com.romafrihet.server.student

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.common.exception.assertCheck
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.student.command.StudentLoginIdCommand
import com.romafrihet.server.student.dto.StudentProfileDto
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID

/**
 * 학생이 로그인 아이디를 바꾼다. 로그인 이메일은 Supabase가, 아이디는 서버 DB가 갖고 있어 둘을 함께 바꾼다.
 *
 * 이메일을 먼저 바꾸고 저장이 실패하면 DB에 저장된 아이디에 이메일을 다시 맞춘다.
 * 클래스에 @Transactional을 두지 않는다. 두면 Supabase 호출이 그 트랜잭션 안으로 들어간다.
 */
@Service
class StudentLoginIdService(
    private val studentProfileRepository: StudentProfileRepository,
    private val studentProfileService: StudentProfileService,
    private val studentLoginEmailPolicy: StudentLoginEmailPolicy,
    private val supabaseAuthClient: SupabaseAuthClient,
    transactionManager: PlatformTransactionManager,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val transactionTemplate = TransactionTemplate(transactionManager)

    fun change(command: StudentLoginIdCommand.Change): StudentProfileDto {
        val previous = inTransaction { checkChangeable(command) }
        if (previous != command.loginId) {
            changeEmail(command)
            save(command, previous)
        }
        return requireNotNull(studentProfileService.find(command.userId))
    }

    /** 지금 아이디를 돌려준다. */
    private fun checkChangeable(command: StudentLoginIdCommand.Change): String {
        val current = profileOf(command.userId).loginId
        assertCheck(current == command.loginId || !studentProfileRepository.existsByLoginId(command.loginId)) {
            ErrorCode.STUDENT_LOGIN_ID_DUPLICATED
        }
        return current
    }

    private fun changeEmail(command: StudentLoginIdCommand.Change) {
        try {
            supabaseAuthClient.updateEmail(command.userId, studentLoginEmailPolicy.emailOf(command.loginId))
        } catch (e: BusinessException) {
            // 응답을 못 받았을 뿐 이메일은 바뀌었을 수 있다.
            if (e.errorCode == ErrorCode.AUTH_PROVIDER_UNAVAILABLE) restoreEmail(command.userId)
            throw e
        }
    }

    private fun save(command: StudentLoginIdCommand.Change, previous: String) {
        var completed = false
        try {
            inTransaction {
                val profile = profileOf(command.userId)
                // 그사이 다른 요청이 바꿨으면 덮어쓰지 않는다. 덮어쓰면 마지막에 바뀐 이메일과 어긋날 수 있다.
                assertCheck(profile.loginId == previous || profile.loginId == command.loginId) {
                    ErrorCode.STUDENT_LOGIN_ID_DUPLICATED
                }
                profile.changeLoginId(command.loginId)
            }
            completed = true
        } catch (e: DataIntegrityViolationException) {
            throw BusinessException(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED, cause = e)
        } finally {
            if (!completed) restoreEmail(command.userId)
        }
    }

    /**
     * 옛 아이디가 아니라 DB에 저장된 아이디로 맞춘다. 커밋된 뒤에 난 오류나 겹친 요청이면 옛 아이디가 답이 아니다.
     * 실패해도 원래 예외를 가리지 않는다.
     */
    private fun restoreEmail(userId: UUID) {
        runCatching {
            val saved = inTransaction { profileOf(userId).loginId }
            supabaseAuthClient.updateEmail(userId, studentLoginEmailPolicy.emailOf(saved))
        }.onFailure { logger.error("학생의 로그인 이메일을 저장된 아이디로 되돌리지 못했습니다. user={}", userId) }
    }

    private fun profileOf(userId: UUID): StudentProfile = studentProfileRepository.findByUserId(userId)
        ?: throw BusinessException(ErrorCode.STUDENT_PROFILE_REQUIRED)

    private fun <T> inTransaction(block: () -> T): T = requireNotNull(transactionTemplate.execute { block() })
}
