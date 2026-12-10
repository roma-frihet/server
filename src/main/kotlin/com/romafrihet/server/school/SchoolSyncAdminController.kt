package com.romafrihet.server.school

import com.romafrihet.server.common.web.ApiPaths
import com.romafrihet.server.common.web.BaseController
import com.romafrihet.server.school.command.SchoolCommand
import com.romafrihet.server.school.rqrs.SchoolResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 - 학교 목록")
@RestController
@RequestMapping("${ApiPaths.ADMIN_V1}/schools/sync")
class SchoolSyncAdminController(private val schoolSyncService: SchoolSyncService) : BaseController {
    @Operation(
        operationId = "syncSchools",
        summary = "학교 목록 동기화",
        description =
        "NEIS에서 전국 학교를 모두 받아 저장합니다. 5~20초 걸립니다. 같은 학교코드면 id를 그대로 두고 값만 고치고, " +
            "이번에 빠진 학교는 폐교로 표시해 검색에서 숨깁니다. NEIS 키가 없으면 SC003, 이미 받고 있으면 SC004입니다. 받는 동안 GET은 status=RUNNING을 내립니다.",
    )
    @PostMapping
    fun sync(): SchoolResponse.Sync =
        SchoolResponse.Sync.of(schoolSyncService.sync(SchoolCommand.Sync(SchoolSyncTrigger.ADMIN, getUserId())))

    @Operation(
        operationId = "findLatestSchoolSync",
        summary = "마지막 학교 목록 동기화",
        description = "한 번도 동기화하지 않았으면 latest가 null입니다.",
    )
    @GetMapping
    fun findLatest(): SchoolResponse.LatestSync =
        SchoolResponse.LatestSync(schoolSyncService.findLatest()?.let(SchoolResponse.Sync::of))
}
