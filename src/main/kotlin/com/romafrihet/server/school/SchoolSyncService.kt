package com.romafrihet.server.school

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.common.exception.assertCheck
import com.romafrihet.server.school.command.SchoolCommand
import com.romafrihet.server.school.dto.SchoolSyncDto
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.security.MessageDigest
import java.time.Clock
import java.time.LocalDateTime

/**
 * NEIS에서 전국 학교를 받아 schools에 맞춘다. 관리자가 누르거나 Cloud Scheduler가 매달 부른다.
 * 받기는 외부 호출이라 트랜잭션 밖에서 끝내고, 쓰기는 한 트랜잭션에서 한다. 다 받지 못하면 아무것도 쓰지 않는다.
 * 학교 id는 학생 로그인 이메일에 들어가므로 같은 학교코드면 id를 그대로 두고 값만 고친다.
 */
@Service
class SchoolSyncService(
    private val neisSchoolClient: NeisSchoolClient,
    private val schoolSyncWriter: SchoolSyncWriter,
    private val schoolSyncRunRepository: SchoolSyncRunRepository,
    private val properties: SchoolSyncProperties,
    private val clock: Clock,
    transactionManager: PlatformTransactionManager,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val transactionTemplate = TransactionTemplate(transactionManager)
    private val readOnlyTemplate = TransactionTemplate(transactionManager).apply { isReadOnly = true }

    fun sync(command: SchoolCommand.Sync): SchoolSyncDto {
        val startedAt = LocalDateTime.now(clock)
        val schools =
            try {
                neisSchoolClient.fetchAll()
            } catch (e: BusinessException) {
                record(SchoolSyncRun.failed(command, e.errorCode.message, startedAt, LocalDateTime.now(clock)))
                throw e
            }
        val counts =
            requireNotNull(
                transactionTemplate.execute {
                    assertCheck(schoolSyncWriter.tryLock()) { ErrorCode.SCHOOL_SYNC_IN_PROGRESS }
                    val before = schoolSyncWriter.count()
                    schoolSyncWriter.upsertAll(schools, startedAt)
                    val created = schoolSyncWriter.count() - before
                    SchoolSyncCounts(schools.size, created, closeMissing(startedAt))
                },
            )
        logger.info("학교 목록 동기화 fetched={} created={} closed={}", counts.fetched, counts.created, counts.closed)
        return record(SchoolSyncRun.succeeded(command, counts, startedAt, LocalDateTime.now(clock)))
    }

    /**
     * 이번에 빠진 학교를 폐교로 표시한다. 한 번에 너무 많이 빠지면 NEIS 쪽 이상일 가능성이 커서 표시하지 않고 남긴다.
     * 실제로 문을 닫는 학교는 한 해에 수십 곳이다.
     */
    private fun closeMissing(startedAt: LocalDateTime): Int {
        val missing = schoolSyncWriter.countNotSyncedSince(startedAt)
        val limit = maxOf(MIN_CLOSE_LIMIT, schoolSyncWriter.countOpen() / CLOSE_LIMIT_DIVISOR)
        if (missing > limit) {
            logger.warn("빠진 학교가 너무 많아 폐교 표시를 건너뜁니다 missing={} limit={}", missing, limit)
            return 0
        }
        return schoolSyncWriter.closeNotSyncedSince(startedAt)
    }

    /** Cloud Scheduler 경로다. 토큰이 비어 있으면 이 경로를 쓰지 않는 것으로 보고 막는다. */
    fun syncByScheduler(token: String?): SchoolSyncDto {
        val expected = properties.token
        assertCheck(expected.isNotBlank() && token != null && sameToken(expected, token)) { ErrorCode.FORBIDDEN }
        return sync(SchoolCommand.Sync(SchoolSyncTrigger.SCHEDULER, requestedBy = null))
    }

    fun findLatest(): SchoolSyncDto? =
        readOnlyTemplate.execute { schoolSyncRunRepository.findFirstByOrderByStartedAtDesc()?.let(::toDto) }

    private fun record(run: SchoolSyncRun): SchoolSyncDto =
        requireNotNull(transactionTemplate.execute { toDto(schoolSyncRunRepository.save(run)) })

    /** 길이와 내용으로 걸리는 시간이 달라지지 않게 비교한다. */
    private fun sameToken(expected: String, actual: String) =
        MessageDigest.isEqual(expected.toByteArray(), actual.toByteArray())

    private companion object {
        /** 열린 학교의 5%를 넘게 한 번에 폐교로 표시하지 않는다. */
        const val CLOSE_LIMIT_DIVISOR = 20
        const val MIN_CLOSE_LIMIT = 50
    }

    private fun toDto(run: SchoolSyncRun) = SchoolSyncDto(
        trigger = run.trigger,
        status = run.status,
        fetchedCount = run.fetchedCount,
        createdCount = run.createdCount,
        closedCount = run.closedCount,
        errorMessage = run.errorMessage,
        startedAt = run.startedAt,
        finishedAt = run.finishedAt,
    )
}
