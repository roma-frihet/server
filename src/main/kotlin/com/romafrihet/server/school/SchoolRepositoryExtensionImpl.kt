package com.romafrihet.server.school

import com.querydsl.core.types.Predicate
import com.querydsl.core.types.Projections
import com.querydsl.jpa.impl.JPAQueryFactory
import com.romafrihet.server.school.dto.SchoolAdminQueryDto
import com.romafrihet.server.school.projection.SchoolSummaryProjection
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable

class SchoolRepositoryExtensionImpl(private val queryFactory: JPAQueryFactory) : SchoolRepositoryExtension {
    private val school = QSchool.school

    /** 이름, 지역 순이다. 전국 1만 3천 곳이라 페이지로 나눠 본다. */
    override fun queryForAdmin(query: SchoolAdminQueryDto, pageable: Pageable): Page<SchoolSummaryProjection> {
        val conditions = conditionsOf(query)
        val content =
            queryFactory
                .select(
                    Projections.constructor(
                        SchoolSummaryProjection::class.java,
                        school.id,
                        school.officeCode,
                        school.officeName,
                        school.schoolCode,
                        school.name,
                        school.kind,
                        school.region,
                        school.address,
                        school.isClosed,
                        school.syncedAt,
                    ),
                ).from(school)
                .where(*conditions)
                .orderBy(school.name.asc(), school.region.asc(), school.id.asc())
                .offset(pageable.offset)
                .limit(pageable.pageSize.toLong())
                .fetch()
        val total = queryFactory.select(school.count()).from(school).where(*conditions).fetchOne() ?: 0L
        return PageImpl(content, pageable, total)
    }

    override fun queryRegions(): List<String> =
        queryFactory.select(school.region).distinct().from(school).orderBy(school.region.asc()).fetch()

    private fun conditionsOf(query: SchoolAdminQueryDto): Array<Predicate> = listOfNotNull(
        query.keyword?.takeIf { it.isNotBlank() }?.let { school.name.contains(it.trim()) },
        query.region?.takeIf { it.isNotBlank() }?.let(school.region::eq),
        query.kind?.let(school.kind::eq),
        query.isClosed?.let(school.isClosed::eq),
    ).toTypedArray()
}
