package com.romafrihet.server.school

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.common.exception.assertCheck
import com.romafrihet.server.school.command.SchoolCommand
import com.romafrihet.server.school.dto.SchoolDto
import com.romafrihet.server.school.dto.SchoolSearchDto
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.LocalDateTime

/**
 * 학교 목록은 [SchoolSyncService]가 NEIS에서 통째로 받아 둔다. 한 번이라도 다 받았으면 검색은 DB에서 하고,
 * 그 전(첫 배포 직후 등)에는 NEIS를 바로 부른다. 학생 로그인 이메일이 우리 학교 id를 쓰므로
 * 계정을 만들기 전에 [register]로 id를 받는다. NEIS 호출은 외부 API라 트랜잭션 밖에서 한다.
 */
@Service
class SchoolService(
    private val schoolRepository: SchoolRepository,
    private val neisSchoolClient: NeisSchoolClient,
    private val schoolSyncRunRepository: SchoolSyncRunRepository,
    private val clock: Clock,
    transactionManager: PlatformTransactionManager,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val transactionTemplate = TransactionTemplate(transactionManager)
    private val readOnlyTemplate = TransactionTemplate(transactionManager).apply { isReadOnly = true }

    /**
     * 두 글자보다 짧으면 결과가 너무 많아 찾지 않는다. 폐교한 학교는 기본으로 빼고, includeClosed면 넣는다.
     * 로그인 화면은 폐교한 학교도 찾아야 한다. 이미 가입한 학생이 학교를 골라야 로그인 이메일을 만들 수 있다.
     */
    fun search(keyword: String, includeClosed: Boolean): List<SchoolSearchDto> {
        if (keyword.length < MIN_KEYWORD_LENGTH) return emptyList()
        val live = if (inReadOnly(::isSynced)) null else neisOrNull { neisSchoolClient.search(keyword) }
        return live?.let(::withSavedIds) ?: findSaved(keyword, includeClosed)
    }

    /**
     * 이미 저장한 학교(동기화로 받은 학교 포함)는 NEIS를 부르지 않고 그 id를 준다.
     * 전체 동기화를 마친 뒤에는 검색이 DB에서만 나오므로 DB에 없는 코드는 화면에서 올 수 없다. 이때는
     * NEIS를 부르지 않고 404다. 로그인 없이 부르는 API라 아무 코드나 보내 NEIS 사용량을 쓰지 못하게 한다.
     * 첫 동기화 전에는 검색이 NEIS 결과를 내리므로 NEIS로 확인해 저장한다. 그때 NEIS가 멈췄으면 SC001이다.
     */
    fun register(command: SchoolCommand.Register): SchoolDto {
        val saved = inReadOnly { SavedLookup(existing(command)?.let(::toDto), isSynced()) }
        saved.school?.let { return it }
        assertCheck(!saved.synced) { ErrorCode.NOT_FOUND }
        val neis =
            neisOrNull {
                neisSchoolClient.find(command.officeCode, command.schoolCode)
                    ?: throw BusinessException(ErrorCode.NOT_FOUND)
            }
                ?: throw BusinessException(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE)
        return try {
            upsert(command, neis)
        } catch (_: DataIntegrityViolationException) {
            // 같은 학교를 동시에 처음 고르면 한쪽이 유일 제약에 걸린다. 먼저 저장된 행을 쓴다.
            inReadOnly { toDto(requireNotNull(existing(command))) }
        }
    }

    /** NEIS를 쓸 수 없으면 null이다. 다른 오류(없는 학교 등)는 그대로 던진다. */
    private fun <T> neisOrNull(call: () -> T): T? = try {
        call()
    } catch (e: BusinessException) {
        if (e.errorCode != ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE) throw e
        logger.warn("NEIS를 쓸 수 없어 저장된 학교로 처리합니다")
        null
    }

    private fun withSavedIds(schools: List<NeisSchool>): List<SchoolSearchDto> {
        val saved =
            inReadOnly {
                schoolRepository
                    .findAllBySchoolCodeIn(schools.map { it.schoolCode })
                    .associate { (it.officeCode to it.schoolCode) to requireNotNull(it.id) }
            }
        return schools.map {
            SchoolSearchDto(
                id = saved[it.officeCode to it.schoolCode],
                officeCode = it.officeCode,
                schoolCode = it.schoolCode,
                name = it.name,
                officeName = it.officeName,
                kind = it.kind,
                region = it.region,
                address = it.address,
                isClosed = false,
            )
        }
    }

    private fun upsert(command: SchoolCommand.Register, neis: NeisSchool): SchoolDto = requireNotNull(
        transactionTemplate.execute {
            val now = LocalDateTime.now(clock)
            val school =
                existing(command)?.apply { refresh(neis, now) } ?: schoolRepository.save(School.create(neis, now))
            schoolRepository.flush()
            toDto(school)
        },
    )

    private fun isSynced(): Boolean = schoolSyncRunRepository.existsByStatus(SchoolSyncStatus.SUCCEEDED)

    private class SavedLookup(val school: SchoolDto?, val synced: Boolean)

    private fun findSaved(keyword: String, includeClosed: Boolean): List<SchoolSearchDto> = inReadOnly {
        schoolRepository.findByNameContaining(keyword, includeClosed, PageRequest.of(0, SEARCH_LIMIT)).map(::toSearch)
    }

    private fun existing(command: SchoolCommand.Register) =
        schoolRepository.findByOfficeCodeAndSchoolCode(command.officeCode, command.schoolCode)

    private fun <T> inReadOnly(block: () -> T): T = requireNotNull(readOnlyTemplate.execute { block() })

    private fun toDto(school: School) = SchoolDto(
        id = requireNotNull(school.id),
        officeCode = school.officeCode,
        schoolCode = school.schoolCode,
        name = school.name,
        officeName = school.officeName,
        kind = school.kind,
        region = school.region,
        address = school.address,
    )

    private fun toSearch(school: School) = SchoolSearchDto(
        id = school.id,
        officeCode = school.officeCode,
        schoolCode = school.schoolCode,
        name = school.name,
        officeName = school.officeName,
        kind = school.kind,
        region = school.region,
        address = school.address,
        isClosed = school.isClosed,
    )

    private companion object {
        const val MIN_KEYWORD_LENGTH = 2
        const val SEARCH_LIMIT = 20
    }
}
