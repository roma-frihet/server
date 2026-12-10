package com.romafrihet.server.school

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query

interface SchoolRepository :
    JpaRepository<School, Long>,
    SchoolRepositoryExtension {
    /**
     * 이름이 같은 학교, 이름으로 시작하는 학교, 이름이 들어간 학교 순이다. "중앙중"을 찾으면 "중앙중학교"가
     * "거제중앙중학교"보다 앞에 온다. 같은 이름 학교가 지역마다 있어 그다음은 지역 순이다.
     */
    @Query(
        """
        select s from School s
        where (:includeClosed = true or s.isClosed = false) and s.name like concat('%', :keyword, '%')
        order by
            case when s.name = :keyword then 0 when s.name like concat(:keyword, '%') then 1 else 2 end,
            s.name, s.region
        """,
    )
    fun findByNameContaining(keyword: String, includeClosed: Boolean, pageable: Pageable): List<School>

    fun findByOfficeCodeAndSchoolCode(officeCode: String, schoolCode: String): School?

    fun findAllBySchoolCodeIn(schoolCodes: Collection<String>): List<School>
}

fun SchoolRepository.getOrThrow(id: Long): School = findById(id).orElseThrow { BusinessException(ErrorCode.NOT_FOUND) }
