package com.romafrihet.server.school

import com.romafrihet.server.common.web.ApiPaths
import com.romafrihet.server.school.rqrs.SchoolResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** Cloud Scheduler가 부른다(설정했을 때만). 사용자 토큰이 없으므로 X-Sync-Token으로 막는다. */
@Tag(name = "내부 - 학교 목록")
@RestController
@RequestMapping("${ApiPaths.INTERNAL_V1}/schools/sync")
class SchoolSyncSchedulerController(private val schoolSyncService: SchoolSyncService) {
    @Operation(
        operationId = "syncSchoolsByScheduler",
        summary = "학교 목록 동기화 (스케줄러)",
        description = "X-Sync-Token이 서버의 SCHOOL_SYNC_TOKEN과 같아야 합니다. 비어 있으면 이 경로는 막혀 있습니다.",
    )
    @PostMapping
    fun sync(@RequestHeader(SYNC_TOKEN_HEADER, required = false) token: String?): SchoolResponse.Sync =
        SchoolResponse.Sync.of(schoolSyncService.syncByScheduler(token))

    private companion object {
        const val SYNC_TOKEN_HEADER = "X-Sync-Token"
    }
}
