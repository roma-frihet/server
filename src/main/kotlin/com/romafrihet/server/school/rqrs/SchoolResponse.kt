package com.romafrihet.server.school.rqrs

import com.fasterxml.jackson.annotation.JsonProperty
import com.romafrihet.server.school.SchoolKind
import com.romafrihet.server.school.SchoolSyncStatus
import com.romafrihet.server.school.SchoolSyncTrigger
import com.romafrihet.server.school.dto.SchoolDto
import com.romafrihet.server.school.dto.SchoolSearchDto
import com.romafrihet.server.school.dto.SchoolSyncDto
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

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
        @get:JsonProperty("isClosed")
        @field:Schema(description = "폐교 표시된 학교. includeClosed=true로 찾을 때만 true가 나온다")
        val isClosed: Boolean,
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
                isClosed = dto.isClosed,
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

    @Schema(name = "SchoolResponseSync")
    data class Sync(
        @field:Schema(description = "ADMIN 관리자, SCHEDULER 자동")
        val trigger: SchoolSyncTrigger,
        @field:Schema(description = "RUNNING 받는 중, SUCCEEDED 성공, FAILED 실패")
        val status: SchoolSyncStatus,
        @field:Schema(description = "NEIS에서 받은 학교 수")
        val fetchedCount: Int,
        @field:Schema(description = "새로 저장한 학교 수")
        val createdCount: Int,
        @field:Schema(description = "이번에 빠져 폐교로 표시한 학교 수")
        val closedCount: Int,
        @field:Schema(description = "실패했을 때만 있다")
        val errorMessage: String?,
        val startedAt: LocalDateTime,
        @field:Schema(description = "RUNNING이면 null")
        val finishedAt: LocalDateTime?,
    ) {
        companion object {
            fun of(dto: SchoolSyncDto) = Sync(
                trigger = dto.trigger,
                status = dto.status,
                fetchedCount = dto.fetchedCount,
                createdCount = dto.createdCount,
                closedCount = dto.closedCount,
                errorMessage = dto.errorMessage,
                startedAt = dto.startedAt,
                finishedAt = dto.finishedAt,
            )
        }
    }

    @Schema(name = "SchoolResponseLatestSync")
    data class LatestSync(
        @field:Schema(description = "한 번도 동기화하지 않았으면 null")
        val latest: Sync?,
    )
}
