package com.romafrihet.server.school

import com.romafrihet.server.school.dto.SchoolAdminQueryDto
import com.romafrihet.server.school.projection.SchoolSummaryProjection
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable

interface SchoolRepositoryExtension {
    fun queryForAdmin(query: SchoolAdminQueryDto, pageable: Pageable): Page<SchoolSummaryProjection>

    /** 지역 거르기 목록이다. 동기화한 학교의 시도만 나온다. */
    fun queryRegions(): List<String>
}
