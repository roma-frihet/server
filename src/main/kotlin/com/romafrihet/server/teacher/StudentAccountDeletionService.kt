package com.romafrihet.server.teacher

import com.romafrihet.server.classroom.ClassroomMembershipRepository
import com.romafrihet.server.classroom.ClassroomRepository
import com.romafrihet.server.classroom.getOwned
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.common.exception.assertCheck
import com.romafrihet.server.lesson.AttemptCleaner
import com.romafrihet.server.lesson.command.AttemptCommand
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.student.StudentProfileRepository
import com.romafrihet.server.teacher.command.StudentAccountCommand
import com.romafrihet.server.teacher.event.StudentAccountDeletedEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID

/**
 * 교사가 직접 만든 학생 계정을 기록째 지운다.
 *
 * Supabase 계정을 먼저 지우고 기록은 한 트랜잭션에서 지운다. 기록 정리가 실패하면 가입 정보와 멤버십이
 * 그대로 남으므로, 다시 부르면 이미 없는 Supabase 계정을 지나 이어서 끝난다.
 * 클래스에 @Transactional을 두지 않는다. 두면 Supabase 호출이 그 트랜잭션 안으로 들어간다.
 */
@Service
class StudentAccountDeletionService(
    private val classroomRepository: ClassroomRepository,
    private val classroomMembershipRepository: ClassroomMembershipRepository,
    private val studentProfileRepository: StudentProfileRepository,
    private val attemptCleaner: AttemptCleaner,
    private val supabaseAuthClient: SupabaseAuthClient,
    private val eventPublisher: ApplicationEventPublisher,
    transactionManager: PlatformTransactionManager,
) {
    private val transactionTemplate = TransactionTemplate(transactionManager)

    fun delete(command: StudentAccountCommand.Delete) {
        val studentId = requireNotNull(transactionTemplate.execute { deletableStudentId(command) })
        supabaseAuthClient.deleteUser(studentId)
        transactionTemplate.executeWithoutResult { deleteRecords(studentId) }
    }

    private fun deletableStudentId(command: StudentAccountCommand.Delete): UUID {
        classroomRepository.getOwned(command.classroomId, command.userId)
        val studentId =
            classroomMembershipRepository.findByIdAndClassroomId(command.membershipId, command.classroomId)?.userId
                ?: throw BusinessException(ErrorCode.NOT_FOUND)
        assertCheck(studentProfileRepository.findByUserId(studentId)?.createdByUserId == command.userId) {
            ErrorCode.STUDENT_ACCOUNT_NOT_CREATED_BY_TEACHER
        }
        assertCheck(
            !classroomMembershipRepository.existsByUserIdAndClassroomCourseUserIdNot(studentId, command.userId),
        ) { ErrorCode.STUDENT_ACCOUNT_IN_OTHER_CLASSROOM }
        return studentId
    }

    /** 가입 정보 → 멤버십 → 응시 순으로 잠근다. 반에 들어가기, 내보내기, 문제 풀기도 이 순서를 따른다. */
    private fun deleteRecords(studentId: UUID) {
        studentProfileRepository.queryForUpdate(studentId)
        val classroomIds =
            classroomMembershipRepository.queryAllForUpdate(studentId).map { requireNotNull(it.classroom.id) }
        attemptCleaner.deleteAllOfStudent(AttemptCommand.DeleteAllOfStudent(studentId, classroomIds))
        classroomMembershipRepository.deleteAllByUserId(studentId)
        studentProfileRepository.deleteByUserId(studentId)
        eventPublisher.publishEvent(StudentAccountDeletedEvent(studentId))
    }
}
