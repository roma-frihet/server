package com.romafrihet.server.school.rqrs

import com.romafrihet.server.school.SchoolKind
import com.romafrihet.server.school.dto.SchoolDto
import com.romafrihet.server.school.dto.SchoolSearchDto
import io.swagger.v3.oas.annotations.media.Schema

class SchoolResponse private constructor() {
    @Schema(name = "SchoolResponseSearchResult")
    data class SearchResult(
        @field:Schema(description = "이미 저장한 학교면 우리 학교 id. 없으면 고를 때 등록 API를 부른다")
        val id: Long?,
        val officeCode: String,
        val schoolCode: String,
        val name: String,
        @field:Schema(description = "시도교육청 이름")
        val officeName: String,
        @field:Schema(description = "ELEMENTARY 초, MIDDLE 중, HIGH 고, SPECIAL 특수, OTHER 각종학교 등")
        val kind: SchoolKind,
        @field:Schema(description = "시도. 같은 이름 학교를 가를 때 함께 보여 준다")
        val region: String,
        val address: String?,
    ) {
        companion object {
            fun of(dto: SchoolSearchDto) = SearchResult(
                id = dto.id,
                officeCode = dto.officeCode,
                schoolCode = dto.schoolCode,
                name = dto.name,
                officeName = dto.officeName,
                kind = dto.kind,
                region = dto.region,
                address = dto.address,
            )
        }
    }

    @Schema(name = "SchoolResponseResult")
    data class Result(
        val id: Long,
        val officeCode: String,
        val schoolCode: String,
        val name: String,
        val officeName: String,
        val kind: SchoolKind,
        val region: String,
        val address: String?,
    ) {
        companion object {
            fun of(dto: SchoolDto) = Result(
                id = dto.id,
                officeCode = dto.officeCode,
                schoolCode = dto.schoolCode,
                name = dto.name,
                officeName = dto.officeName,
                kind = dto.kind,
                region = dto.region,
                address = dto.address,
            )
        }
    }
}
