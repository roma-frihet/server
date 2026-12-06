package com.romafrihet.server.school

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import org.springframework.data.jpa.repository.JpaRepository

interface SchoolRepository : JpaRepository<School, Long> {
    /** NEIS가 응답하지 않을 때 저장된 학교에서 찾는다. */
    fun findTop20ByNameContainingOrderByNameAsc(keyword: String): List<School>

    fun findByOfficeCodeAndSchoolCode(officeCode: String, schoolCode: String): School?

    fun findAllBySchoolCodeIn(schoolCodes: Collection<String>): List<School>
}

fun SchoolRepository.getOrThrow(id: Long): School = findById(id).orElseThrow { BusinessException(ErrorCode.NOT_FOUND) }
