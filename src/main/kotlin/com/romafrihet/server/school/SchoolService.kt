package com.romafrihet.server.school

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.school.command.SchoolCommand
import com.romafrihet.server.school.dto.SchoolDto
import com.romafrihet.server.school.dto.SchoolSearchDto
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

/**
 * 학교는 NEIS에서 찾고, 누군가 고를 때 저장한다. 학생 로그인 이메일이 우리 학교 id를 쓰므로
 * 계정을 만들기 전에 [register]로 id를 받는다. NEIS 호출은 외부 API라 트랜잭션 밖에서 한다.
 */
@Service
class SchoolService(
    private val schoolRepository: SchoolRepository,
    private val neisSchoolClient: NeisSchoolClient,
    transactionManager: PlatformTransactionManager,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val transactionTemplate = TransactionTemplate(transactionManager)
    private val readOnlyTemplate = TransactionTemplate(transactionManager).apply { isReadOnly = true }

    /** 두 글자보다 짧으면 결과가 너무 많고 호출 한도만 쓰므로 부르지 않는다. NEIS가 멈추면 저장된 학교에서 찾는다. */
    fun search(keyword: String): List<SchoolSearchDto> {
        if (keyword.length < MIN_KEYWORD_LENGTH) return emptyList()
        val schools = neisOrNull { neisSchoolClient.search(keyword) }
        return schools?.let(::withSavedIds)
            ?: inReadOnly { schoolRepository.findTop20ByNameContainingOrderByNameAsc(keyword).map(::toSearch) }
    }

    /**
     * NEIS에서 다시 확인한 학교만 저장한다. 이미 있으면 이름과 주소를 NEIS 값으로 맞추고 그 id를 준다.
     * NEIS가 멈췄을 때 이미 저장한 학교는 그대로 돌려주고, 처음 고른 학교는 SC001이다.
     */
    fun register(command: SchoolCommand.Register): SchoolDto {
        val neis =
            neisOrNull {
                neisSchoolClient.find(command.officeCode, command.schoolCode)
                    ?: throw BusinessException(ErrorCode.NOT_FOUND)
            }
                ?: return readOnlyTemplate.execute { existing(command)?.let(::toDto) }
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
            )
        }
    }

    private fun upsert(command: SchoolCommand.Register, neis: NeisSchool): SchoolDto = requireNotNull(
        transactionTemplate.execute {
            val school = existing(command)?.apply { refresh(neis) } ?: schoolRepository.save(School.create(neis))
            schoolRepository.flush()
            toDto(school)
        },
    )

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
    )

    private companion object {
        const val MIN_KEYWORD_LENGTH = 2
    }
}
